# Feed Limit

Daily minutes for Instagram Reels, YouTube Shorts and TikTok. When a feed's time is used up,
its button is covered and the feed closes. Everything else in Instagram and YouTube keeps working.

**[Download the latest APK](download/FeedLimit.apk)** (version 1.3)

## Design
- Why: keep using Instagram and YouTube without getting pulled into the endless feeds.
- Each feed has its own limit: 0 to 180 minutes, or no limit. Set in the app. Resets at midnight.
- Lowering a limit is instant. Raising one waits until tomorrow, unless that switch is off or it is setup day.
- One reel opened from a chat is free until you swipe to another.
- A floating bubble shows the time left while it is counting. Dropping it on the X hides it for that feed until tomorrow.
- TikTok is treated as all feed, so the whole app closes.
- Not covered: reels and Shorts in a web browser, small floating windows.
- The cover copies the bar behind the button (Android 14+). Pictures stay in memory and are thrown away.
- Updates: when the app is open it asks GitHub for the latest release, checks the download against GitHub's
  SHA-256, and hands it to Android's installer. The blocker itself never uses the internet.
- Approaches considered: modified Instagram/YouTube apps (really remove the button, but no timer and an
  account risk), built-in timers (no Reels-only timer), this (an accessibility service).

## Fixing it after an Instagram or YouTube update
Screen names are in `src/app/feedlimit/Screens.java`. Build with `build.sh` on Ubuntu (packages listed at its top).
Keep `signing.jks` and `signing.pass` safe and out of this repository: updates only install over the old version if signed with it. Raise `versionCode` each time.

## Publishing an update
1. Raise `versionCode` and `versionName` in `AndroidManifest.xml` and run `build.sh`.
2. Make a GitHub release tagged with the version (`v1.4`) and attach `out/FeedLimit.apk`.

## Credits
Screen names were learned from these MIT-licensed projects: 4n4k1n/reels-blocker, madirewolf/Reel_block,
soarushcoded/ReelsBlocker. No code was copied.
