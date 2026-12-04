import GeryonCore
import Observation
import SwiftUI
import UIKit

/// How the listening for one prayer stands, and the listening itself: shared by the prayer said
/// in the way down and the one at the threshold of the second tier. Android's ui/PrayerHearing.kt.
@MainActor
@Observable
final class PrayerHearing {
    /// Words of the prayer heard so far.
    private(set) var progress = 0
    /// How loud it is just now, 0...1.
    private(set) var level = 0.0
    private(set) var listening = false
    private(set) var granted = PrayerListener.permitted
    /// The microphone or speech recognition was asked for and not given.
    private(set) var refused = false
    private(set) var error: String?

    private var follower = PrayerFollower()
    private var listener: PrayerListener?

    var total: Int { JesusPrayer.spoken.count }
    var complete: Bool { progress >= total }

    /// Starts listening, asking for permission first if need be. Does nothing once the prayer is said.
    func begin() async {
        guard !complete, listener == nil else { return }
        if !PrayerListener.permitted {
            if PrayerListener.refused {
                refused = true
                granted = false
                return
            }
            granted = await PrayerListener.askPermission()
            refused = !granted
            guard granted else { return }
        }
        granted = true
        error = nil
        let l = PrayerListener(follower: follower)
        l.onHearing = { [weak self] p, lvl in
            guard let self else { return }
            listening = true
            level = lvl
            if p > progress {
                progress = p
                Haptics.tick()
            }
            if complete { stop() }
        }
        do {
            try l.start()
            listener = l
            // Keep the screen on while listening.
            UIApplication.shared.isIdleTimerDisabled = true
        } catch {
            #if targetEnvironment(simulator)
            self.error = "The simulator can't hear the prayer. Tap its words to say them."
            #else
            self.error = error.localizedDescription
            #endif
        }
    }

    func stop() {
        listener?.stop()
        listener = nil
        listening = false
        level = 0
        UIApplication.shared.isIdleTimerDisabled = false
    }

    /// Forgets what was heard, for a prayer said afresh.
    func reset() {
        stop()
        follower = PrayerFollower()
        progress = 0
    }

    /// The simulator can't recognise speech on the device: tapping the words says the next one.
    func sayNextWord() {
        #if targetEnvironment(simulator)
        guard !complete else { return }
        follower.onFinal(JesusPrayer.spoken[progress])
        progress = follower.progress
        Haptics.tick()
        #endif
    }

    static func openSettings() {
        UIApplication.shared.open(URL(string: UIApplication.openSettingsURLString)!)
    }
}
