// CANDLEMIND AI — historical candle replay and outcome evaluation.
// Each candle's features use only data available up to that candle.
// The following candle is read only to label the outcome, never as a feature.
import { analyzeCandles } from "./candle-lab.js";
import { analyzeStudies, validBars } from "./indicators.js";
import { buildSignals } from "./signal.js";

const number = value => Number(value);
const clampLimit = value => Number.isInteger(value) && value > 0 ? value : 2000;

function classifyOutcome(bar, threshold) {
  const body = number(bar.close) - number(bar.open);
  if (Math.abs(body) <= threshold) return "FLAT";
  return body > 0 ? "UP" : "DOWN";
}

function summarizePatterns(records) {
  const totals = new Map();
  for (const record of records) {
    for (const pattern of record.features.patterns) {
      if (pattern.direction === "NEUTRAL") continue;
      const item = totals.get(pattern.id) || {
        id: pattern.id, label: pattern.label, direction: pattern.direction,
        samples: 0, correct: 0, incorrect: 0, flat: 0
      };
      item.samples += 1;
      if (record.nextOutcome === "FLAT") item.flat += 1;
      else if ((pattern.direction === "BULLISH" && record.nextOutcome === "UP") ||
               (pattern.direction === "BEARISH" && record.nextOutcome === "DOWN")) item.correct += 1;
      else item.incorrect += 1;
      totals.set(pattern.id, item);
    }
  }
  return [...totals.values()].map(item => ({
    ...item,
    directionalSamples: item.correct + item.incorrect,
    hitRate: item.correct + item.incorrect === 0
      ? null : item.correct / (item.correct + item.incorrect)
  })).sort((a,b) => (b.directionalSamples - a.directionalSamples) || a.id.localeCompare(b.id));
}

function summarizeSignals(records) {
  const active = records.filter(record => record.signal?.ready && record.signal.action !== "WAIT");
  const correct = active.filter(record =>
    (record.signal.action === "BUY" && record.nextOutcome === "UP") ||
    (record.signal.action === "SELL" && record.nextOutcome === "DOWN"));
  const incorrect = active.filter(record =>
    (record.signal.action === "BUY" && record.nextOutcome === "DOWN") ||
    (record.signal.action === "SELL" && record.nextOutcome === "UP"));
  const flat = active.filter(record => record.nextOutcome === "FLAT");
  return {
    evaluated: active.length,
    buy: active.filter(record => record.signal.action === "BUY").length,
    sell: active.filter(record => record.signal.action === "SELL").length,
    correct: correct.length,
    incorrect: incorrect.length,
    flat: flat.length,
    directionalHitRate: correct.length + incorrect.length
      ? correct.length / (correct.length + incorrect.length) : null
  };
}

/**
 * Replay confirmed OHLCV bars in chronological order.
 * @param {Array} bars timestamp-ordered OHLCV bars
 * @param {Object} options { maxBars, atrPeriod, flatAtrFraction, minMoveAbs }
 * @returns {Object} replay dataset and descriptive pattern outcome statistics
 */
function chronologicalSplit(records, ratios = {}) {
  const trainRatio = Number.isFinite(ratios.train) ? ratios.train : 0.7;
  const validationRatio = Number.isFinite(ratios.validation) ? ratios.validation : 0.15;
  if (trainRatio <= 0 || validationRatio < 0 || trainRatio + validationRatio >= 1) {
    throw new RangeError("Split ratios must be positive and leave a non-empty test partition");
  }
  const trainEnd = Math.floor(records.length * trainRatio);
  const validationEnd = trainEnd + Math.floor(records.length * validationRatio);
  return { train: records.slice(0, trainEnd), validation: records.slice(trainEnd, validationEnd), test: records.slice(validationEnd), shuffled: false };
}

function replayCandles(bars, options = {}) {
  if (!validBars(bars)) {
    return { schema: "candlemind-replay-v1", valid: false, error: "Invalid OHLCV input", records: [], patternStats: [] };
  }
  const maxBars = clampLimit(options.maxBars);
  const data = bars.length > maxBars ? bars.slice(-maxBars) : bars.slice();
  if (data.length < 2) {
    return { schema: "candlemind-replay-v1", valid: false, error: "At least two candles are required", records: [], patternStats: [] };
  }
  const atrPeriod = Number.isInteger(options.atrPeriod) && options.atrPeriod > 0 ? options.atrPeriod : 14;
  const flatAtrFraction = Number.isFinite(options.flatAtrFraction) && options.flatAtrFraction >= 0 ? options.flatAtrFraction : 0.05;
  const minMoveAbs = Number.isFinite(options.minMoveAbs) && options.minMoveAbs >= 0 ? options.minMoveAbs : 0;
  const candleLab = analyzeCandles(data);
  const studyResult = analyzeStudies(data, { period: atrPeriod });
  const signalResult = buildSignals(data);
  const records = [];

  for (let i = 0; i < data.length - 1; i++) {
    const current = data[i];
    const atrAtDecision = studyResult.studies.atr[i];
    const threshold = Math.max(minMoveAbs, atrAtDecision === null ? 0 : atrAtDecision * flatAtrFraction);
    const patterns = candleLab.candles[i].patterns;
    records.push({
      index: i,
      timestamp: current.timestamp ?? null,
      candle: { open: number(current.open), high: number(current.high), low: number(current.low), close: number(current.close), volume: current.volume ?? null },
      signal: signalResult.signals[i],
      features: {
        candleMetrics: candleLab.candles[i].metrics,
        patterns: patterns.map(pattern => ({ ...pattern })),
        indicators: Object.fromEntries(Object.entries(studyResult.studies).map(([key, series]) => [
          key, Array.isArray(series) ? series[i] : Object.fromEntries(Object.entries(series).map(([subKey, values]) => [subKey, values[i]]))
        ]))
      },
      nextTimestamp: data[i + 1].timestamp ?? null,
      nextOutcome: classifyOutcome(data[i + 1], threshold),
      nextBody: number(data[i + 1].close) - number(data[i + 1].open),
      outcomeThreshold: threshold
    });
  }

  const directional = records.filter(record => record.nextOutcome !== "FLAT");
  const signalStats = summarizeSignals(records);
  const split = options.includeSplit === false ? null : chronologicalSplit(records, options.splitRatios);
  const signalStatsBySplit = split ? {
    train: summarizeSignals(split.train),
    validation: summarizeSignals(split.validation),
    test: summarizeSignals(split.test)
  } : null;
  const overall = {
    evaluated: records.length,
    up: records.filter(record => record.nextOutcome === "UP").length,
    down: records.filter(record => record.nextOutcome === "DOWN").length,
    flat: records.filter(record => record.nextOutcome === "FLAT").length,
    directional: directional.length
  };
  return {
    schema: "candlemind-replay-v1",
    valid: true,
    candleCount: data.length,
    market: String(options.market || "unspecified").toUpperCase(),
    timeframe: options.timeframe || "unspecified",
    source: options.source || "unspecified",
    records,
    overall,
    signalStats,
    signalStatsBySplit,
    patternStats: summarizePatterns(records),
    chronologicalSplit: split,
    methodology: {
      featureTiming: "Features at index i use bars 0..i only",
      outcomeTiming: "The next candle i+1 is used only for outcome labeling",
      flatAtrFraction,
      minMoveAbs,
      atrPeriod,
      lookAheadFeatures: false
    },
    note: "Pattern hit rates are descriptive historical sample statistics, not calibrated probabilities or guarantees. Validate out of sample and by market, timeframe and data source."
  };
}

export { replayCandles, classifyOutcome, summarizePatterns, summarizeSignals, chronologicalSplit };
