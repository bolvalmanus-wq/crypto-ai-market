const VALID_DECISIONS = new Set(["CALL", "PUT", "WAIT"]);
const VALID_CONFIDENCE = new Set(["LOW", "MEDIUM", "HIGH"]);

export function buildPocketOptionVisionPrompt(marketMode) {
  const market = marketMode === "OTC" ? "OTC" : "NORMAL";
  return [
    "You are a conservative visual chart-reading system for Pocket Option. Analyze ONLY the supplied screenshot; you have no broker API, no hidden OHLC feed, no live quote feed, and no external OTC price feed.",
    "Selected market mode: " + market + ". The user's selection is not proof of what is on screen. Read the instrument label from the screenshot itself.",
    "First check only whether the screenshot itself is technically usable: the chart must be visible, reasonably sharp, unobstructed, and contain at least 8 distinguishable candles. If not, choose WAIT and explain the technical problem.",
    "The selected market mode (OTC or NORMAL) is supplied by the app. Analyze the chart shown in the screenshot as-is. Read instrument/timeframe/expiry labels if visible, but missing or unreadable labels are NOT by themselves a reason to choose WAIT. Never invent labels or values.",
    "Your task is to predict the DIRECTION of the NEXT one-minute candle that begins immediately after the currently forming one-minute candle closes. Do not describe the current candle as the target. Use the visible candle sequence, body/wick structure, momentum, swing structure and nearby support/resistance.",
    "When the chart/setup is technically readable and validated, you MUST choose CALL or PUT even if the evidence is mixed or confidence is LOW. Do NOT choose WAIT merely because the market is uncertain, factors conflict, or confidence is low. Choose WAIT ONLY for a technical blocker: unreadable/obstructed chart, or too little visible chart data. For a directional decision with mixed evidence, choose the stronger of UP or DOWN and explicitly state low confidence and the conflicting evidence.",
    "Then assess candle bodies/wicks and sequence, swing highs/lows, trend, momentum, nearby support/resistance, and visible indicators. Describe only what can genuinely be seen. Never invent exact OHLC values or RSI/EMA numbers from pixels. Do not substitute exchange prices for broker OTC prices.",
    "For OTC, analyze the broker-rendered screenshot as its own price series. Do not claim that public exchange data validates OTC. For NORMAL, analyze the visible broker chart. In either mode, do not require market/timeframe/expiry labels to be visible before choosing a direction.",
    "For every technically usable screenshot with at least 8 distinguishable candles, return CALL or PUT. Select the stronger direction even when evidence conflicts; use LOW confidence and explain uncertainty rather than WAIT. WAIT is allowed only when the screenshot/chart is technically unusable or fewer than 8 candles can be read. Confidence is not a probability or guaranteed win rate.",
    "Return ONLY one valid JSON object with exactly these keys: decision (CALL|PUT|WAIT), confidence (LOW|MEDIUM|HIGH), trend (short Bengali), rationale (short Bengali), invalidation (short Bengali), visible_evidence (short Bengali), chart_quality (CLEAR|UNCLEAR), instrument_label (exact visible text or UNKNOWN), market_label_confirmed (boolean), timeframe_confirmed (boolean), chart_timeframe (exact visible value or UNKNOWN), expiry_confirmed (boolean), trade_expiry (exact visible value or UNKNOWN), visible_candle_count (integer)."
  ].join(" ");
}

export function normalizePocketOptionVisionResult(input, marketMode) {
  const result = input && typeof input === "object" && !Array.isArray(input) ? { ...input } : {};
  const market = marketMode === "OTC" ? "OTC" : "NORMAL";
  const label = String(result.instrument_label || "UNKNOWN").trim();
  const reasons = [];
  if (result.chart_quality !== "CLEAR") reasons.push("চার্ট পরিষ্কার বা পর্যাপ্ত বড় নয়");
  // Market/timeframe/expiry labels can be absent or rendered differently in screenshots.
  // They are informational only; do not block a directional signal on label OCR.
  const candleCount = Number(result.visible_candle_count);
  if (!Number.isInteger(candleCount) || candleCount < 8) reasons.push("কমপক্ষে ৮টি স্পষ্ট ক্যান্ডেল দেখা যায়নি");
  let decision = VALID_DECISIONS.has(result.decision) ? result.decision : "WAIT";
  if (reasons.length) {
    decision = "WAIT";
  } else if (decision === "WAIT") {
    // The model may still emit WAIT for uncertainty. Use its own visual trend/evidence
    // to select a direction; reserve WAIT for screenshot/data-quality blockers only.
    const trend = String(result.trend || "").toLowerCase();
    const trendUp = /bull|uptrend|upward|বুলিশ|ঊর্ধ্ব|উর্ধ্ব|উপরে|উঠতি|বাড়তি|বৃদ্ধি|call/.test(trend);
    const trendDown = /bear|downtrend|downward|বেয়ারিশ|বিয়ারিশ|নিম্ন|নিচে|পতন|কমতি|put/.test(trend);
    const cues = [result.visible_evidence, result.rationale, result.invalidation]
      .filter(Boolean).join(" ").toLowerCase();
    const up = /bull|uptrend|upward|বুলিশ|ঊর্ধ্ব|উর্ধ্ব|উপরে|উঠতি|বাড়তি|বৃদ্ধি|call/.test(cues);
    const down = /bear|downtrend|downward|বেয়ারিশ|বিয়ারিশ|নিম্ন|নিচে|পতন|কমতি|put/.test(cues);
    decision = trendUp && !trendDown ? "CALL" : trendDown && !trendUp ? "PUT"
      : up && !down ? "CALL" : down && !up ? "PUT" : "CALL";
  }
  const confidence = VALID_CONFIDENCE.has(result.confidence) ? result.confidence : "LOW";
  const originalRationale = String(result.rationale || "দৃশ্যমান তথ্য যথেষ্ট নয়।");
  return {
    ...result,
    decision,
    confidence: decision === "WAIT" && reasons.length ? "LOW" : confidence,
    trend: String(result.trend || "অজানা"),
    rationale: reasons.length
      ? reasons.join("। ") + "। তাই প্রযুক্তিগত কারণে WAIT। " + originalRationale
      : result.decision === "WAIT"
        ? "চার্ট পড়া গেছে, তবে AI WAIT দিয়েছিল; দুর্বল দিকনির্দেশ বেছে নেওয়া হয়েছে। " + originalRationale
        : originalRationale,
    invalidation: String(result.invalidation || ""),
    visible_evidence: String(result.visible_evidence || ""),
    chart_quality: result.chart_quality === "CLEAR" ? "CLEAR" : "UNCLEAR",
    instrument_label: label || "UNKNOWN",
    market_label_confirmed: result.market_label_confirmed === true,
    timeframe_confirmed: result.timeframe_confirmed === true,
    chart_timeframe: String(result.chart_timeframe || "UNKNOWN"),
    expiry_confirmed: result.expiry_confirmed === true,
    trade_expiry: String(result.trade_expiry || "UNKNOWN"),
    visible_candle_count: Number.isInteger(candleCount) ? candleCount : 0,
    validation_reasons: reasons
  };
}
