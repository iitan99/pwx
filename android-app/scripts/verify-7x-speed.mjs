import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");

const checks = [
  {
    label: "DRM player exposes 7x and applies the selected playbackRate",
    file: "artifacts/pw-clone/src/components/DrmPlayer.tsx",
    patterns: [
      /const SPEEDS\s*=\s*\[[^\]]*\b7\b[^\]]*\]/,
      /v\.playbackRate\s*=\s*s\s*;/,
    ],
  },
  {
    label: "Live player exposes 7x and applies the selected playbackRate",
    file: "artifacts/pw-clone/src/components/LivePlayer.tsx",
    patterns: [
      /const SPEEDS\s*=\s*\[[^\]]*\b7\b[^\]]*\]/,
      /v\.playbackRate\s*=\s*s\s*;/,
    ],
  },
  {
    label: "Telegram player exposes 7x and applies the selected playbackRate",
    file: "artifacts/pw-clone/src/components/TelegramVideoPlayer.tsx",
    patterns: [
      /const PLAYBACK_SPEEDS\s*=\s*\[[^\]]*\b7\b[^\]]*\]/,
      /videoRef\.current\.playbackRate\s*=\s*newSpeed\s*;/,
    ],
  },
];

for (const check of checks) {
  const fullPath = path.join(root, check.file);
  const source = readFileSync(fullPath, "utf8");
  for (const pattern of check.patterns) {
    assert.match(source, pattern, `7x verification failed: ${check.label}`);
  }
  console.log(`PASS: ${check.label}`);
}
