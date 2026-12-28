# clipX

A small Android app that saves videos from X to your gallery. Tap **Share** on a post, choose **Save to clipX**, done.

- Works from the Share menu, a copied link, or a Quick Settings tile
- Downloads in the background with progress and cancel
- Shows your recent saves, with share and delete

Needs Android 10 or newer. Works with public posts only.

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
