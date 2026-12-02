import AVFoundation
import Foundation
import GeryonCore
import Speech

/// Listens on the microphone until the follower has heard the whole prayer. Speech is recognised
/// on the phone (never sent to Apple) and the audio is never stored. The mic is open only between
/// `start` and `stop`.
@MainActor
final class PrayerListener {
    enum Failure: LocalizedError {
        case noRecogniser, offlineUnsupported, microphone(String)

        var errorDescription: String? {
            switch self {
            case .noRecogniser: "Speech recognition isn't available."
            case .offlineUnsupported: "This phone can't recognise speech offline, so it can't hear the prayer without sending it away."
            case .microphone(let why): "Couldn't open the microphone: \(why)"
            }
        }
    }

    /// How far into the prayer, and how loud it is right now (0...1). Main actor.
    var onHearing: ((_ progress: Int, _ level: Double) -> Void)?
    /// Listening stopped by itself.
    var onFailure: ((String) -> Void)?

    private let follower: PrayerFollower
    private let recognizer = SFSpeechRecognizer(locale: Locale(identifier: "en-US"))
    private let engine = AVAudioEngine()
    private let feed = Feed()
    private var task: SFSpeechRecognitionTask?
    private var level = 0.0
    private var running = false

    init(follower: PrayerFollower) { self.follower = follower }

    static var permitted: Bool {
        SFSpeechRecognizer.authorizationStatus() == .authorized && AVAudioApplication.shared.recordPermission == .granted
    }

    static var refused: Bool {
        SFSpeechRecognizer.authorizationStatus() == .denied || SFSpeechRecognizer.authorizationStatus() == .restricted
            || AVAudioApplication.shared.recordPermission == .denied
    }

    /// Asks for the microphone and speech recognition. True if both were given.
    static func askPermission() async -> Bool {
        let speech = await withCheckedContinuation { c in SFSpeechRecognizer.requestAuthorization { c.resume(returning: $0) } }
        guard speech == .authorized else { return false }
        return await AVAudioApplication.requestRecordPermission()
    }

    func start() throws {
        guard let recognizer, recognizer.isAvailable else { throw Failure.noRecogniser }
        guard recognizer.supportsOnDeviceRecognition else { throw Failure.offlineUnsupported }

        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)
        } catch {
            throw Failure.microphone(error.localizedDescription)
        }

        let input = engine.inputNode
        let format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0 else { throw Failure.microphone("no input") }
        input.removeTap(onBus: 0)
        input.installTap(onBus: 0, bufferSize: 1024, format: format) { [feed, weak self] buffer, _ in
            feed.append(buffer)
            let loud = Self.loudness(buffer)
            Task { @MainActor in self?.heard(level: loud) }
        }
        engine.prepare()
        do { try engine.start() } catch { throw Failure.microphone(error.localizedDescription) }
        running = true
        listen()
        onHearing?(follower.progress, 0)
    }

    func stop() {
        running = false
        task?.cancel()
        task = nil
        feed.set(nil)
        if engine.isRunning { engine.stop() }
        engine.inputNode.removeTap(onBus: 0)
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    /// One utterance. When it ends (a pause, or the minute iOS allows), the next one starts.
    private func listen() {
        guard running, let recognizer else { return }
        let request = SFSpeechAudioBufferRecognitionRequest()
        request.requiresOnDeviceRecognition = true
        request.shouldReportPartialResults = true
        request.contextualStrings = JesusPrayer.hints
        request.taskHint = .dictation
        feed.set(request)
        task = recognizer.recognitionTask(with: request) { [weak self] result, error in
            let text = result?.bestTranscription.formattedString
            let isFinal = result?.isFinal ?? false
            let failed = error != nil
            Task { @MainActor in self?.recognised(text, final: isFinal, failed: failed) }
        }
    }

    private func recognised(_ text: String?, final: Bool, failed: Bool) {
        guard running else { return }
        if let text {
            if final { follower.onFinal(text) } else { follower.onPartial(text) }
            onHearing?(follower.progress, level)
        }
        if follower.complete {
            stop()
            return
        }
        if final || failed {
            // The words heard so far stay heard; start listening for the rest.
            task = nil
            if final {
                listen()
            } else {
                follower.onFinal("")
                // Don't spin if the recogniser keeps failing straight away.
                Task { @MainActor in
                    try? await Task.sleep(for: .milliseconds(300))
                    if task == nil { listen() }
                }
            }
        }
    }

    private func heard(level loud: Double) {
        guard running else { return }
        // Smoothed, so the light answers the voice without flickering.
        level += (loud - level) * 0.35
        onHearing?(follower.progress, level)
    }

    nonisolated private static func loudness(_ buffer: AVAudioPCMBuffer) -> Double {
        guard let samples = buffer.floatChannelData?[0], buffer.frameLength > 0 else { return 0 }
        var sum: Float = 0
        for i in 0..<Int(buffer.frameLength) { sum += samples[i] * samples[i] }
        let rms = sqrt(Double(sum) / Double(buffer.frameLength))
        // Square root again so quiet speech still visibly moves the light.
        return min(max(sqrt(rms / 0.18), 0), 1)
    }

    /// The request audio is fed to, swapped between utterances from the main actor while the
    /// audio thread appends to it.
    private final class Feed: @unchecked Sendable {
        private let lock = NSLock()
        private var request: SFSpeechAudioBufferRecognitionRequest?

        func set(_ r: SFSpeechAudioBufferRecognitionRequest?) {
            lock.lock()
            request?.endAudio()
            request = r
            lock.unlock()
        }

        func append(_ buffer: AVAudioPCMBuffer) {
            lock.lock()
            request?.append(buffer)
            lock.unlock()
        }
    }
}
