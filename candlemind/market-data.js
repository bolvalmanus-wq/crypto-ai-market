// CANDLEMIND AI — source-aware OHLCV normalization and reconciliation.
// This module accepts user-supplied/API data; it does not fetch a market feed.
const finite = value => value !== null && value !== undefined && String(value).trim() !== "" && Number.isFinite(Number(value));
const asNumber = value => Number(value);

function normalizeBars(input, metadata = {}) {
  const market = String(metadata.market || "").toUpperCase();
  const timeframe = String(metadata.timeframe || "").toUpperCase();
  const source = String(metadata.source || "").trim();
  const symbol = String(metadata.symbol || "").trim().toUpperCase();
  if (!["REGULAR", "OTC", "DEMO"].includes(market)) return { valid: false, error: "market must be REGULAR, OTC or DEMO", bars: [] };
  if (!timeframe || !source || !symbol) return { valid: false, error: "symbol, timeframe and source metadata are required", bars: [] };
  if (!Array.isArray(input) || input.length < 2) return { valid: false, error: "At least two OHLCV rows are required", bars: [] };

  const bars = [];
  for (let i = 0; i < input.length; i++) {
    const row = input[i];
    const timestamp = typeof row.timestamp === "number" ? row.timestamp : Date.parse(row.timestamp);
    if (!Number.isFinite(timestamp) || !["open","high","low","close"].every(key => finite(row[key]))) {
      return { valid: false, error: "Invalid timestamp or OHLC value", row: i, bars: [] };
    }
    const bar = {
      timestamp,
      open: asNumber(row.open), high: asNumber(row.high), low: asNumber(row.low), close: asNumber(row.close),
      volume: row.volume === undefined || row.volume === "" || row.volume === null ? null : asNumber(row.volume),
      confirmed: row.confirmed !== false
    };
    if (bar.high < bar.low || bar.open < bar.low || bar.open > bar.high || bar.close < bar.low || bar.close > bar.high ||
        (bar.volume !== null && (!Number.isFinite(bar.volume) || bar.volume < 0))) {
      return { valid: false, error: "OHLCV bounds are inconsistent", row: i, bars: [] };
    }
    if (bars.length && timestamp <= bars[bars.length - 1].timestamp) {
      return { valid: false, error: "Timestamps must be strictly increasing with no duplicates", row: i, bars: [] };
    }
    bars.push(bar);
  }
  if (bars.some(bar => !bar.confirmed)) return { valid: false, error: "Unclosed candles must be excluded before replay", bars: [] };
  return {
    valid: true, bars,
    metadata: { symbol, timeframe, market, source, timestampUnit: "milliseconds" },
    quality: {
      rows: bars.length,
      missingVolume: bars.filter(bar => bar.volume === null).length,
      gaps: bars.slice(1).reduce((count, bar, i) => {
        const expected = timeframeMilliseconds(timeframe);
        return count + (expected && bar.timestamp - bars[i].timestamp > expected * 1.5 ? 1 : 0);
      }, 0)
    }
  };
}

function timeframeMilliseconds(timeframe) {
  const value = String(timeframe || "").toUpperCase();
  const match = /^(?:(\d+)(S|M|H|D)|(S|M|H|D)(\d+))$/.exec(value);
  if (!match) return null;
  const amount = Number(match[1] || match[4]);
  const unit = match[2] || match[3];
  return amount * ({ S: 1000, M: 60000, H: 3600000, D: 86400000 })[unit];
}

function reconcileSources(primary, secondary) {
  if (!primary?.valid || !secondary?.valid) return { compatible: false, reason: "Both normalized datasets must be valid" };
  const a = primary.metadata, b = secondary.metadata;
  const checks = {
    symbol: a.symbol === b.symbol,
    timeframe: a.timeframe === b.timeframe,
    market: a.market === b.market,
    timestamps: primary.bars.length === secondary.bars.length &&
      primary.bars.every((bar, i) => bar.timestamp === secondary.bars[i].timestamp)
  };
  return { compatible: Object.values(checks).every(Boolean), checks,
    reason: Object.values(checks).every(Boolean) ? "Metadata and candle boundaries align" : "Sources differ; do not merge these datasets" };
}

export { normalizeBars, reconcileSources, timeframeMilliseconds };
