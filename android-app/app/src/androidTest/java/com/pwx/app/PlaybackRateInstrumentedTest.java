package com.pwx.app;

import android.webkit.JavascriptInterface;
import android.webkit.WebView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Runtime test of playback speed in the same WebView configuration used by PWX APK. */
@RunWith(AndroidJUnit4.class)
public final class PlaybackRateInstrumentedTest {
    public static final class TestBridge {
        private final CountDownLatch latch;
        private final AtomicReference<String> result;

        TestBridge(CountDownLatch latch, AtomicReference<String> result) {
            this.latch = latch;
            this.result = result;
        }

        @JavascriptInterface
        public void finish(String value) {
            if (result.compareAndSet(null, value)) latch.countDown();
        }
    }

    @Test
    public void androidWebViewActuallyAdvancesAboveTwoTimesAtSevenTimesRate() throws Exception {
        byte[] fixture;
        try (InputStream input = InstrumentationRegistry.getInstrumentation()
                     .getContext().getAssets().open("pwx-speed-test.mp4");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            fixture = output.toByteArray();
        }
        String encodedVideo = android.util.Base64.encodeToString(
                fixture, android.util.Base64.NO_WRAP);

        CountDownLatch resultLatch = new CountDownLatch(1);
        AtomicReference<String> resultJson = new AtomicReference<>();
        TestBridge bridge = new TestBridge(resultLatch, resultJson);

        String html =
                "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'></head>"
                + "<body style='margin:0;background:#000'><video id='v' muted playsinline preload='auto' "
                + "style='width:16px;height:16px' src='data:video/mp4;base64," + encodedVideo + "'></video>"
                + "<script>"
                + "let finished=false;"
                + "function finish(o){if(!finished){finished=true;window.PWXTest.finish(JSON.stringify(o));}}"
                + "const v=document.getElementById('v');"
                + "v.addEventListener('error',()=>finish({error:'media error '+(v.error?v.error.code:'unknown')}),{once:true});"
                + "v.addEventListener('loadedmetadata',async()=>{"
                + "try{v.playbackRate=7;await v.play();const start=v.currentTime;"
                + "setTimeout(()=>finish({rate:v.playbackRate,advanced:v.currentTime-start,duration:v.duration}),1800);"
                + "}catch(e){finish({error:String(e)});}}, {once:true});"
                + "setTimeout(()=>finish({error:'metadata/playback timeout'}),20000);"
                + "</script></body></html>";

        try (ActivityScenario<MainActivity> scenario =
                     ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                try {
                    Field webViewField = MainActivity.class.getDeclaredField("webView");
                    webViewField.setAccessible(true);
                    WebView webView = (WebView) webViewField.get(activity);
                    webView.addJavascriptInterface(bridge, "PWXTest");
                    webView.loadDataWithBaseURL(
                            "https://pwx-speed-test.local/", html, "text/html", "UTF-8", null);
                } catch (Exception error) {
                    resultJson.set("{\"error\":\"could not access app WebView: "
                            + error.getClass().getSimpleName() + "\"}");
                    resultLatch.countDown();
                }
            });

            assertTrue("App WebView did not report playback within 25 seconds",
                    resultLatch.await(25, TimeUnit.SECONDS));
        }

        String json = resultJson.get();
        assertTrue("WebView playback failed: " + json, json != null);
        JSONObject result = new JSONObject(json);
        assertTrue("Media playback error: " + json, !result.has("error"));

        double effectiveRate = result.getDouble("rate");
        double advancedSeconds = result.getDouble("advanced");
        assertEquals("Android WebView did not retain the requested 7x rate",
                7.0, effectiveRate, 0.01);
        // 1.8 wall-clock seconds at 7x advances about 12.6 media seconds;
        // at 2x it advances only about 3.6 seconds.
        assertTrue("Video clock advanced only " + advancedSeconds
                        + " seconds; expected evidence above a 2x cap. Full result: " + json,
                advancedSeconds >= 5.0);
    }
}
