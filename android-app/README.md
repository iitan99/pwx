# PWX Android app

This Android app bundles the PWX frontend generated from the same repository commit as the APK. It serves those files through AndroidX WebViewAssetLoader, so the app no longer relies on the possibly stale `https://pwx.pages.dev/` deployment for its UI.

## Build and verification

The GitHub Actions workflow `.github/workflows/android-apk.yml` typechecks and builds the web frontend, copies the production assets into the APK, runs a real Android Emulator/System WebView MP4 playback test at 7x, assembles the debug APK, verifies the package and bundled frontend, and publishes a GitHub Release asset.

## Device behavior

- An internet connection is still required for PWX backend APIs, authentication, lesson streams, Telegram and third-party providers. The frontend shell itself is bundled.
- JavaScript, DOM storage, third-party cookies and hardware acceleration are enabled.
- HTML5 video fullscreen, Android back navigation, file picking and direct HTTP(S) downloads are handled by the Android wrapper.
- The built-in DRM, Live and Telegram players share a playback-rate helper that sets the selected rate and reads back the effective media rate. Third-party iframe players may have provider-imposed limits that PWX cannot override.
- Emulator playback verification covers Android System WebView media playback with a local H.264 test clip. It does not replace testing a real class stream or every external provider on the target tablet.

The APK is debug-signed for direct installation/testing. A future update signed with a different CI debug key may require uninstalling the previous APK before installing the new one.
## Bundled app startup route

The bundled app must launch at `https://appassets.androidplatform.net/` (the asset-loader origin root), not at `/index.html`. The PWX Wouter router maps `/` to the actual `/pw` home route; starting at `/index.html` is an unmatched client route and displays the 404 page. The Android APK workflow verifies this startup-route contract before building and publishing the APK.
