const VALID_DECISIONS = new Set(["CALL", "PUT", "WAIT"]);
const VALID_CONFIDENCE = new Set(["LOW", "MEDIUM", "HIGH"]);

function normalizedText(value) {
  return String(value || "").trim().toLowerCase();
}

function directionalCue(value) {
  const text = normalizedText(value);
  const up = /bull|uptrend|upward|higher high|higher low|breakout up|বুলিশ|ঊর্ধ্ব|উর্ধ্ব|উপরে|উঠতি|বাড়তি|বৃদ্ধি|ঊর্ধ্বমুখী|উর্ধ্বগামী|call/.test(text);
  const down = /bear|downtrend|downward|lower high|lower low|breakdown|বেয়ারিশ|বিয়ারিশ|নিম্ন|নিচে|পতন|কমতি|নিম্নমুখী|put/.test(text);
  if (up && !down) return "CALL";
  if (down && !up) return "PUT";
  return null;
}

export function buildPocketOptionVisionPrompt(marketMode) {
  const market = marketMode === "OTC" ? "OTC" : "NORMAL";
  return [
    "You are a careful visual chart analyst for Pocket Option. Analyze ONLY the supplied screenshot; you have no broker API, hidden OHLC feed, live quote feed, or external OTC price feed.",
    "Selected market mode: " + market + ". The app selection identifies the user's chosen mode; do not infer hidden market data.",
    "Determine whether the actual price chart is visible, sharp enough to distinguish recent candle bodies/wicks, and not substantially obstructed. Do not reject a chart merely because instrument, timeframe, expiry, or OTC labels are missing, cropped, or hard to read.",
    "Predict the direction of the NEXT one-minute candle that begins immediately after the currently forming one-minute candle closes. The screenshot may show the current candle still forming; do not mistake it for the target candle.",
    "Read the most recent visible candles first. Assess body size and color sequence, upper/lower wicks, consecutive closes, swing highs/lows, momentum acceleration or fading, rejection at visible support/resistance, breakout/retest behavior, and any clearly visible indicators. Give recent price action more weight than distant candles.",
    "Choose CALL for the stronger upward case or PUT for the stronger downward case whenever the chart is technically readable. Mixed evidence is not a reason to return WAIT: choose the side with the better evidence, mark confidence LOW, and state the conflicting evidence. Do not force HIGH confidence.",
    "Return WAIT only if the chart itself is technically unreadable/obstructed or there are fewer than 5 distinguishable candles. If the exact candle count is uncertain but recent candle structure is clearly visible, do not use WAIT; set visible_candle_count to your best conservative integer estimate.",
    "Do not invent OHLC, RSI, EMA, volume, exact prices, or indicator values. If an indicator is not clearly visible, say so. Treat OTC as the broker-rendered price series in this screenshot; public exchange prices cannot validate OTC.",
    "Output valid JSON only, with keys: decision (CALL|PUT|WAIT), directional_bias (UP|DOWN|UNCLEAR), confidence (LOW|MEDIUM|HIGH), trend (short Bengali), rationale (short Bengali with the main evidence and counter-evidence), invalidation (short Bengali), visible_evidence (short Bengali), chart_quality (CLEAR|UNCLEAR), visible_candle_count (integer), instrument_label (visible text or UNKNOWN), chart_timeframe (visible value or UNKNOWN), trade_expiry (visible value or UNKNOWN).",
    "The directional_bias must be UP or DOWN whenever you choose CALL or PUT. For a readable chart with mixed/weak evidence, still choose the stronger side and set confidence LOW. No guaranteed win rate or certainty claims."
  ].join(" ");
}

export function normalizePocketOptionVisionResult(input, marketMode) {
  const result = input && typeof input === "object" && !Array.isArray(input) ? { ...input } : {};
  const rawQuality = String(result.chart_quality || "").trim().toUpperCase();
  const rawCount = Number(result.visible_candle_count);
  const hasCount = Number.isInteger(rawCount) && rawCount >= 0;
  const evidenceText = [result.trend, result.rationale, result.visible_evidence].filter(Boolean).join(" ");
  const hasVisualEvidence = String(result.visible_evidence || result.rationale || "").trim().length > 8;
  const chartClear = ["CLEAR", "USABLE", "GOOD", "READABLE"].includes(rawQuality)
    || (!rawQuality && hasCount && rawCount >= 5 && hasVisualEvidence);
  const reasons = [];
  if (rawQuality === "UNCLEAR" || rawQuality === "UNREADABLE" || rawQuality === "OBSTRUCTED") {
    reasons.push("স্ক্রিনশটে চার্ট স্পষ্টভাবে পড়া যাচ্ছে না");
  } else if (!chartClear && !rawQuality) {
    reasons.push("চার্টের দৃশ্যমানতা যাচাই করা যায়নি");
  }
  if (hasCount && rawCount < 5) reasons.push("কমপক্ষে ৫টি ক্যান্ডেলও স্পষ্টভাবে দেখা যাচ্ছে না");

  let decision = VALID_DECISIONS.has(String(result.decision || "").toUpperCase())
    ? String(result.decision).toUpperCase() : "WAIT";
  if (reasons.length) {
    decision = "WAIT";
  } else if (decision === "WAIT") {
    const bias = String(result.directional_bias || "").toUpperCase();
    const trendDirection = directionalCue(result.trend);
    const evidenceDirection = directionalCue([result.visible_evidence, result.rationale].filter(Boolean).join(" "));
    if (bias === "UP") decision = "CALL";
    else if (bias === "DOWN") decision = "PUT";
    else if (trendDirection) decision = trendDirection;
    else if (evidenceDirection) decision = evidenceDirection;
    else reasons.push("AI চার্ট পড়লেও নির্ভরযোগ্য দিকনির্দেশ ফেরত দেয়নি");
  }

  const confidence = VALID_CONFIDENCE.has(String(result.confidence || "").toUpperCase())
    ? String(result.confidence).toUpperCase() : "LOW";
  const originalRationale = String(result.rationale || "দৃশ্যমান প্রমাণের বর্ণনা পাওয়া যায়নি।");
  const finalRationale = reasons.length
    ? reasons.join("। ") + "। " + originalRationale
    : result.decision === "WAIT"
      ? "অনিশ্চিত প্রমাণের মধ্যে দুর্বল দিকটি বেছে নেওয়া হয়েছে; ঝুঁকি বেশি। " + originalRationale
      : originalRationale;

  return {
    ...result,
    decision,
    directional_bias: decision === "CALL" ? "UP" : decision === "PUT" ? "DOWN" : "UNCLEAR",
    confidence: decision === "WAIT" ? "LOW" : confidence,
    trend: String(result.trend || "অজানা"),
    rationale: finalRationale,
    invalidation: String(result.invalidation || ""),
    visible_evidence: String(result.visible_evidence || ""),
    chart_quality: chartClear ? "CLEAR" : "UNCLEAR",
    instrument_label: String(result.instrument_label || "UNKNOWN"),
    market_label_confirmed: result.market_label_confirmed === true,
    timeframe_confirmed: result.timeframe_confirmed === true,
    chart_timeframe: String(result.chart_timeframe || "UNKNOWN"),
    expiry_confirmed: result.expiry_confirmed === true,
    trade_expiry: String(result.trade_expiry || "UNKNOWN"),
    visible_candle_count: hasCount ? rawCount : 0,
    validation_reasons: reasons
  };
}
