# Feed Limit: notes for Claude Code

Android app (Java, no libraries) that gives Instagram Reels, YouTube Shorts and TikTok a daily time limit.
It runs as an accessibility service on the owner's Samsung Galaxy phone. Read README.md for the design.
This repository is public: never commit `signing.jks`, `signing.pass` or anything personal.

## Working with the owner
- Look things up before advising; don't guess. Say so when unsure.
- Point out flaws and known issues. Where there is a tradeoff, show the options and let him choose.
- Be concise.

## Where things stand (January 1, 2027)
- 1.3 is released: bubble, in-app updates, covers that copy the bar behind the button.
- Confirmed on the phone: 1.0 limits and blocking.
- Not yet confirmed on the phone: the cover match, the restyled screen, the in-app updater, and dragging or
  removing the bubble. Ask how they went before building on them.

## Map
- `Screens.java`: every Instagram/YouTube/TikTok screen name, and which screen counts as a feed. Start here when an app update breaks detection.
- `Budget.java`: limits, time used, the "raising waits until tomorrow" rule, bubble settings. Pure Java.
- `FeedService.java`: watches the screen, counts time, closes feeds, places covers.
- `Patch.java`, `WindowShot.java`: paint the cover from a picture of the app window (Android 14+).
- `Bubble.java`, `RingPainter.java`: the floating countdown.
- `Release.java`, `Updater.java`, `InstallReceiver.java`: updates. All internet use is in `Release.java`.
- `MainActivity.java`, `RingView.java`: the settings screen, built in code.
- `test/Tests.java`: plain Java checks, run by every build.

## Building
`./build.sh` needs Ubuntu (WSL on Windows) with the packages named at its top, plus `signing.jks` and `signing.pass`
in this folder. The output is `out/FeedLimit.apk`.
- Without the original key, updates won't install over the app on the phone. Never make a new one.
- It compiles against Android 6 and targets Android 14. Newer calls go through reflection, and there are no lambdas
  because `dx` can't compile them. `set_screenshot_flag.py` adds the one newer setting the packaged tools don't know.
- There is no emulator test, so say plainly what only the phone can confirm.

## Releasing
1. Raise `versionCode` and `versionName` in `AndroidManifest.xml`. Update the version in README.md.
2. Run `./build.sh`, then copy `out/FeedLimit.apk` to `download/`. Commit and push.
3. Show the owner the version and release notes and get his yes. His phone offers whatever is released.
4. `gh release create vX.Y out/FeedLimit.apk --title "Feed Limit X.Y" --notes "..."`
5. Confirm the release has the APK and GitHub lists a sha256 digest for it. The updater refuses a release without one.

## Decisions already made
- Raising a limit waits until tomorrow (can be switched off; setup day is exempt). Lowering is instant.
- One reel opened from a chat is free until the next swipe. TikTok counts as all feed.
- The updater is built in, by the owner's choice, knowing it gives the app internet access. The blocker must never use it.
- Patched Instagram or YouTube apps were rejected because of the account risk.
- Samsung's Auto Blocker must be off to install each update. Apps can't get around that.
