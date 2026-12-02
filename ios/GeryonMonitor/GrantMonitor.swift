import DeviceActivity
import Foundation

/// Woken by Screen Time when a grant's time is up (see `GrantTimers`): puts the shield back.
final class GrantMonitor: DeviceActivityMonitor {
    override func intervalWillEndWarning(for activity: DeviceActivityName) {
        super.intervalWillEndWarning(for: activity)
        Enforcement.refreshFromFiles()
    }

    override func intervalDidEnd(for activity: DeviceActivityName) {
        super.intervalDidEnd(for: activity)
        Enforcement.refreshFromFiles()
    }
}
