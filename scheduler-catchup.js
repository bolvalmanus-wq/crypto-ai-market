// Keep normal catch-up checks on five-minute boundaries, but inspect the first
// four minutes after each half-hour boundary to catch a candle that closed just
// after the scheduled run fetched its market snapshot.
export function shouldCheckSchedulerCatchup(date) {
  const minute = date.getUTCMinutes();
  const offset = minute % 30;
  return minute % 5 === 0 || (offset >= 1 && offset <= 4);
}
