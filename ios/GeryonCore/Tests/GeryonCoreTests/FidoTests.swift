import CryptoKit
import XCTest
@testable import GeryonCore

/// A FIDO2 security key in software that speaks CTAP2 over ISO 7816 the way a YubiKey does over NFC:
/// it takes long commands in chained pieces, answers in 256-byte pieces (61xx then GET RESPONSE),
/// checks its own PIN (counting tries down), cancels a PIN token once it has been used for a command,
/// as FIDO 2.1 keys do, counts a tap as presence for one operation only (0x34 for a second, as a
/// YubiKey 5 does over NFC; selecting the applet stands for a new tap), and only signs for
/// credentials it made. The same key as Android's FidoTest.
private final class SoftKey: ApduChannel {
    var pin: String?
    private let pinProtocols: [Int64]
    private let fido2: Bool

    /// Spoils every signature from now on.
    var tamper = false
    /// Leaves out the "user verified" flag, as a key that skipped the PIN would.
    var skipVerification = false
    private(set) var retries = 8
    private(set) var commands: [UInt8] = []

    private var credentials: [Data: P256.Signing.PrivateKey] = [:]
    private let agreement = P256.KeyAgreement.PrivateKey()
    /// The PIN token handed out last, until a command uses it up.
    private var token: Data?
    private var pending: [UInt8] = []
    private var chained: [UInt8] = []
    private var selected = false
    private var present = false
    private var counter: UInt32 = 0

    init(pin: String? = "123456", pinProtocols: [Int64] = [2, 1], fido2: Bool = true) {
        self.pin = pin
        self.pinProtocols = pinProtocols
        self.fido2 = fido2
    }

    func transceive(_ apdu: Data) async throws -> Data {
        let a = [UInt8](apdu)
        let cla = a[0], ins = a[1]
        commands.append(ins)
        switch ins {
        case 0xA4:
            selected = Data(a[5..<5 + Int(a[4])]) == Fido.aid
            present = true
            return selected ? Data("FIDO_2_0".utf8) + sw(0x9000) : sw(0x6A82)
        case 0xC0:
            return next()
        case 0x10:
            guard selected, fido2 else { return sw(0x6D00) }
            chained += a[5..<5 + Int(a[4])]
            if cla == 0x90 { return sw(0x9000) }
            let message = chained
            chained = []
            let params = message.count > 1 ? try CBOR.decode(Data(message), at: 1).value : .map([])
            pending = [UInt8](handle(message[0], params))
            return next()
        default:
            return sw(0x6D00)
        }
    }

    private func handle(_ command: UInt8, _ params: CBOR) -> Data {
        switch command {
        case 0x04:
            return ok([
                1: ["U2F_V2", "FIDO_2_0"],
                3: .bytes(Data(count: 16)),
                4: ["rk": true, "up": true, "clientPin": .bool(pin != nil)],
                6: .array(pinProtocols.map(CBOR.int)),
            ])
        case 0x06: return clientPin(params)
        case 0x01: return makeCredential(params)
        case 0x02: return getAssertion(params)
        default: return Data([0x01])
        }
    }

    private func shared(_ protocolNumber: Int64, _ theirs: CBOR) -> Data {
        let theirKey = try! P256.KeyAgreement.PublicKey(x963Representation: Data([0x04]) + theirs[-2]!.bytes! + theirs[-3]!.bytes!)
        let z = try! agreement.sharedSecretFromKeyAgreement(with: theirKey).withUnsafeBytes { Data($0) }
        return Fido.PinProtocol(rawValue: protocolNumber)!.sharedSecret(z)
    }

    private func clientPin(_ params: CBOR) -> Data {
        let protocolNumber = params[1]!.int!
        switch params[2]!.int! {
        case 1: return ok([3: .int(Int64(retries))])
        case 2:
            let p = [UInt8](agreement.publicKey.x963Representation)
            return ok([1: [1: 2, 3: -25, -1: 1, -2: .bytes(Data(p[1..<33])), -3: .bytes(Data(p[33..<65]))]])
        case 5:
            guard let pin else { return Data([Fido.errPinNotSet]) }
            if retries == 0 { return Data([Fido.errPinBlocked]) }
            let pinProtocol = Fido.PinProtocol(rawValue: protocolNumber)!
            let shared = shared(protocolNumber, params[3]!)
            let pinHash = try! pinProtocol.decrypt(shared, params[6]!.bytes!)
            if pinHash != Fido.sha256(Data(pin.utf8)).prefix(16) {
                retries -= 1
                return Data([retries == 0 ? Fido.errPinBlocked : Fido.errPinInvalid])
            }
            retries = 8
            let token = Fido.randomBytes(32)
            self.token = token
            return ok([2: .bytes(try! pinProtocol.encrypt(shared, token))])
        default:
            return Data([0x02])
        }
    }

    private func pinAuthOk(_ params: CBOR, _ clientData: Data, authKey: CBOR, protocolKey: CBOR) -> Bool {
        guard let given = params[authKey]?.bytes, let token else { return false }
        self.token = nil
        let mac = Fido.hmac(key: token, clientData)
        return given == (params[protocolKey]?.int == 1 ? mac.prefix(16) : mac)
    }

    /// Uses up the tap's presence; false if it already was.
    private func presence() -> Bool {
        defer { present = false }
        return present
    }

    private func makeCredential(_ params: CBOR) -> Data {
        guard presence() else { return Data([Fido.errPinAuthBlocked]) }
        let clientData = params[1]!.bytes!
        guard pinAuthOk(params, clientData, authKey: 8, protocolKey: 9) else { return Data([Fido.errPinAuthInvalid]) }
        let rpId = params[2]!["id"]!.text!
        let pair = P256.Signing.PrivateKey()
        let id = Fido.randomBytes(64)
        credentials[id] = pair
        let p = [UInt8](pair.publicKey.x963Representation)
        let cose: CBOR = [1: 2, 3: -7, -1: 1, -2: .bytes(Data(p[1..<33])), -3: .bytes(Data(p[33..<65]))]
        let authData = Fido.sha256(Data(rpId.utf8)) + Data([0x45]) + Data(count: 4) + Data(count: 16)
            + Data([0, UInt8(id.count)]) + id + cose.encoded()
        // A stand-in attestation, long enough that the answer comes in pieces.
        return ok([1: "packed", 2: .bytes(authData), 3: ["alg": -7, "sig": .bytes(Data(count: 72)), "x5c": [.bytes(Data(count: 500))]]])
    }

    private func getAssertion(_ params: CBOR) -> Data {
        guard presence() else { return Data([Fido.errPinAuthBlocked]) }
        let rpId = params[1]!.text!
        let clientData = params[2]!.bytes!
        guard pinAuthOk(params, clientData, authKey: 6, protocolKey: 7) else { return Data([Fido.errPinAuthInvalid]) }
        let allowed = params[3]!.array!.compactMap { $0["id"]?.bytes }
        guard let id = allowed.first(where: { credentials[$0] != nil }) else { return Data([Fido.errNoCredentials]) }
        counter += 1
        let flags: UInt8 = skipVerification ? 0x01 : 0x05
        let authData = Fido.sha256(Data(rpId.utf8)) + Data([flags]) + withUnsafeBytes(of: counter.bigEndian) { Data($0) }
        var signature = [UInt8](try! credentials[id]!.signature(for: authData + clientData).derRepresentation)
        if tamper { signature[signature.count - 1] &+= 1 }
        return ok([1: ["id": .bytes(id), "type": "public-key"], 2: .bytes(authData), 3: .bytes(Data(signature))])
    }

    private func ok(_ map: CBOR) -> Data { Data([0x00]) + map.encoded() }

    private func next() -> Data {
        let piece = Array(pending.prefix(256))
        pending.removeFirst(piece.count)
        return Data(piece) + (pending.isEmpty ? sw(0x9000) : sw(0x6100 | min(pending.count, 256) & 0xFF))
    }

    private func sw(_ word: Int) -> Data { Data([UInt8(word >> 8 & 0xFF), UInt8(word & 0xFF)]) }
}

/// A card or tag that has no FIDO applet.
private struct NotAKey: ApduChannel {
    func transceive(_ apdu: Data) async throws -> Data { Data([0x6A, 0x82]) }
}

/// A key taken away in the middle of an exchange.
private struct Gone: ApduChannel {
    struct Lost: Error {}
    func transceive(_ apdu: Data) async throws -> Data { throw Lost() }
}

final class FidoTests: XCTestCase {
    let pin = "123456"

    func testTheKeyThatWasSetOpensWithItsPin() async throws {
        let yubikey = SoftKey()
        let key = try await Fido.create(yubikey, pin: pin, now: 1)
        XCTAssertEqual(key.setAt, 1)
        let first = await Fido.prove(yubikey, key: key, pin: pin)
        XCTAssertEqual(first, .verified)
        let second = await Fido.prove(yubikey, key: key, pin: pin)
        XCTAssertEqual(second, .verified)
    }

    func testTheKeyAloneIsNotEnough() async throws {
        let yubikey = SoftKey()
        let key = try await Fido.create(yubikey, pin: pin, now: 0)
        let none = await Fido.prove(yubikey, key: key, pin: nil)
        XCTAssertEqual(none, .pinNeeded)
        let empty = await Fido.prove(yubikey, key: key, pin: "")
        XCTAssertEqual(empty, .pinNeeded)
    }

    func testAWrongPinIsTurnedDownAndCounted() async throws {
        let yubikey = SoftKey()
        let key = try await Fido.create(yubikey, pin: pin, now: 0)
        let a = await Fido.prove(yubikey, key: key, pin: "654321")
        XCTAssertEqual(a, .wrongPin(retries: 7))
        let b = await Fido.prove(yubikey, key: key, pin: "000000")
        XCTAssertEqual(b, .wrongPin(retries: 6))
        let c = await Fido.prove(yubikey, key: key, pin: pin)
        XCTAssertEqual(c, .verified)
        XCTAssertEqual(yubikey.retries, 8)
    }

    func testAnAnswerWithoutThePinCheckedIsRefused() async throws {
        // Even a correctly signed answer counts for nothing unless the key says it checked the PIN.
        let yubikey = SoftKey()
        let key = try await Fido.create(yubikey, pin: pin, now: 0)
        yubikey.skipVerification = true
        let proof = await Fido.prove(yubikey, key: key, pin: pin)
        XCTAssertEqual(proof, .wrongKey)
    }

    func testAKeyWithoutAPinCantBeSet() async {
        do {
            _ = try await Fido.create(SoftKey(pin: nil), pin: pin, now: 0)
            XCTFail("set")
        } catch {
            XCTAssertTrue(error.localizedDescription.contains("no PIN"), error.localizedDescription)
        }
    }

    func testAU2fOnlyKeyCantBeSet() async {
        do {
            _ = try await Fido.create(SoftKey(fido2: false), pin: pin, now: 0)
            XCTFail("set")
        } catch {}
    }

    func testSettingNeedsTheRightPin() async {
        do {
            _ = try await Fido.create(SoftKey(), pin: "999999", now: 0)
            XCTFail("set")
        } catch {
            XCTAssertEqual(error as? KeyError, .wrongPin(retries: 7))
        }
    }

    func testAShortPinIsntSent() async throws {
        let yubikey = SoftKey()
        let key = try await Fido.create(yubikey, pin: pin, now: 0)
        let proof = await Fido.prove(yubikey, key: key, pin: "123")
        guard case .failed = proof else { return XCTFail("\(proof)") }
        XCTAssertEqual(yubikey.retries, 8)
    }

    func testBothPinProtocolsWork() async throws {
        for protocols: [Int64] in [[1], [2]] {
            let yubikey = SoftKey(pinProtocols: protocols)
            let key = try await Fido.create(yubikey, pin: pin, now: 0)
            let proof = await Fido.prove(yubikey, key: key, pin: pin)
            XCTAssertEqual(proof, .verified, "protocol \(protocols)")
        }
    }

    func testAnotherKeyDoesNot() async throws {
        let key = try await Fido.create(SoftKey(), pin: pin, now: 0)
        let proof = await Fido.prove(SoftKey(), key: key, pin: pin)
        XCTAssertEqual(proof, .wrongKey)
    }

    func testAnotherKeyCantAnswerWithItsOwnCredential() async throws {
        // The credential id of one key with the public key of another: the signature gives it away.
        let mine = try await Fido.create(SoftKey(), pin: pin, now: 0)
        let otherKey = SoftKey()
        let theirs = try await Fido.create(otherKey, pin: pin, now: 0)
        var forged = mine
        forged.keyHandle = theirs.keyHandle
        let proof = await Fido.prove(otherKey, key: forged, pin: pin)
        XCTAssertEqual(proof, .wrongKey)
    }

    func testABadSignatureIsRefused() async throws {
        let yubikey = SoftKey()
        let key = try await Fido.create(yubikey, pin: pin, now: 0)
        yubikey.tamper = true
        let proof = await Fido.prove(yubikey, key: key, pin: pin)
        XCTAssertEqual(proof, .wrongKey)
    }

    func testATagIsNotAKey() async throws {
        let key = try await Fido.create(SoftKey(), pin: pin, now: 0)
        let withPin = await Fido.prove(NotAKey(), key: key, pin: pin)
        XCTAssertEqual(withPin, .notAKey)
        let withoutPin = await Fido.prove(NotAKey(), key: key, pin: nil)
        XCTAssertEqual(withoutPin, .notAKey)
        do {
            _ = try await Fido.create(NotAKey(), pin: pin, now: 0)
            XCTFail("set")
        } catch {
            XCTAssertEqual(error as? KeyError, .notAKey)
        }
    }

    func testLongAnswersAreGathered() async throws {
        let yubikey = SoftKey()
        _ = try await Fido.create(yubikey, pin: pin, now: 0)
        XCTAssertTrue(yubikey.commands.contains(0xC0))
    }

    func testABrokenExchangeFailsRatherThanPasses() async throws {
        let key = try await Fido.create(SoftKey(), pin: pin, now: 0)
        let proof = await Fido.prove(Gone(), key: key, pin: pin)
        guard case .failed = proof else { return XCTFail("\(proof)") }
    }

    func testCborRoundTripsInCanonicalOrder() throws {
        let value: CBOR = ["type": "public-key", "id": .bytes(Data([1, 2])), -2: 5, 3: -25, 1: true]
        let decoded = try CBOR.decode(value.encoded()).value
        XCTAssertEqual(decoded.keys, [1, 3, -2, "id", "type"])
        XCTAssertEqual(decoded[3], -25)
        XCTAssertEqual(decoded[1], true)
        XCTAssertEqual(decoded["id"]?.bytes, Data([1, 2]))
    }

    func testCborLengths() throws {
        for n: Int64 in [0, 23, 24, 255, 256, 65_535, 65_536, 4_294_967_296, -1, -24, -25, -257] {
            XCTAssertEqual(try CBOR.decode(CBOR.int(n).encoded()).value, .int(n))
        }
        let long = CBOR.bytes(Data(count: 300))
        XCTAssertEqual(try CBOR.decode(long.encoded()).value, long)
    }

    // MARK: The store

    private func tempDir() -> URL {
        FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString, isDirectory: true)
    }

    func testTheStoreKeepsTheKeyAndOnlyTheKeyReleasesIt() throws {
        let dir = tempDir()
        let key = HardwareKey(keyHandle: "aGFuZGxl", publicKey: "cHVibGlj", setAt: 5)
        let store = HardwareKeyStore(dir: dir)
        XCTAssertFalse(store.isSet)
        try store.set(key)
        XCTAssertEqual(HardwareKeyStore(dir: dir).key, key)
        // Another key can't take its place.
        XCTAssertThrowsError(try store.set(HardwareKey(keyHandle: "b3RoZXI=", publicKey: "", setAt: 6)))
        for proof: KeyProof in [.pinNeeded, .wrongKey, .wrongPin(retries: 3), .notAKey, .failed("no")] {
            store.release(proof)
            XCTAssertTrue(store.isSet)
        }
        store.release(.verified)
        XCTAssertFalse(store.isSet)
        XCTAssertFalse(HardwareKeyStore(dir: dir).isSet)
    }

    func testAnUnreadableKeyIsStillNeeded() throws {
        let dir = tempDir()
        try FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        try Data("not json".utf8).write(to: dir.appendingPathComponent("key.json"))
        XCTAssertTrue(HardwareKeyStore(dir: dir).isSet)
    }
}
