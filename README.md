# Game Ad Shield

Local DNS ad/tracker filter for Android (Kotlin, Compose, MVVM, Room, WorkManager, VpnService).
**Status: source complete but NOT yet compiled or run on a device by the author. Expect to fix small build errors on first sync.**

## Build the APK
1. Install Android Studio (Ladybug+) with SDK 35 and JDK 17.
2. File → Open → this folder. Studio generates the Gradle wrapper and syncs (dependency versions in `app/build.gradle.kts` were not verified online — bump if sync complains).
3. Debug APK: `./gradlew assembleDebug` → `app/build/outputs/apk/debug/app-debug.apk`
4. Release: create a keystore, add a `signingConfig`, run `./gradlew assembleRelease`.
5. Unit tests: `./gradlew test`

## Install & test on a device
1. `adb install app-debug.apk` (or open the file on the phone).
2. Tap the big button → read the VPN explanation → Continue → accept the system VPN dialog. A key icon appears.
3. Verify blocking: open Chrome, visit `https://doubleclick.net` → should fail (NXDOMAIN); the Home counters must increase and the domain appears in Live DNS activity. `adb shell nslookup doubleclick.net` should return NXDOMAIN while ON and resolve while OFF.
4. Rules tab: block `example.org`, allow a subdomain of a blocked domain; confirm both behave. Add/Update a filter list and check blocked % rises.
5. Games tab: set a game to **Filter**, enable Gaming Mode, grant Usage Access; filtering applies only while that game is foreground. Set a game to **Bypass** → it is excluded from the tunnel entirely (restarts tunnel automatically).
6. Settings: change upstream DNS (e.g. 9.9.9.9), switch to العربية (UI flips to RTL).

## Performance / security checks
- Only `10.111.222.2/32` is routed into the tunnel, so game traffic never passes through the app. Confirm: `adb shell dumpsys connectivity | grep -i vpn`; confirm game ping is unchanged with/without protection.
- Battery/CPU: `adb shell dumpsys batterystats --reset`, play 30 min, `dumpsys batterystats com.gameadshield`; `adb shell top -p $(pidof com.gameadshield)` should stay near 0% idle. Usage polling runs every 3 s only when Gaming Mode is on.
- Memory: Android Studio Profiler with the large list loaded (hosts lists ≈ tens of MB heap at most).
- Privacy: no analytics SDKs; only network use is DNS forwarding to your chosen resolver and HTTPS list downloads. Verify with a packet capture (PCAPdroid) — no other hosts. Settings are AES-256 encrypted; backups disabled.
- Anti-cheat safety: games are never modified/inspected; Bypass removes the app from the VPN with `addDisallowedApplication`.

## Known limitations (also shown in-app)
- DNS filtering cannot block same-domain ads, rewarded ads (blocking may break rewards), or ads bundled in game assets.
- Apps using DNS-over-HTTPS / hard-coded resolvers, or a strict "Private DNS" setting, bypass the filter. IPv6 DNS is not intercepted.
- Gaming Mode detection relies on Usage Access and has ~3 s latency; "auto-activate" can't be instant under Android permission limits.
- Per-game rules and Gaming Mode identify the app behind a DNS query with `getConnectionOwnerUid` (Android 10+). On some devices system DNS hides the app, so it falls back to the foreground app (≈3 s latency).
- Start-on-boot works only if VPN permission was granted before; Android may delay it on some vendors (battery optimisation).
- Quick Settings tile: add it from the shade's edit menu ("Game Ad Shield").

## Build the APK without installing anything (GitHub Actions)
1. Create a free GitHub repository and upload the contents of this folder (keep the `.github` folder).
2. Open the **Actions** tab → **Build APK** → wait for it to finish (a few minutes).
3. Download `GameAdShield-debug-apk` from the run's Artifacts, unzip it, and install `app-debug.apk` on your phone (allow "Install unknown apps").
If the build fails, send me the error log and I'll fix the code.

## v1.1 additions
Per-game custom block/allow rules, blocked-per-minute chart, top blocked domains, import lists from a local file, list management, start on boot, Quick Settings tile, cached settings for lower CPU per query.
