# geryon for iOS

A native SwiftUI port of the Android app: the same daybreak home screen with its tiers, the way
down through Dante's circles, prayer, restore scene and wards, the same rule engine and
catalogue, and tags that work on both phones. Bundle ID
`io.github.arboeckh.geryon`.

## Building

Needs Xcode 16 or later (built with 27.2) and iOS 17 or later.

```bash
cd ios && open Geryon.xcodeproj
```

The project is generated from `project.yml` with [XcodeGen](https://github.com/yonaskolb/XcodeGen)
(`brew install xcodegen`, then `xcodegen` in `ios/`). The generated project is committed, so
building doesn't need it; regenerate after adding or moving files.

From the command line, for the simulator (no signing needed):

```bash
cd ios && xcodebuild -project Geryon.xcodeproj -scheme Geryon -destination 'generic/platform=iOS Simulator' -derivedDataPath build/dd CODE_SIGNING_ALLOWED=NO build
```

The rule engine has its own tests, which run on the Mac:

```bash
cd ios/GeryonCore && swift test
```

### On a phone

Running on an iPhone needs a paid Apple Developer account: Apple only signs the NFC and
Family Controls (Screen Time) entitlements for paid teams. Set your team on all four targets
(Signing & Capabilities, or `DEVELOPMENT_TEAM` in `project.yml`). Xcode registers the App Group
`group.io.github.arboeckh.geryon` and the capabilities itself with automatic signing.

Family Controls works on development builds as is. Distributing through TestFlight or the App
Store needs Apple to approve the Family Controls (Distribution) entitlement first.

The simulator can't read NFC, authorise Screen Time or recognise speech on the device. There,
tapping the prayer's words says them, and tags can be faked with
`xcrun simctl openurl booted geryon://tag/unlock-10` (or `.../restore`). The second tier's
prayer is said the same way.

## Layout

- `GeryonCore/`: Swift package with the rule engine (`Model`, `Policy`, `Actions`, `BlockStore`),
  the prayer follower, display helpers, `Circles` (the circles of hell and which app is held in
  which) and `Tiers` (where doors stand, search, how the pager rests). A port of Android's
  `block/`, `prayer/PrayerFollower`, `ui/Format`, `ui/Circles.kt` and `ui/Tiers.kt`, with the same
  tests. `catalog.json` must stay identical to Android's; a test
  checks.
- `Geryon/`: the app. Screens match Android's `ui/` file for file, drawn with SwiftUI `Canvas`:
  `HomeScreen` (the light and its two tiers; `HomeDoors` is the doors, `PrayerGate` the second
  tier's prayer, `PrayerHearing` the listening both prayers share), `DescentScreen` and
  `DescentArt` (the way down), `PrayerScreen` with the risen scene, `RestoredScreen`,
  `WardsScreen`, and the shared `Daybreak` (colours, buttons), `Glyphs` (line symbols) and `Held`
  (the held apps' tiles and the minutes choice). `AppModel` is the state and where tags arrive.
- `Shared/ScreenTime.swift`: compiled into the app and the extensions. Turns the policy into
  Screen Time shields and schedules the end of each grant.
- `GeryonMonitor/`, `GeryonShield/`, `GeryonShieldAction/`: the Screen Time extensions.
  `design/launcher/render_shield_mark.swift` renders the shield's `mark.png`.

## How it differs from Android

iOS gives apps far less reach, so a few things work differently:

- **Home** has the same three layers as Android's, moved between with a vertical pager: the
  light (clock, date, the three sacred tiles, the button down, the tag button and wards), a first
  tier of doors, and a second tier behind the Jesus Prayer gate (with a search by name). iOS
  can't list or launch other apps, and geryon can't be the launcher, so the doors are a fixed set
  of URL schemes (`Geryon/HomeDoors.swift`): the system apps, plus the messengers that
  `canOpenURL` reports as installed, whose schemes are listed under `LSApplicationQueriesSchemes`
  in `project.yml`. Long-pressing a door moves it between the tiers. Like Android, the first
  tier starts with the basics and messengers, not mail, Safari or the store. The tiers are
  friction in the home screen only; the doors are not blocked.
- **The way down**: an unlock tag, or `geryon://tag/<id>`, opens the descent wheel. Turning it
  goes through the circles; `GeryonCore`'s `HellCircle` says which held app is in which. Picking
  one leads to the prayer, which grants the minutes. Leaving the app closes the descent and the
  second tier, as on Android.
- **Blocking** is Screen Time, not an accessibility service. iOS never tells an app which apps
  are installed: it hands out an opaque token for each app the user picks. So on the wards page,
  under *App blocker → Choose*, each catalogue target is pointed out once (YouTube is this app,
  and so on). Blocked apps then show geryon's shield.
- **Websites** need no picking. Safari's content filter runs Apple's own adult-content filter
  (Screen Time's "Limit Adult Websites"), plus the catalogue's domains (at most 50,
  always-blocked categories first; the DNS-over-HTTPS hosts only matter to Android's DNS VPN and
  are left out). There is no room for Android's downloaded lists.
- **Filtered DNS** (`Geryon/FilteredDNS.swift`): geryon saves a system-wide encrypted DNS setting
  for Cloudflare for Families, the resolver Android's DNS VPN uses, so every app's lookups are
  filtered and Google, Bing and DuckDuckGo only give SafeSearch results. iOS only lets the user
  switch it on (Settings › General › VPN & Device Management › DNS). Unlike Android, geryon
  can't add its own answers here, so Brave Search isn't locked on the iPhone.
- **Grants end while geryon is closed.** A Device Activity schedule wakes the monitor extension
  when each grant runs out, and it puts the shield back. Screen Time won't schedule anything under
  15 minutes, so shorter grants use the warning that comes before the end of a 15-minute interval.
- **The shield** can't open geryon (Apple doesn't allow it), so it offers no prayer: it says
  the app is held below, with one button, "Leave it". Only a tag unlocks.
- **The prayer** is heard by Apple's speech recogniser with on-device recognition required, so
  nothing leaves the phone, instead of Vosk. Phones that can't recognise English offline say so
  rather than send the audio away.
- **Tags** are read only while the app asks: *Read a tag* on the light opens iOS's NFC sheet.
  Written tags hold `geryon://tag/<id>` plus an Android Application Record, so one tag works on
  both phones. A tag tapped while geryon is closed reaches it only if iOS's background tag reading
  hands the custom URL to it (not tested); a Shortcuts automation ("When NFC tag is scanned" →
  open `geryon://tag/restore`) is a reliable way to make that work.
