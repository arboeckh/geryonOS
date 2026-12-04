import CoreNFC
import Foundation
import GeryonCore
import UIKit

/// Reads and writes geryon tags (geryon://tag/<id>) through iOS's NFC sheet. iOS only reads tags
/// in the foreground while a session is open, so every read and write starts one.
@MainActor
final class TagSession: NSObject {
    struct Failure: Error { let message: String }

    /// A tag was read: its geryon id, or nil if it wasn't a geryon tag.
    var onRead: ((String?) -> Void)?
    /// A write finished (or failed).
    var onWritten: ((Result<Void, Error>) -> Void)?

    private var session: NFCNDEFReaderSession?
    private var writing: String?
    private let delegate = Delegate()

    override init() {
        super.init()
        delegate.owner = self
    }

    func read() { begin(writing: nil, prompt: "Hold a geryon tag to the top of the phone.") }

    /// Returns once iOS's NFC sheet has gone from over the app. While it is up the app isn't
    /// active, so this waits (a moment at least, and three seconds at most) for it to be again.
    static func sheetGone() async {
        let start = Date()
        while Date().timeIntervalSince(start) < 3 {
            let waited = Date().timeIntervalSince(start)
            if waited > 0.35, UIApplication.shared.applicationState == .active { break }
            try? await Task.sleep(for: .milliseconds(50))
        }
    }

    func write(_ id: String) {
        let name = Defaults.tagNames[id] ?? "tag"
        begin(writing: id, prompt: "Hold a tag to the top of the phone. It becomes the \(name).")
    }

    private func begin(writing id: String?, prompt: String) {
        guard NFCNDEFReaderSession.readingAvailable else {
            if id != nil { onWritten?(.failure(Failure(message: "This phone can't write tags."))) } else { onRead?(nil) }
            return
        }
        session?.invalidate()
        writing = id
        let s = NFCNDEFReaderSession(delegate: delegate, queue: nil, invalidateAfterFirstRead: false)
        s.alertMessage = prompt
        session = s
        s.begin()
    }

    /// The record a geryon tag holds, plus an Android Application Record, so the same tag opens
    /// geryon on Android too.
    static func message(for id: String) -> NFCNDEFMessage {
        let uri = NFCNDEFPayload.wellKnownTypeURIPayload(url: geryonTagURL(id))!
        let aar = NFCNDEFPayload(
            format: .nfcExternal,
            type: Data("android.com:pkg".utf8),
            identifier: Data(),
            payload: Data("io.github.arboeckh.geryon".utf8)
        )
        return NFCNDEFMessage(records: [uri, aar])
    }

    static func geryonId(in message: NFCNDEFMessage) -> String? {
        message.records.lazy.compactMap { $0.wellKnownTypeURIPayload() }.compactMap(geryonTagId).first
    }

    fileprivate func finished(_ session: NFCNDEFReaderSession, error: Error) {
        guard session === self.session else { return }
        self.session = nil
        let code = (error as? NFCReaderError)?.code
        // Closing the sheet, or a read that ended the session, isn't worth a word.
        if code == .readerSessionInvalidationErrorUserCanceled || code == .readerSessionInvalidationErrorFirstNDEFTagRead { return }
        if writing != nil, code != .readerSessionInvalidationErrorSessionTimeout {
            onWritten?(.failure(Failure(message: "Couldn't write the tag: \(error.localizedDescription)")))
        }
    }

    fileprivate func detected(_ tag: NFCNDEFTag, in session: NFCNDEFReaderSession) async {
        do {
            try await session.connect(to: tag)
            if let id = writing {
                let (status, capacity) = try await tag.queryNDEFStatus()
                let message = Self.message(for: id)
                guard status == .readWrite else { throw Failure(message: status == .readOnly ? "That tag is read-only." : "That tag can't hold a geryon id.") }
                guard capacity >= message.length else { throw Failure(message: "That tag is too small (\(capacity) bytes, needs \(message.length)).") }
                try await tag.writeNDEF(message)
                session.alertMessage = "It is written."
                session.invalidate()
                self.session = nil
                onWritten?(.success(()))
            } else {
                let message = try? await tag.readNDEF()
                session.alertMessage = "Read."
                session.invalidate()
                self.session = nil
                onRead?(message.flatMap(Self.geryonId))
            }
        } catch {
            let text = (error as? Failure)?.message ?? error.localizedDescription
            session.invalidate(errorMessage: text)
            self.session = nil
            if writing != nil { onWritten?(.failure(Failure(message: text))) } else { onRead?(nil) }
        }
    }

    /// Core NFC calls back on its own queue; this hops to the main actor.
    private final class Delegate: NSObject, NFCNDEFReaderSessionDelegate {
        weak var owner: TagSession?

        func readerSession(_ session: NFCNDEFReaderSession, didInvalidateWithError error: Error) {
            Task { @MainActor in owner?.finished(session, error: error) }
        }

        func readerSession(_ session: NFCNDEFReaderSession, didDetectNDEFs messages: [NFCNDEFMessage]) {}

        func readerSession(_ session: NFCNDEFReaderSession, didDetect tags: [NFCNDEFTag]) {
            guard let tag = tags.first else { return }
            if tags.count > 1 {
                session.alertMessage = "More than one tag is near. Hold just one."
                session.restartPolling()
                return
            }
            Task { @MainActor in await owner?.detected(tag, in: session) }
        }

        func readerSessionDidBecomeActive(_ session: NFCNDEFReaderSession) {}
    }
}
