# SkipFlow v0.6.0

Direct-download Android release. Requires Android 8.0 or newer.

## Fixes
- Skips ads in the side-by-side player (tablets, landscape car displays), the inline player and the miniplayer, not only in full screen. Newer YouTube builds use separate "modern" skip controls that v0.5.0 did not recognise.
- Lower ad volume now detects the newer ad badges ("Ad · 0:15", "Sponsored · 1 of 2"), so ad volume drops in those layouts too.
- Works with YouTube in split screen, Samsung pop-up view and picture-in-picture: every visible YouTube window is checked, not only the focused one.
- A countdown such as "Skip in 5" is never clicked or counted as a skip.

## Faster and lighter
- Reacts to screen changes within about 200 ms instead of waiting for the next timer tick.
- Checks the player first and skips hidden views, so long recommendation lists don't slow detection.
- Polls less often while YouTube is not on screen, which saves battery.

## Design
- Two-column dashboard on landscape phones, tablets and car displays. On short screens the controls move up.
- The version label now comes from the installed app.

## Permissions
Unchanged. The Accessibility service also requests access to interactive windows so it can find YouTube in split screen or pop-up view. No Internet permission.

## Release verification
Compare the APK with SHA256SUMS in this folder. The APK is signed with the same release key as v0.5.0.
