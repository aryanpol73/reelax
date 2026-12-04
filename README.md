# Reelax

**Reelax. You've scrolled enough.**

An Android app that counts the reels you scroll and helps you stop.

- **Reel counter:** Instagram Reels, YouTube Shorts, Facebook Reels, Snapchat Spotlight.
- **Scroll odometer:** how far you scrolled, compared to landmarks.
- **Growing friction:** past your daily limit, each reel waits longer (1s, 2s, 4s…).
- **Hard lock:** after a set number of extra reels, reels are blocked.
- **Reel tax:** solve a LeetCode problem today to unlock more reels.
- **Brain-rot Wrapped:** a shareable summary of your week.

All data stays on the phone.

## Design
Reelax is styled like a fine watch for your attention: the Nocturne dark theme (obsidian plum, champagne gold, ivory) with an Ivoire light theme, Bodoni Moda numerals and Manrope text. The UI shifts gold → saffron → garnet as you near and pass your line. Tokens, motion and components live in `Theme.kt`. Fonts are bundled under the SIL Open Font License.

## Install
1. Download `Reelax.apk` from the [latest release](../../releases/tag/latest).
2. Open it on your phone and allow installing from that app when asked.
3. Open Reelax and turn on its Accessibility service. If the toggle is greyed out:
   App info → ⋮ → **Allow restricted settings**, then try again.

Every push to `main` rebuilds the APK with GitHub Actions.

## When counting stops working
Apps rename their screens in updates. The view ids used to spot reels screens are in
`app/src/main/java/com/reelax/app/ReelDetector.kt`.
