/**
 * Shared playback-rate contract for every PWX built-in HTML5 video player.
 *
 * The selected rate is always read back from the media element. This avoids
 * showing "7x" in the UI when the current WebView/player has clamped the rate.
 */
export const PLAYBACK_SPEEDS = [
  0.25, 0.5, 0.75, 1, 1.25, 1.5, 1.75, 2, 2.5, 3, 4, 5, 6, 7,
] as const;

export function applyPlaybackRate(
  media: HTMLMediaElement | null | undefined,
  requestedRate: number,
): number {
  if (!media) return 1;

  const supportedChoice = PLAYBACK_SPEEDS.find(
    (candidate) => candidate === requestedRate,
  );
  const targetRate = supportedChoice ?? 1;

  try {
    // Set both defaults so a newly attached media source keeps the preference.
    media.defaultPlaybackRate = targetRate;
  } catch {
    // Some embedded media implementations expose a read-only default rate.
  }

  try {
    media.playbackRate = targetRate;
  } catch {
    // Read the effective rate below and report what the platform accepted.
  }

  const effectiveRate = Number(media.playbackRate);
  return Number.isFinite(effectiveRate) && effectiveRate > 0
    ? effectiveRate
    : 1;
}
