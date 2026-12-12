package com.pwx.app;

import android.app.Activity;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Test-only host activity so the media element is attached to a real Android window. */
public final class PlaybackTestActivity extends Activity {
    static final CountDownLatch RESULT_LATCH = new CountDownLatch(1);
    static final AtomicReference<String> RESULT = new AtomicReference<>();

    private WebView webView;

    public final class TestBridge {
        @JavascriptInterface
        public void finish(String result) {
            if (RESULT.compareAndSet(null, result)) {
                RESULT_LATCH.countDown();
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        webView.setBackgroundColor(android.graphics.Color.BLACK);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setDomStorageEnabled(true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient());
        webView.addJavascriptInterface(new TestBridge(), "PWXTest");
        setContentView(webView);

        // The instrumentation test injects a generated, short MP4 through the test asset.
        try {
            byte[] bytes;
            try (java.io.InputStream input = getAssets().open("pwx-speed-test.mp4");
                 java.io.ByteArrayOutputStream output = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                bytes = output.toByteArray();
            }
            String base64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP);
            String html =
                    "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
                    + "<body style='margin:0;background:#000'><video id='v' muted playsinline preload='auto' "
                    + "style='width:16px;height:16px' src='data:video/mp4;base64," + base64 + "'></video>"
                    + "<script>"
                    + "let finished=false;"
                    + "function finish(o){if(!finished){finished=true;window.PWXTest.finish(JSON.stringify(o));}}"
                    + "const v=document.getElementById('v');"
                    + "v.addEventListener('error',()=>finish({error:'media error '+(v.error?v.error.code:'unknown')}),{once:true});"
                    + "v.addEventListener('loadedmetadata',async()=>{"
                    + "try{v.playbackRate=7;await v.play();const start=v.currentTime;"
                    + "setTimeout(()=>finish({rate:v.playbackRate,advanced:v.currentTime-start,duration:v.duration,paused:v.paused}),1800);"
                    + "}catch(e){finish({error:String(e)});}}, {once:true});"
                    + "setTimeout(()=>finish({error:'metadata/playback timeout'}),20000);"
                    + "</script></body></html>";
            webView.loadDataWithBaseURL("https://pwx-speed-test.local/", html, "text/html", "UTF-8", null);
        } catch (Exception error) {
            RESULT.set("{\"error\":\"test media could not be read\"}");
            RESULT_LATCH.countDown();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.stopLoading();
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }
}
