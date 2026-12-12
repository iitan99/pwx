# PWX Android app

This Android application opens the existing PWX website at https://pwx.pages.dev/ in Android System WebView. It intentionally keeps the site's own HTTPS origin so existing website routes, cookies, login, API calls, video sources and browser-based features continue to use the same endpoints as the website.

## Build

The GitHub Actions workflow `.github/workflows/android-apk.yml` builds a debug-signed APK and publishes it as a downloadable GitHub Release asset.

## Device behavior

- Internet access is required. This is a website-backed app, not a self-contained offline copy.
- JavaScript, DOM storage, third-party cookies and hardware acceleration are enabled for the website.
- HTML5 video fullscreen, Android back navigation, file picking and direct HTTP(S) downloads are handled by the Android wrapper.
- Playback speed depends on the player and Android System WebView. The source-level 7x check covers PWX's built-in DRM, Live and Telegram video components; third-party embedded iframe players may only expose speeds supported by their own provider.

The APK is debug-signed for direct installation/testing. A future update signed with a different CI debug key may require uninstalling the previous APK before installing the new one.
