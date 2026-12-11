# geryon for iOS

geryon for the iPhone is only the tags and the rituals. The iPhone keeps its own home screen;
geryon holds the apps you pick below, in Dante's circles, and lets one up only by the unlock tag
and the Jesus Prayer. The same way down, prayer and restore as Android, the same rule engine, and
tags that work on both phones. Bundle ID `io.github.arboeckh.geryon`.

## Setting it up

Five short pages, the first time it opens (`Geryon/SetupScreen.swift`), and again from the wards:

1. What geryon is.
2. Allow Screen Time (iOS asks).
3. Choose what to hold, in one go, in Screen Time's own picker: apps, or whole categories. There
   is nothing to label. iOS never says which app a token is, so geryon doesn't try: each pick is
   held as it is, and placed on a circle by where it stands in the list.
4. Write the unlock and restore tags (or later, from the wards).
5. Cast them down: the restore plays, and the home page is under it.

The order, worst last, is changed under **Wards → Held below** by dragging. The list is spread
evenly from Limbo to Malebolge (`Descent.placement` in `GeryonCore`), so the lower an app is the
further the wheel turns to reach it.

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

The simulator can't read NFC, authorise Screen Time, pick apps or recognise speech on the device.
There, asking for Screen Time is taken as a yes, choosing apps holds the catalogue's apps as
stand-ins (with geryon's own icons), tapping the prayer's words says them, and tags can be faked with
`xcrun simctl openurl booted geryon://tag/unlock-10` (or `.../restore`) once setup is done.

## Layout

- `GeryonCore/`: Swift package with the rule engine (`Model`, `Policy`, `Actions`, `BlockStore`),
  the prayer follower, display helpers and `Circles` (the circles of hell, the wheel, and where
  the iPhone places what it holds). A port of Android's `block/`, `prayer/PrayerFollower`,
  `ui/Format` and `ui/Circles.kt`, with the same tests. `Fido` and `Cbor` are Android's
  `key/` (the hardware key: CTAP2 over APDUs, and where the key is kept), tested against the
  same software security key as Android's `FidoTest`. `catalog.json` must stay identical to
  Android's; a test checks. On the iPhone the catalogue only supplies the always-blocked
  categories' sites and the simulator's stand-ins.
- `Geryon/`: the app. `SetupScreen`; `HomeScreen` (the hour, the cross, what is up, the three
  places from `Places`, the tag button);
  `DescentScreen` and `DescentArt` (the way down); `PrayerScreen` with the risen scene;
  `RestoredScreen` (the casting down, drawn on the same plate and wheel as the way down);
  `WardsScreen` (what is held and its order, the tags, Screen Time, the DNS and the lock screen
  picture from `LockScreen`) and the shared `Daybreak` (the stone's colours, Jost, the cross
  pattée, buttons), `Glyphs` (line symbols) and `Held` (a held thing's tile, icon
  and name). `AppModel` is the state and where tags arrive. `HardwareKeyScreen` and `KeySession`
  (the NFC sheet that talks to the key) are the hardware key.
- `Shared/ScreenTime.swift`: compiled into the app and the extensions. What is held (`Held`, saved
  in the App Group), the shields over it, and the timers that end each grant.
- `GeryonMonitor/`, `GeryonShield/`, `GeryonShieldAction/`: the Screen Time extensions.
  `design/launcher/render_shield_mark.swift` renders the shield's `mark.png`.

## How it differs from Android

iOS gives apps far less reach, so a few things work differently:

- **Home** is one page. iOS can't list or launch other apps and geryon can't be the launcher, so
  there are no tiers and no app doors: the hour, the cross on the stone, what a prayer has let up
  (ringed by its time; hold one to cast it down early), the three places, and **Read a tag**,
  since an iPhone reads tags only when asked. The look is Android's: limewashed stone, charcoal
  and one gold, set in Jost.
- **The three places** (Daily Prayer, Church Fathers, Bible) open their websites (universalis.com,
  New Advent's Fathers, the USCCB Bible). Android opens a Catholic app if one is installed, but an
  iPhone app can't see which apps are installed.
- **The lock screen**: iOS doesn't let an app set the wallpaper, so the wards page draws the stone
  and the cross the size of the screen and offers it to save. It is set from Photos (Share › Use
  as Wallpaper).
- **The way down**: an unlock tag, or `geryon://tag/<id>`, opens the descent wheel. Turning it
  goes through the circles to what is held. Picking one leads to the prayer, which lets it up for
  the minutes chosen. Leaving the app closes the descent. geryon can't open the app afterwards;
  it is opened from the phone's own home screen.
- **The restore** is the way down turning by itself: everything stands round the wood and is
  carried down to its own circle, then the light breaks out of the bottom and clears into the
  home page on the stone, the cross where it stands there (Android ends on Doré's Transfiguration
  instead). It also ends setup.
- **Blocking** is Screen Time; Android only hides held apps from its home screen. iOS never tells an app which apps
  are installed: it hands out an opaque token for each app the user picks, and draws its icon and
  name without saying them. So what is held is whatever was picked, not a catalogue of named
  apps; the icons on the plate are the apps' own, and Android's circle for each named app becomes
  the user's order.
- **Websites**: Safari's content filter runs Apple's own adult-content filter (Screen Time's
  "Limit Adult Websites"), plus the always-blocked categories' domains (at most 50; the
  DNS-over-HTTPS hosts only matter to Android's DNS VPN and are left out). A site picked in the
  picker is held like an app. There is no room for Android's downloaded lists.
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
  rather than send the audio away. There is no second tier, so the prayer is only said in the way down.
- **Tags** are read only while the app asks: *Read a tag* on the home page opens iOS's NFC sheet.
  Written tags hold `geryon://tag/<id>` plus an Android Application Record, so one tag works on
  both phones. A tag tapped while geryon is closed reaches it only if iOS's background tag reading
  hands the custom URL to it (not tested); a Shortcuts automation ("When NFC tag is scanned" →
  open `geryon://tag/restore`) is a reliable way to make that work.
- **The hardware key** works as on Android (see the main README): set under **Wards → Tags →
  Hardware key**, after which only the key with its PIN opens the way down, a `geryon://tag/unlock-10`
  link included, and only it releases itself. The difference is the order: an iPhone reads NFC only
  in its own sheet, which covers the keyboard, so the PIN is typed on the page first and *Hold the
  key to the phone* opens the sheet. While a key is set, *Read a tag* takes the key as well as the
  tags; reading it there opens the page for its PIN. Setting it is two sheets, as it is two taps on
  Android. The app reads the key through Core NFC's ISO 7816 sessions: `Info.plist` lists the FIDO
  applet's AID (`A0000006472F0001`), without which iOS never hands the app the key. It is kept in
  the app's own Application Support folder, not the App Group, and deleting geryon forgets it. Not
  yet tried with a real key on an iPhone.
