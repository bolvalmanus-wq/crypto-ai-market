// Research-only next-candle bias score. Uses features through the decision candle only.
// Strength is a normalized rule score, never a calibrated probability.
// The UI exposes directional signals only: BUY or SELL. ANALYZING is a non-signal state.
import { analyzeCandles } from "./candle-lab.js";
import { analyzeStudies, validBars } from "./indicators.js";

function buildSignals(bars, options = {}) {
  if (!validBars(bars)) return { valid: false, error: "Invalid OHLCV input", signals: [] };
  const patterns = analyzeCandles(bars);
  const studies = analyzeStudies(bars, options);
  const threshold = Number.isFinite(options.threshold) ? Math.max(0, options.threshold) : 2.25;
  const signals = bars.map((bar, index) => {
    const value = key => studies.studies[key]?.[index] ?? null;
    const macd = studies.studies.macd;
    const stoch = studies.studies.stochastic;
    const bands = studies.studies.bollinger;
    const ema9 = value("ema9"), ema20 = value("ema20");
    const rsi = value("rsi"), histogram = macd.histogram[index];
    const priorHistogram = index > 0 ? macd.histogram[index - 1] : null;
    const k = stoch.k[index], d = stoch.d[index], middle = bands.middle[index];
    const available = [ema9, ema20, rsi, histogram, k, d, middle].every(Number.isFinite);
    if (!available) return {
      index, timestamp: bar.timestamp ?? null, action: "ANALYZING",
      score: 0, strengthScore: 0, reasons: ["Indicator warm-up: insufficient history"],
      ready: false, calibratedProbability: null
    };

    let score = 0;
    const reasons = [];
    const add = (points, reason) => { score += points; if (points) reasons.push(reason); };
    if (Number(bar.close) > ema20 && ema9 > ema20) add(2, "Price and EMA9 above EMA20");
    else if (Number(bar.close) < ema20 && ema9 < ema20) add(-2, "Price and EMA9 below EMA20");
    if (rsi >= 55 && rsi <= 75) add(1, "RSI bullish momentum");
    else if (rsi <= 45 && rsi >= 25) add(-1, "RSI bearish momentum");
    if (histogram > 0 && (priorHistogram === null || histogram >= priorHistogram)) add(1.5, "MACD histogram positive and rising");
    else if (histogram < 0 && (priorHistogram === null || histogram <= priorHistogram)) add(-1.5, "MACD histogram negative and falling");
    if (k > d && k < 80) add(0.75, "Stochastic K above D");
    else if (k < d && k > 20) add(-0.75, "Stochastic K below D");
    if (Number(bar.close) > middle) add(0.5, "Close above Bollinger middle");
    else if (Number(bar.close) < middle) add(-0.5, "Close below Bollinger middle");

    const directionalPatterns = patterns.candles[index].patterns
      .filter(pattern => pattern.direction !== "NEUTRAL")
      .sort((a, b) => b.confidence - a.confidence);
    const pattern = directionalPatterns[0];
    if (pattern) add(pattern.direction === "BULLISH" ? 0.75 : -0.75, pattern.label + " candidate");

    const action = score >= threshold ? "BUY" : score <= -threshold ? "SELL" : "ANALYZING";
    return {
      index, timestamp: bar.timestamp ?? null, action,
      score: Number(score.toFixed(2)),
      strengthScore: Number(Math.min(100, Math.abs(score) / 5.75 * 100).toFixed(1)),
      reasons: reasons.length ? reasons : ["Directional evidence is not strong enough yet"],
      ready: action === "BUY" || action === "SELL",
      calibratedProbability: null
    };
  });
  return {
    schema: "candlemind-directional-signal-v2", valid: true, signals, threshold,
    note: "Only BUY and SELL are trade signals. ANALYZING means no validated directional signal is available; it is not a trade instruction. StrengthScore is not a win probability."
  };
}

export { buildSignals };
