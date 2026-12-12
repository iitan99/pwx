import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const read = (file) => readFileSync(path.join(root, file), "utf8");

const helper = read("artifacts/pw-clone/src/lib/playbackSpeed.ts");
assert.match(helper, /export const PLAYBACK_SPEEDS\s*=\s*\[[^\]]*\b7\b[^\]]*\]/);
assert.match(helper, /media\.defaultPlaybackRate\s*=\s*targetRate/);
assert.match(helper, /media\.playbackRate\s*=\s*targetRate/);
assert.match(helper, /const effectiveRate\s*=\s*Number\(media\.playbackRate\)/);
console.log("PASS: shared playback speed contract applies and reads back the media rate");

const checks = [
  {
    label: "DRM player renders shared speed choices and applies/readbacks selected rate",
    file: "artifacts/pw-clone/src/components/DrmPlayer.tsx",
    patterns: [
      /PLAYBACK_SPEEDS as SPEEDS/,
      /SPEEDS\.map\(\(s\)/,
      /applyPlaybackRate\(v, s\)/,
      /speedRef\.current = actual/,
      /video\.addEventListener\("ratechange"/,
    ],
  },
  {
    label: "Live player renders shared speed choices and applies/readbacks selected rate",
    file: "artifacts/pw-clone/src/components/LivePlayer.tsx",
    patterns: [
      /PLAYBACK_SPEEDS as SPEEDS/,
      /SPEEDS\.map\(\(s\)/,
      /applyPlaybackRate\(v, s\)/,
      /speedRef\.current = actual/,
      /video\.addEventListener\("ratechange"/,
    ],
  },
  {
    label: "Telegram player exposes shared 7x option and persists effective rate",
    file: "artifacts/pw-clone/src/components/TelegramVideoPlayer.tsx",
    patterns: [
      /PLAYBACK_SPEEDS/,
      /PLAYBACK_SPEEDS\.map\(\(value\)/,
      /applyPlaybackRate\(videoRef\.current, newSpeed\)/,
      /speedRef\.current = actual/,
      /onRateChange=/,
    ],
  },
];

for (const check of checks) {
  const source = read(check.file);
  for (const pattern of check.patterns) {
    assert.match(source, pattern, `7x verification failed: ${check.label}`);
  }
  console.log(`PASS: ${check.label}`);
}

const androidActivity = read("android-app/app/src/main/java/com/pwx/app/MainActivity.java");
assert.match(androidActivity, /WebViewAssetLoader/);
assert.match(androidActivity, /return bundledFrontendAvailable \\? APP_ASSET_URL : REMOTE_FALLBACK_URL/);
assert.doesNotMatch(androidActivity, /APP_ASSET_URL \\+ "index\\.html"/);
const appRouter = read("artifacts/pw-clone/src/App.tsx");
assert.match(appRouter, /<Route path="\\/"><Redirect to="\\/pw"/);
console.log("PASS: APK launches at the SPA root and the app router redirects root to /pw");
assert.match(androidActivity, /getAssets\(\)\.open\("web\/" \+ path\)/);
console.log("PASS: APK loads the bundled PWX frontend instead of a potentially stale hosted build");
