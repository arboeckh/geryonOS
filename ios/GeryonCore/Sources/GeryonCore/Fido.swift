import CommonCrypto
import CryptoKit
import Foundation

/// A hardware key set on this phone: a FIDO credential made by the key itself (a YubiKey, or any
/// security key that speaks FIDO2 over NFC). The credential id is only of use to the key that made
/// it, and only that key holds the private half of `publicKey`, so no other key, nor a copy of this
/// one's NFC id, can answer for it. The same as Android's, so the two phones keep it alike.
public struct HardwareKey: Codable, Equatable, Sendable {
    /// Base64 credential id (key handle), sent back to the key with each challenge.
    public var keyHandle: String
    /// Base64 uncompressed P-256 point (65 bytes) that the key's answers are checked against.
    public var publicKey: String
    public var setAt: Millis

    public init(keyHandle: String, publicKey: String, setAt: Millis) {
        self.keyHandle = keyHandle
        self.publicKey = publicKey
        self.setAt = setAt
    }
}

/// What came of holding something to the phone in place of the hardware key.
public enum KeyProof: Equatable, Sendable {
    /// It is the key that was set, and it checked its PIN: it signed a fresh challenge saying so.
    case verified
    /// A security key, but no PIN has been typed for it yet.
    case pinNeeded
    /// The key turned the PIN down. `retries` is how many tries it has left, if it said.
    case wrongPin(retries: Int?)
    /// A security key, but not the one that was set (or its answer didn't check out).
    case wrongKey
    /// Not a security key at all: a tag, a card.
    case notAKey
    /// It may be the key, but it couldn't be done; `reason` is a sentence for the page.
    case failed(String)
}

/// Sends one APDU to whatever is held to the phone and returns its whole answer, status word last.
public protocol ApduChannel {
    func transceive(_ apdu: Data) async throws -> Data
}

/// Why a key couldn't be set, in words for the page.
public enum KeyError: Error, Equatable, LocalizedError {
    case notAKey
    /// The key turned the PIN down; it has `retries` tries left, if it said.
    case wrongPin(retries: Int?)
    /// Something a sentence on the page can explain.
    case refused(String)

    public var errorDescription: String? {
        switch self {
        case .notAKey: "That is not a hardware key."
        case .wrongPin: "Wrong PIN."
        case .refused(let reason): reason
        }
    }
}

/// FIDO2 (CTAP2) over NFC, as far as geryon needs it: make a credential once, then ask the key to
/// sign a fresh random challenge with it. Every time, the key's own PIN is sent to the key (never
/// kept), and the key only signs once it has checked it; the signed data carries the key's word that
/// it did ("user verified"), and nothing without that word is accepted. The phone keeps no secret:
/// it only checks signatures. A port of Android's key/Fido.kt.
public enum Fido {
    /// Stands in for the website a credential is for, the same on every phone (and the same as
    /// Android's, though a credential is only ever checked on the phone that set it).
    public static let rpId = "io.github.arboeckh.geryon/unlock"
    static let rpIdHash = sha256(Data(rpId.utf8))

    /// The FIDO applet every NFC security key answers to. iOS only shows the app a key that answers
    /// to an AID listed in its Info.plist, so this one is listed there.
    public static let aid = Data([0xA0, 0x00, 0x00, 0x06, 0x47, 0x2F, 0x00, 0x01])

    static let makeCredential: UInt8 = 0x01
    static let getAssertion: UInt8 = 0x02
    static let getInfo: UInt8 = 0x04
    static let clientPin: UInt8 = 0x06

    static let pinGetRetries: Int64 = 0x01
    static let pinGetKeyAgreement: Int64 = 0x02
    static let pinGetToken: Int64 = 0x05

    // CTAP2 status codes.
    static let errNoCredentials: UInt8 = 0x2E
    static let errPinInvalid: UInt8 = 0x31
    static let errPinBlocked: UInt8 = 0x32
    static let errPinAuthInvalid: UInt8 = 0x33
    static let errPinAuthBlocked: UInt8 = 0x34
    static let errPinNotSet: UInt8 = 0x35
    static let errPinPolicyViolation: UInt8 = 0x37

    static let flagUserPresent: UInt8 = 0x01
    static let flagUserVerified: UInt8 = 0x04

    public static let minPinLength = 4

    /// Where to say what is sent to the key and what it answers (never the PIN or any secret).
    nonisolated(unsafe) public static var trace: ((String) -> Void)?

    static let noPin = "This key has no PIN yet. Give it one first, for instance in the Yubico Authenticator app."

    /// Makes a credential on the key held to the phone, behind its PIN. Don't keep it until `prove`
    /// has seen the key answer for it, on another tap: over NFC a YubiKey counts a tap as someone
    /// being there for one operation only, and refuses a second in the same tap (0x34).
    public static func create(_ channel: ApduChannel, pin: String, now: Millis) async throws -> HardwareKey {
        guard try await select(channel) else { throw KeyError.notAKey }
        let session = try await pinSession(channel, pin: pin)
        let clientData = randomBytes(32)
        let reply = try await ctap(channel, makeCredential, [
            1: .bytes(clientData),
            2: ["id": .text(rpId), "name": "geryon"],
            3: ["id": .bytes(randomBytes(16)), "name": "geryon", "displayName": "geryon"],
            4: [["alg": -7, "type": "public-key"]],
            8: .bytes(session.authenticate(clientData)),
            9: .int(session.protocolNumber),
        ])
        guard let authData = reply[2]?.bytes else { throw KeyError.refused("The key's credential was malformed.") }
        let credential = try parseAttestedCredential(authData)
        return HardwareKey(keyHandle: credential.id.base64EncodedString(), publicKey: credential.publicKey.base64EncodedString(), setAt: now)
    }

    /// Asks the key held to the phone to prove, with its PIN, that it is `key`. No `pin` yet: `.pinNeeded`.
    public static func prove(_ channel: ApduChannel, key: HardwareKey, pin: String?) async -> KeyProof {
        do {
            guard try await select(channel) else { return .notAKey }
            guard let pin, !pin.isEmpty else { return .pinNeeded }
            return try await assertion(channel, key: key, session: pinSession(channel, pin: pin))
        } catch KeyError.wrongPin(let retries) {
            return .wrongPin(retries: retries)
        } catch KeyError.notAKey {
            return .notAKey
        } catch KeyError.refused(let reason) {
            return .failed(reason)
        } catch let e as CtapError {
            switch e.code {
            case errNoCredentials: return .wrongKey
            case errPinAuthBlocked: return .failed("Take the key away, then hold it to the phone again.")
            default: return .failed(e.description)
            }
        } catch {
            return .failed("Couldn't read the key (\(error.localizedDescription)). Hold it still and try again.")
        }
    }

    private static func assertion(_ channel: ApduChannel, key: HardwareKey, session: PinSession) async throws -> KeyProof {
        guard let handle = Data(base64Encoded: key.keyHandle), let publicKey = Data(base64Encoded: key.publicKey) else { return .wrongKey }
        let clientData = randomBytes(32)
        let reply: CBOR
        do {
            reply = try await ctap(channel, getAssertion, [
                1: .text(rpId),
                2: .bytes(clientData),
                3: [["id": .bytes(handle), "type": "public-key"]],
                6: .bytes(session.authenticate(clientData)),
                7: .int(session.protocolNumber),
            ])
        } catch let e as CtapError where e.code == errNoCredentials {
            return .wrongKey
        }
        guard let authData = reply[2]?.bytes, let signature = reply[3]?.bytes else { return .wrongKey }
        return verify(publicKey: publicKey, authData: authData, clientData: clientData, signature: signature) ? .verified : .wrongKey
    }

    /// Checks an assertion: it is for geryon, the key says someone was there and that it checked the
    /// PIN, and the credential's private key signed it over this very challenge.
    static func verify(publicKey: Data, authData: Data, clientData: Data, signature: Data) -> Bool {
        let auth = [UInt8](authData)
        guard auth.count >= 37, Data(auth[0..<32]) == rpIdHash else { return false }
        let flags = auth[32]
        guard flags & flagUserPresent != 0, flags & flagUserVerified != 0 else { return false }
        guard let key = try? P256.Signing.PublicKey(x963Representation: publicKey),
              let sig = try? P256.Signing.ECDSASignature(derRepresentation: signature) else { return false }
        return key.isValidSignature(sig, for: authData + clientData)
    }

    // MARK: - The PIN

    /// A PIN token from the key, and how to sign commands with it.
    private struct PinSession {
        var pinProtocol: PinProtocol
        var token: Data
        var protocolNumber: Int64 { pinProtocol.rawValue }

        func authenticate(_ message: Data) -> Data {
            let mac = hmac(key: token, message)
            return pinProtocol == .one ? mac.prefix(16) : mac
        }
    }

    /// Sends `pin` to the key, sealed so only it can read it, and gets back a token to sign commands with.
    private static func pinSession(_ channel: ApduChannel, pin: String) async throws -> PinSession {
        guard pin.count >= minPinLength else { throw KeyError.refused("A key's PIN is at least \(minPinLength) characters.") }
        let info = try await ctap(channel, getInfo, nil)
        let versions = info[1]?.array?.compactMap(\.text) ?? []
        guard versions.contains(where: { ["FIDO_2_0", "FIDO_2_1", "FIDO_2_1_PRE"].contains($0) }) else {
            throw KeyError.refused("This key can't take a PIN. It needs to be a FIDO2 key, such as a YubiKey 5.")
        }
        guard info[4]?["clientPin"]?.bool == true else { throw KeyError.refused(noPin) }
        let protocols = info[6]?.array?.compactMap(\.int) ?? [1]
        let pinProtocol: PinProtocol
        if protocols.contains(1) { pinProtocol = .one } else if protocols.contains(2) { pinProtocol = .two } else {
            throw KeyError.refused("This key's PIN works in a way geryon doesn't know.")
        }

        let agreement = try await ctap(channel, clientPin, [1: .int(pinProtocol.rawValue), 2: .int(pinGetKeyAgreement)])
        guard let theirs = agreement[1], let x = theirs[-2]?.bytes, let y = theirs[-3]?.bytes else {
            throw KeyError.refused("The key didn't share a key to seal the PIN with.")
        }
        let mine = P256.KeyAgreement.PrivateKey()
        let theirKey = try P256.KeyAgreement.PublicKey(x963Representation: Data([0x04]) + x + y)
        let z = try mine.sharedSecretFromKeyAgreement(with: theirKey).withUnsafeBytes { Data($0) }
        let shared = pinProtocol.sharedSecret(z)
        let point = [UInt8](mine.publicKey.x963Representation)
        let myCose: CBOR = [1: 2, 3: -25, -1: 1, -2: .bytes(Data(point[1..<33])), -3: .bytes(Data(point[33..<65]))]
        let pinHash = sha256(Data(pin.utf8)).prefix(16)

        let reply: CBOR
        do {
            reply = try await ctap(channel, clientPin, [
                1: .int(pinProtocol.rawValue), 2: .int(pinGetToken), 3: myCose, 6: .bytes(try pinProtocol.encrypt(shared, Data(pinHash))),
            ])
        } catch let e as CtapError {
            switch e.code {
            case errPinInvalid: throw KeyError.wrongPin(retries: await retries(channel, pinProtocol.rawValue))
            case errPinAuthBlocked: throw KeyError.refused("Too many wrong PINs in a row. Take the key away, then hold it to the phone again.")
            case errPinBlocked: throw KeyError.refused("The key's PIN is blocked after too many wrong tries.")
            case errPinNotSet: throw KeyError.refused(noPin)
            case errPinPolicyViolation: throw KeyError.refused("The key doesn't accept that PIN.")
            default: throw e
            }
        }
        guard let tokenEnc = reply[2]?.bytes else { throw KeyError.refused("The key didn't give a PIN token.") }
        return PinSession(pinProtocol: pinProtocol, token: try pinProtocol.decrypt(shared, tokenEnc))
    }

    private static func retries(_ channel: ApduChannel, _ pinProtocol: Int64) async -> Int? {
        guard let reply = try? await ctap(channel, clientPin, [1: .int(pinProtocol), 2: .int(pinGetRetries)]),
              let n = reply[3]?.int else { return nil }
        return Int(n)
    }

    /// The two ways CTAP2 seals a PIN between phone and key.
    enum PinProtocol: Int64 {
        case one = 1, two = 2

        func sharedSecret(_ z: Data) -> Data {
            switch self {
            case .one: sha256(z)
            case .two: hkdf(z, info: "CTAP2 HMAC key") + hkdf(z, info: "CTAP2 AES key")
            }
        }

        func encrypt(_ shared: Data, _ data: Data) throws -> Data {
            switch self {
            case .one: return try aes(encrypt: true, key: shared, iv: Data(count: 16), data)
            case .two:
                let iv = randomBytes(16)
                return iv + (try aes(encrypt: true, key: shared.suffix(32), iv: iv, data))
            }
        }

        func decrypt(_ shared: Data, _ data: Data) throws -> Data {
            switch self {
            case .one: return try aes(encrypt: false, key: shared, iv: Data(count: 16), data)
            case .two:
                guard data.count > 16 else { throw KeyError.refused("The key's PIN token was malformed.") }
                return try aes(encrypt: false, key: shared.suffix(32), iv: data.prefix(16), data.dropFirst(16))
            }
        }
    }

    // MARK: - Talking to the key

    struct CtapError: Error, CustomStringConvertible, LocalizedError {
        var code: UInt8
        var description: String { String(format: "The key said no (0x%02X).", code) }
        var errorDescription: String? { description }
    }

    private static func select(_ channel: ApduChannel) async throws -> Bool {
        let apdu = Data([0x00, 0xA4, 0x04, 0x00, UInt8(aid.count)]) + aid + Data([0x00])
        return try await exchange(channel, apdu).sw == 0x9000
    }

    /// One CTAP2 command, wrapped in NFCCTAP_MSG APDUs (chained when long), and its CBOR answer.
    private static func ctap(_ channel: ApduChannel, _ command: UInt8, _ params: CBOR?) async throws -> CBOR {
        let payload = [command] + [UInt8](params?.encoded() ?? Data())
        let chunks = stride(from: 0, to: payload.count, by: 255).map { Array(payload[$0..<min($0 + 255, payload.count)]) }
        var reply: Reply?
        for (i, chunk) in chunks.enumerated() {
            let last = i == chunks.count - 1
            let apdu = [last ? 0x80 : 0x90, 0x10, 0x00, 0x00, UInt8(chunk.count)] + chunk + (last ? [0x00] : [])
            let r = try await exchange(channel, Data(apdu))
            reply = r
            if !last, r.sw != 0x9000 { throw KeyError.refused(String(format: "The key didn't take the command (%04X).", r.sw)) }
        }
        guard var r = reply else { throw KeyError.refused("Nothing was sent to the key.") }
        // 9100: still working; ask for the answer again in a moment.
        var waits = 0
        while r.sw == 0x9100, waits < 100 {
            waits += 1
            try await Task.sleep(for: .milliseconds(100))
            r = try await exchange(channel, Data([0x80, 0x11, 0x00, 0x00, 0x00]))
        }
        guard r.sw == 0x9000 else { throw KeyError.refused(String(format: "The key didn't answer (%04X).", r.sw)) }
        guard let status = r.body.first else { throw KeyError.refused("The key's answer was empty.") }
        let sub = command == clientPin ? params?[2]?.int.map { "/\($0)" } ?? "" : ""
        trace?(String(format: "ctap 0x%02X%@ (%d bytes) -> status 0x%02X", command, sub, payload.count, status))
        if status != 0 { throw CtapError(code: status) }
        if r.body.count == 1 { return .map([]) }
        let answer: CBOR
        do {
            answer = try CBOR.decode(Data(r.body), at: 1).value
        } catch {
            throw KeyError.refused("The key's answer was malformed.")
        }
        guard case .map = answer else { throw KeyError.refused("The key's answer was malformed.") }
        if command == getInfo {
            trace?("getInfo versions=\(answer[1].map(String.init(describing:)) ?? "-") options=\(answer[4].map(String.init(describing:)) ?? "-") pinProtocols=\(answer[6].map(String.init(describing:)) ?? "-")")
        }
        return answer
    }

    private struct Reply {
        var body: [UInt8]
        var sw: Int
    }

    /// Sends `apdu` and gathers an answer the key gives in pieces (61xx, then GET RESPONSE).
    private static func exchange(_ channel: ApduChannel, _ apdu: Data) async throws -> Reply {
        var body = [UInt8]()
        var raw = [UInt8](try await channel.transceive(apdu))
        while true {
            guard raw.count >= 2 else { throw KeyError.refused("The key's answer was cut short. Hold it still and try again.") }
            body += raw[0..<raw.count - 2]
            let sw1 = raw[raw.count - 2], sw2 = raw[raw.count - 1]
            if sw1 != 0x61 { return Reply(body: body, sw: Int(sw1) << 8 | Int(sw2)) }
            raw = [UInt8](try await channel.transceive(Data([0x00, 0xC0, 0x00, 0x00, sw2])))
        }
    }

    struct Credential {
        var id: Data
        var publicKey: Data
    }

    /// rpIdHash (32) | flags | counter (4) | AAGUID (16) | id length (2) | id | COSE public key | extensions.
    static func parseAttestedCredential(_ authData: Data) throws -> Credential {
        let malformed = KeyError.refused("The key's credential was malformed.")
        let auth = [UInt8](authData)
        guard auth.count > 55, Data(auth[0..<32]) == rpIdHash, auth[32] & 0x40 != 0 else { throw malformed }
        let length = Int(auth[53]) << 8 | Int(auth[54])
        guard auth.count > 55 + length else { throw malformed }
        let id = Data(auth[55..<55 + length])
        guard let cose = try? CBOR.decode(Data(auth), at: 55 + length).value else { throw malformed }
        guard cose[1] == 2, cose[-1] == 1, let x = cose[-2]?.bytes, let y = cose[-3]?.bytes, x.count == 32, y.count == 32 else {
            throw KeyError.refused("The key's credential isn't a P-256 key.")
        }
        return Credential(id: id, publicKey: Data([0x04]) + x + y)
    }

    // MARK: - Crypto

    static func aes(encrypt: Bool, key: Data, iv: Data, _ data: Data) throws -> Data {
        let key = Data(key), iv = Data(iv), data = Data(data)
        guard data.count % kCCBlockSizeAES128 == 0 else { throw KeyError.refused("The PIN couldn't be sealed.") }
        var out = Data(count: data.count)
        var moved = 0
        let status = out.withUnsafeMutableBytes { o in
            key.withUnsafeBytes { k in
                iv.withUnsafeBytes { v in
                    data.withUnsafeBytes { d in
                        CCCrypt(
                            CCOperation(encrypt ? kCCEncrypt : kCCDecrypt), CCAlgorithm(kCCAlgorithmAES), CCOptions(0),
                            k.baseAddress, key.count, v.baseAddress, d.baseAddress, data.count, o.baseAddress, data.count, &moved
                        )
                    }
                }
            }
        }
        guard status == kCCSuccess else { throw KeyError.refused("The PIN couldn't be sealed.") }
        return out.prefix(moved)
    }

    static func hmac(key: Data, _ data: Data) -> Data {
        Data(HMAC<SHA256>.authenticationCode(for: data, using: SymmetricKey(data: key)))
    }

    /// HKDF-SHA-256 with a zero salt, one block long.
    static func hkdf(_ ikm: Data, info: String) -> Data {
        hmac(key: hmac(key: Data(count: 32), ikm), Data(info.utf8) + Data([0x01]))
    }

    static func sha256(_ data: Data) -> Data { Data(SHA256.hash(data: data)) }

    /// Random bytes from the system's secure generator.
    static func randomBytes(_ n: Int) -> Data {
        var rng = SystemRandomNumberGenerator()
        return Data((0..<n).map { _ in UInt8.random(in: .min ... .max, using: &rng) })
    }
}

/// The hardware key set on this phone, if any, kept only in the app's own files (not the App Group:
/// the extensions never need it). While one is set the unlock tag no longer opens the way down:
/// only the key does, and only the key can be released. A port of Android's HardwareKeyStore.
public final class HardwareKeyStore {
    private let file: URL
    public private(set) var key: HardwareKey?

    public var isSet: Bool { key != nil }

    public init(dir: URL) {
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        file = dir.appendingPathComponent("key.json")
        key = Self.read(file)
    }

    /// The app's own Application Support folder: uninstalling geryon forgets the key, as it forgets
    /// everything else.
    public static func appOwn() -> HardwareKeyStore {
        let base = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
        return HardwareKeyStore(dir: base.appendingPathComponent("key", isDirectory: true))
    }

    public struct AlreadySet: Error, LocalizedError {
        public var errorDescription: String? { "A key is already set." }
    }

    /// Keeps `key` as the one that is needed from now on. A key already set can't be swapped for another.
    public func set(_ key: HardwareKey) throws {
        guard self.key == nil else { throw AlreadySet() }
        try JSONEncoder().encode(key).write(to: file, options: [.atomic, .completeFileProtectionUntilFirstUserAuthentication])
        self.key = key
    }

    /// Stops needing the key. Only call this once `proof` shows the set key itself was just held to
    /// the phone; there is deliberately no other way.
    public func release(_ proof: KeyProof) {
        guard proof == .verified else { return }
        try? FileManager.default.removeItem(at: file)
        key = nil
    }

    private static func read(_ file: URL) -> HardwareKey? {
        guard FileManager.default.fileExists(atPath: file.path) else { return nil }
        // Unreadable is not the same as unset: keep needing a key nobody can answer for rather than
        // quietly let the unlock tag back in. Only deleting the app gets past that.
        guard let data = try? Data(contentsOf: file), let key = try? JSONDecoder().decode(HardwareKey.self, from: data) else {
            return HardwareKey(keyHandle: "", publicKey: "", setAt: 0)
        }
        return key
    }
}
