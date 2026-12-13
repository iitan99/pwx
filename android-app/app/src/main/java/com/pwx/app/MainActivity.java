package com.pwx.app;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.webkit.WebResourceResponse;
import androidx.webkit.WebViewAssetLoader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.util.Collections;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

public class MainActivity extends Activity {
    private static final String REMOTE_FALLBACK_URL = "https://pwx.pages.dev/";
    private static final String APP_ASSET_URL = "https://appassets.androidplatform.net/";
    private static final int FILE_CHOOSER_REQUEST = 4101;
    private static final int STORAGE_PERMISSION_REQUEST = 4102;

    private FrameLayout root;
    private WebView webView;
    private View fullScreenView;
    private WebChromeClient.CustomViewCallback fullScreenCallback;
    private ValueCallback<Uri[]> fileChooserCallback;
    private int previousSystemUiVisibility;
    private int previousRequestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED;
    private PendingDownload pendingDownload;
    private WebViewAssetLoader assetLoader;
    private boolean bundledFrontendAvailable;

    private static final class PendingDownload {
        final String url;
        final String userAgent;
        final String contentDisposition;
        final String mimeType;

        PendingDownload(String url, String userAgent, String contentDisposition, String mimeType) {
            this.url = url;
            this.userAgent = userAgent;
            this.contentDisposition = contentDisposition;
            this.mimeType = mimeType;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().setStatusBarColor(Color.rgb(16, 16, 24));
        getWindow().setNavigationBarColor(Color.rgb(16, 16, 24));
        getWindow().setSoftInputMode(WindowManagerLayout.ADJUST_RESIZE);

        bundledFrontendAvailable = hasBundledFrontend();
        if (bundledFrontendAvailable) {
            assetLoader = new WebViewAssetLoader.Builder()
                    .setDomain("appassets.androidplatform.net")
                    .addPathHandler("/", this::serveBundledAsset)
                    .build();
        }

        root = new FrameLayout(this);
        webView = new WebView(this);
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        configureWebView();

        if (savedInstanceState != null) {
            if (webView.restoreState(savedInstanceState) == null) {
                webView.loadUrl(getHomeUrl());
            }
        } else {
            webView.loadUrl(getHomeUrl());
        }
    }


    private boolean hasBundledFrontend() {
        try (InputStream ignored = getAssets().open("web/index.html")) {
            return true;
        } catch (IOException ignored) {
            return false;
        }
    }

    private String getHomeUrl() {
        // Start at "/" so Wouter applies its root redirect to the real "/pw" home route.
        // Loading "/index.html" directly makes the client router treat it as an unknown page.
        return bundledFrontendAvailable ? APP_ASSET_URL : REMOTE_FALLBACK_URL;
    }

    /** Serves the source-controlled Vite frontend bundled into this APK. */
    private WebResourceResponse serveBundledAsset(String requestedPath) {
        String path = Uri.decode(requestedPath == null ? "" : requestedPath)
                .replace('\\', '/');
        while (path.startsWith("/")) path = path.substring(1);
        boolean spaFallback = path.isEmpty() || path.endsWith("/");
        if (spaFallback) path += "index.html";
        if (path.contains("..") || path.indexOf('\\') >= 0) {
            return errorResponse(403, "Forbidden");
        }

        try {
            InputStream stream = getAssets().open("web/" + path);
            String mimeType = getMimeType(path);
            String encoding = mimeType.startsWith("text/")
                    || mimeType.contains("javascript")
                    || mimeType.contains("json")
                    || mimeType.contains("svg+xml") ? "UTF-8" : null;
            return new WebResourceResponse(mimeType, encoding, stream);
        } catch (IOException missingAsset) {
            // Client-side SPA routes have no corresponding physical file.
            if (spaFallback || !hasFileExtension(path)) {
                try {
                    InputStream index = getAssets().open("web/index.html");
                    return new WebResourceResponse("text/html", "UTF-8", index);
                } catch (IOException missingIndex) {
                    return errorResponse(404, "Bundled PWX frontend is missing");
                }
            }
            return errorResponse(404, "Asset not found");
        }
    }

    private boolean hasFileExtension(String path) {
        int slash = path.lastIndexOf('/');
        int dot = path.lastIndexOf('.');
        return dot > slash;
    }

    private String getMimeType(String path) {
        String lower = path.toLowerCase();
        if (lower.endsWith(".html")) return "text/html";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "application/javascript";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".json") || lower.endsWith(".map")) return "application/json";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".ico")) return "image/x-icon";
        if (lower.endsWith(".woff2")) return "font/woff2";
        if (lower.endsWith(".woff")) return "font/woff";
        if (lower.endsWith(".ttf")) return "font/ttf";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".pdf")) return "application/pdf";
        String guessed = URLConnection.guessContentTypeFromName(path);
        return guessed != null ? guessed : "application/octet-stream";
    }

    private WebResourceResponse errorResponse(int statusCode, String message) {
        return new WebResourceResponse(
                "text/plain",
                "UTF-8",
                statusCode,
                statusCode == 403 ? "Forbidden" : "Not Found",
                Collections.emptyMap(),
                new ByteArrayInputStream(message.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }

    /**
     * Keeps normal web URLs inside PWX and safely hands off app-specific links.
     * An intent:// redirect may contain a browser_fallback_url; opening that
     * fallback in this WebView avoids the misleading "No app can open this link"
     * failure when the target app is not installed on the tablet.
     */
    private boolean handleNavigation(WebView view, Uri uri) {
        if (uri == null) return true;

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if ("http".equals(scheme) || "https".equals(scheme)) {
            // Preserve PWX routes, authentication redirects, video embeds and back navigation.
            return false;
        }

        if ("intent".equals(scheme)) {
            return handleIntentNavigation(view, uri.toString());
        }

        // Never forward executable or local-resource schemes to another application.
        if ("javascript".equals(scheme) || "data".equals(scheme)
                || "file".equals(scheme) || "content".equals(scheme)
                || "blob".equals(scheme)) {
            Toast.makeText(this, "This link type is not supported.", Toast.LENGTH_LONG).show();
            return true;
        }

        try {
            Intent externalIntent = new Intent(Intent.ACTION_VIEW, uri);
            externalIntent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(externalIntent);
        } catch (ActivityNotFoundException | SecurityException noHandler) {
            Toast.makeText(this,
                    "The required app is not installed, and this link has no web fallback.",
                    Toast.LENGTH_LONG).show();
        }
        return true;
    }

    private boolean handleIntentNavigation(WebView view, String rawUrl) {
        String fallbackUrl = null;
        Uri intentData = null;

        try {
            Intent externalIntent = Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME);
            fallbackUrl = externalIntent.getStringExtra("browser_fallback_url");
            intentData = externalIntent.getData();

            // Do not allow an untrusted URL to launch an explicit activity component.
            externalIntent.addCategory(Intent.CATEGORY_BROWSABLE);
            externalIntent.setComponent(null);
            externalIntent.setSelector(null);

            try {
                startActivity(externalIntent);
                return true;
            } catch (ActivityNotFoundException | SecurityException noHandler) {
                // Continue to the validated HTTPS/HTTP browser fallback below.
            }
        } catch (Exception malformedIntentUrl) {
            // Malformed intent links are handled by the same safe fallback path.
        }

        if (isHttpUrl(fallbackUrl)) {
            view.loadUrl(fallbackUrl);
        } else if (intentData != null && isHttpUrl(intentData.toString())) {
            view.loadUrl(intentData.toString());
        } else {
            Toast.makeText(this,
                    "The linked app is unavailable and this link provides no browser fallback.",
                    Toast.LENGTH_LONG).show();
        }
        return true;
    }

    private boolean isHttpUrl(String value) {
        if (value == null || value.trim().isEmpty()) return false;
        Uri parsed = Uri.parse(value);
        String scheme = parsed.getScheme();
        return "http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme);
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(true);
        settings.setJavaScriptCanOpenWindowsAutomatically(true);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);

        webView.setBackgroundColor(Color.rgb(16, 16, 24));
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        webView.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        webView.setLayerType(View.LAYER_TYPE_HARDWARE, null);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (assetLoader != null
                        && "appassets.androidplatform.net".equals(request.getUrl().getHost())) {
                    return assetLoader.shouldInterceptRequest(request.getUrl());
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(view, request.getUrl());
            }

            @Override
            @SuppressWarnings("deprecation")
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleNavigation(view, Uri.parse(url));
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                super.onReceivedError(view, request, error);
                if (request.isForMainFrame()) {
                    showNetworkError();
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<Uri[]> callback,
                    FileChooserParams params) {
                if (fileChooserCallback != null) {
                    fileChooserCallback.onReceiveValue(null);
                }
                fileChooserCallback = callback;

                try {
                    Intent intent = params.createIntent();
                    if (intent.getType() == null) {
                        intent.setType("*/*");
                    }
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                    return true;
                } catch (Exception error) {
                    fileChooserCallback = null;
                    Toast.makeText(MainActivity.this, "Unable to open file picker.", Toast.LENGTH_SHORT).show();
                    return false;
                }
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullScreenView != null) {
                    callback.onCustomViewHidden();
                    return;
                }

                fullScreenView = view;
                fullScreenCallback = callback;
                previousSystemUiVisibility = getWindow().getDecorView().getSystemUiVisibility();
                previousRequestedOrientation = getRequestedOrientation();

                webView.setVisibility(View.GONE);
                root.addView(view, new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));

                getWindow().getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
                setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_SENSOR);
            }

            @Override
            public void onHideCustomView() {
                hideCustomView();
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(
                    String url,
                    String userAgent,
                    String contentDisposition,
                    String mimeType,
                    long contentLength) {
                queueDownload(url, userAgent, contentDisposition, mimeType);
            }
        });
    }

    private void queueDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        if (url == null || !(url.startsWith("https://") || url.startsWith("http://"))) {
            Toast.makeText(this, "This download link is not supported by Android.", Toast.LENGTH_LONG).show();
            return;
        }

        PendingDownload download = new PendingDownload(url, userAgent, contentDisposition, mimeType);
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            pendingDownload = download;
            requestPermissions(
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    STORAGE_PERMISSION_REQUEST);
            return;
        }

        startDownload(download);
    }

    private void startDownload(PendingDownload download) {
        try {
            String fileName = URLUtil.guessFileName(
                    download.url, download.contentDisposition, download.mimeType);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(download.url));
            request.setTitle(fileName);
            request.setDescription("Downloading from PWX");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            request.setAllowedOverMetered(true);
            request.setAllowedOverRoaming(false);

            if (download.mimeType != null && !download.mimeType.isEmpty()) {
                request.setMimeType(download.mimeType);
            }
            if (download.userAgent != null && !download.userAgent.isEmpty()) {
                request.addRequestHeader("User-Agent", download.userAgent);
            }
            String cookie = CookieManager.getInstance().getCookie(download.url);
            if (cookie != null && !cookie.isEmpty()) {
                request.addRequestHeader("Cookie", cookie);
            }
            if (webView.getUrl() != null) {
                request.addRequestHeader("Referer", webView.getUrl());
            }

            DownloadManager manager = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (manager == null) {
                throw new IllegalStateException("Download service is unavailable.");
            }
            manager.enqueue(request);
            Toast.makeText(this, "Download started. Check the Downloads folder.", Toast.LENGTH_LONG).show();
        } catch (Exception error) {
            Toast.makeText(this, "Could not start this download.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == STORAGE_PERMISSION_REQUEST) {
            PendingDownload download = pendingDownload;
            pendingDownload = null;
            if (download == null) return;

            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                startDownload(download);
            } else {
                Toast.makeText(this, "Storage permission is needed to save this file.", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileChooserCallback != null) {
            Uri[] results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
            fileChooserCallback.onReceiveValue(results);
            fileChooserCallback = null;
        }
    }

    private void showNetworkError() {
        String html = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>body{margin:0;min-height:100vh;display:grid;place-items:center;background:#101018;color:#fff;"
                + "font:16px sans-serif;text-align:center}main{padding:28px;max-width:420px}button{border:0;border-radius:10px;"
                + "padding:12px 20px;background:#00ccff;color:#101018;font-weight:700}</style></head>"
                + "<body><main><h2>PWX is temporarily unavailable</h2>"
                + "<p>Check your internet connection and try again.</p>"
                + "<button onclick=\"location.href='" + getHomeUrl() + "'\">Retry</button></main></body></html>";
        webView.loadDataWithBaseURL(getHomeUrl(), html, "text/html", "UTF-8", null);
    }

    private void hideCustomView() {
        if (fullScreenView == null) return;

        root.removeView(fullScreenView);
        fullScreenView = null;
        webView.setVisibility(View.VISIBLE);
        getWindow().getDecorView().setSystemUiVisibility(previousSystemUiVisibility);
        setRequestedOrientation(previousRequestedOrientation);

        if (fullScreenCallback != null) {
            fullScreenCallback.onCustomViewHidden();
            fullScreenCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (fullScreenView != null) {
            hideCustomView();
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        if (webView != null) {
            webView.saveState(outState);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    protected void onPause() {
        if (webView != null) {
            webView.onPause();
            CookieManager.getInstance().flush();
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (webView != null) webView.onResume();
    }

    @Override
    protected void onDestroy() {
        if (fileChooserCallback != null) {
            fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = null;
        }
        if (webView != null) {
            webView.stopLoading();
            webView.loadUrl("about:blank");
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private static final class WindowManagerLayout {
        static final int ADJUST_RESIZE = android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE;
    }
}
