# clipX

A small Android app that saves videos from X to your gallery. Tap **Share** on a post, choose **Save to clipX**, done.

- Works from the Share menu, a copied link, or a Quick Settings tile
- Downloads in the background with progress and cancel
- Shows your recent saves, with share and delete

Needs Android 10 or newer. Works with public posts only.

## Download

Get the APK from the [latest release](https://github.com/IshanHunt77/clipx/releases/latest):

- **`clipX.apk`**: for most phones
- **`clipX-older-phones.apk`**: for older 32-bit phones

Open the file on your phone and allow the install when Android asks. To update, install the newer APK over the top. Every version is listed under [Releases](https://github.com/IshanHunt77/clipx/releases).

## How releases work

| Push to `main` that changes | What happens |
|---|---|
| the app (`app/`, Gradle files) | GitHub Actions tests, builds and signs it, then publishes a new release |
| the website (`site/`) | Vercel redeploys the download page |

The download button always points at the latest release.

## Build it yourself

You need JDK 17 and the Android SDK.

```bash
./gradlew :app:assembleDebug
```

To support another site, add its link pattern to `Links.kt`.

## Credits and licence

Downloads are handled by [youtubedl-android](https://github.com/yausername/youtubedl-android) and [yt-dlp](https://github.com/yt-dlp/yt-dlp). Licensed under [GPL-3.0](LICENSE). Not affiliated with X Corp. Save only what you have the right to.
