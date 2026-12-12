package com.pwx.app;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.TimeUnit;

/** Runtime test for the actual Android System WebView media playback clock. */
@RunWith(AndroidJUnit4.class)
public final class PlaybackRateInstrumentedTest {
    @Test
    public void androidWebViewActuallyAdvancesAboveTwoTimesAtSevenTimesRate() throws Exception {
        try (ActivityScenario<PlaybackTestActivity> ignored =
                     ActivityScenario.launch(PlaybackTestActivity.class)) {
            assertTrue("WebView did not report playback within 25 seconds",
                    PlaybackTestActivity.RESULT_LATCH.await(25, TimeUnit.SECONDS));

            String json = PlaybackTestActivity.RESULT.get();
            assertTrue("WebView playback failed: " + json, json != null);
            JSONObject result = new JSONObject(json);
            assertTrue("Media playback error: " + json, !result.has("error"));

            double effectiveRate = result.getDouble("rate");
            double advancedSeconds = result.getDouble("advanced");

            assertEquals("Android WebView did not retain the requested 7x rate",
                    7.0, effectiveRate, 0.01);
            // 1.8 real seconds at 7x advances ~12.6 media seconds; at 2x it
            // advances ~3.6 seconds. This margin verifies more than a 2x cap.
            assertTrue("Video clock advanced only " + advancedSeconds
                            + " seconds; expected clear evidence above 2x. Full result: " + json,
                    advancedSeconds >= 5.0);
        }
    }
}
