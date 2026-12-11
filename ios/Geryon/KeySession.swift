import CoreNFC
import Foundation
import GeryonCore

/// Talks to a hardware key (a FIDO2 security key, such as a YubiKey) through iOS's NFC sheet, and
/// while one is set also reads geryon tags, so that one sheet takes either. iOS only hands the app a
/// key that answers to an AID in Info.plist (`com.apple.developer.nfc.readersession.iso7816.select-identifiers`),
/// which lists the FIDO applet. Each job is one session, and one session is one tap: a YubiKey over
/// NFC lets a tap stand for someone being there for one operation only.
@MainActor
final class KeySession: NSObject {
    enum Job {
        /// "Read a tag" while a key is set: a geryon tag gives its id, the key says it needs its PIN.
        case read(HardwareKey)
        /// Make a credential on the key, behind `pin`.
        case create(pin: String)
        /// Have the key prove, with `pin`, that it is `key`.
        case prove(HardwareKey, pin: String)
    }

    enum Outcome {
        /// A tag that isn't a key: its geryon id, or nil if it isn't a geryon tag.
        case tag(String?)
        case proof(KeyProof)
        case made(Result<HardwareKey, Error>)
    }

    /// A job finished, on the main actor. Nothing comes if the sheet was closed or timed out.
    var onDone: ((Outcome) -> Void)?

    static var available: Bool { NFCTagReaderSession.readingAvailable }

    private var session: NFCTagReaderSession?
    private var job: Job?
    private let delegate = Delegate()

    override init() {
        super.init()
        delegate.owner = self
    }

    func begin(_ job: Job) {
        guard Self.available, let s = NFCTagReaderSession(pollingOption: [.iso14443, .iso15693], delegate: delegate, queue: nil) else {
            onDone?(Self.failure(for: job, "This phone can't read a hardware key."))
            return
        }
        session?.invalidate()
        self.job = job
        s.alertMessage = switch job {
        case .read: "Hold a geryon tag or the hardware key to the top of the phone."
        case .create: "Hold the hardware key to the top of the phone, and keep it there."
        case .prove: "Hold the hardware key to the top of the phone, and keep it there."
        }
        session = s
        s.begin()
    }

    private static func failure(for job: Job, _ reason: String) -> Outcome {
        switch job {
        case .read: .tag(nil)
        case .create: .made(.failure(KeyError.refused(reason)))
        case .prove: .proof(.failed(reason))
        }
    }

    fileprivate func finished(_ session: NFCTagReaderSession, error: Error) {
        guard session === self.session else { return }
        self.session = nil
        job = nil
    }

    fileprivate func detected(_ tag: NFCTag, in session: NFCTagReaderSession) async {
        guard session === self.session, let job else { return }
        do {
            try await session.connect(to: tag)
        } catch {
            session.invalidate(errorMessage: "Couldn't reach it. Hold it still and try again.")
            return finish(session, Self.failure(for: job, "Couldn't reach the key. Hold it still and try again."), said: nil)
        }
        let key: NFCISO7816Tag? = if case .iso7816(let k) = tag { k } else { nil }
        let channel = key.map(TagChannel.init)

        switch job {
        case .read(let set):
            if let channel {
                let proof = await Fido.prove(channel, key: set, pin: nil)
                if proof != .notAKey { return finish(session, .proof(proof), said: proof == .pinNeeded ? "The key. Now its PIN." : nil) }
            }
            let message = try? await ndef(tag)?.readNDEF()
            finish(session, .tag(message.flatMap(TagSession.geryonId)), said: "Read.")
        case .create(let pin):
            guard let channel else { return finish(session, .made(.failure(KeyError.notAKey)), said: nil) }
            do {
                let made = try await Fido.create(channel, pin: pin, now: nowMillis())
                finish(session, .made(.success(made)), said: "Now take it away.")
            } catch {
                finish(session, .made(.failure(error)), said: nil)
            }
        case .prove(let set, let pin):
            guard let channel else { return finish(session, .proof(.notAKey), said: nil) }
            let proof = await Fido.prove(channel, key: set, pin: pin)
            finish(session, .proof(proof), said: proof == .verified ? "It is the key." : nil)
        }
    }

    /// Ends the sheet with a tick and `said`, or with a cross when nothing good came of it, and says
    /// what happened.
    private func finish(_ session: NFCTagReaderSession, _ outcome: Outcome, said: String?) {
        if let said {
            session.alertMessage = said
            session.invalidate()
        } else {
            session.invalidate(errorMessage: "Not done. See geryon.")
        }
        if session === self.session {
            self.session = nil
            job = nil
        }
        onDone?(outcome)
    }

    private func ndef(_ tag: NFCTag) -> NFCNDEFTag? {
        switch tag {
        case .miFare(let t): t
        case .iso7816(let t): t
        case .iso15693(let t): t
        case .feliCa(let t): t
        @unknown default: nil
        }
    }

    /// Core NFC calls back on its own queue; this hops to the main actor.
    private final class Delegate: NSObject, NFCTagReaderSessionDelegate {
        weak var owner: KeySession?

        func tagReaderSessionDidBecomeActive(_ session: NFCTagReaderSession) {}

        func tagReaderSession(_ session: NFCTagReaderSession, didInvalidateWithError error: Error) {
            Task { @MainActor in owner?.finished(session, error: error) }
        }

        func tagReaderSession(_ session: NFCTagReaderSession, didDetect tags: [NFCTag]) {
            guard let tag = tags.first else { return }
            if tags.count > 1 {
                session.alertMessage = "More than one thing is near. Hold just one."
                session.restartPolling()
                return
            }
            Task { @MainActor in await owner?.detected(tag, in: session) }
        }
    }
}

/// APDUs to a key over Core NFC: what Android's IsoDep does.
private struct TagChannel: ApduChannel {
    let tag: NFCISO7816Tag

    struct Malformed: Error, LocalizedError {
        var errorDescription: String? { "a command geryon made was malformed" }
    }

    func transceive(_ apdu: Data) async throws -> Data {
        guard let command = NFCISO7816APDU(data: apdu) else { throw Malformed() }
        let (body, sw1, sw2) = try await tag.sendCommand(apdu: command)
        return body + Data([sw1, sw2])
    }
}
