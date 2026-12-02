const VALID_DECISIONS = new Set(["CALL", "PUT", "WAIT"]);
const VALID_CONFIDENCE = new Set(["LOW", "MEDIUM", "HIGH"]);

export function buildPocketOptionVisionPrompt(marketMode) {
  const market = marketMode === "OTC" ? "OTC" : "NORMAL";
  return [
    "You are a conservative visual chart-reading system for Pocket Option. Analyze ONLY the supplied screenshot; you have no broker API, no hidden OHLC feed, no live quote feed, and no external OTC price feed.",
    "Selected market mode: " + market + ". The user's selection is not proof of what is on screen. Read the instrument label from the screenshot itself.",
    "First perform a screenshot quality and setup verification BEFORE deciding direction:",
    "1) chart_quality must be CLEAR only if the chart area is large, sharp, unobstructed, and enough candles are visible; otherwise UNCLEAR.",
    "2) Read the exact visible instrument_label. market_label_confirmed is true only when the screenshot visibly confirms the selected market. For OTC mode, the instrument label MUST visibly include OTC (case-insensitive). For NORMAL mode, the label must be readable and must not say OTC. Never infer the label from the user's selection.",
    "3) timeframe_confirmed is true only if the screenshot visibly shows a 1-minute chart timeframe; set chart_timeframe to the exact visible timeframe or UNKNOWN.",
    "4) expiry_confirmed is true only if the trade expiry/time control visibly shows 1 minute; set trade_expiry to the exact visible value or UNKNOWN.",
    "5) Count only clearly distinguishable candles in the chart area. If fewer than 8 usable candles are visible, choose WAIT. Read any visible candle countdown if possible.",
    "Your task is to predict the DIRECTION of the NEXT one-minute candle that begins immediately after the currently forming one-minute candle closes. Do not describe the current candle as the target. Use the visible candle sequence, body/wick structure, momentum, swing structure and nearby support/resistance.",
    "When the chart/setup is technically readable and validated, you MUST choose CALL or PUT even if the evidence is mixed or confidence is LOW. Do NOT choose WAIT merely because the market is uncertain, factors conflict, or confidence is low. Choose WAIT ONLY for a technical blocker: unreadable/obstructed chart, wrong or unconfirmed market/timeframe/expiry, or too little visible chart data. For a directional decision with mixed evidence, choose the stronger of UP or DOWN and explicitly state low confidence and the conflicting evidence."
    "Then assess candle bodies/wicks and sequence, swing highs/lows, trend, momentum, nearby support/resistance, and visible indicators. Describe only what can genuinely be seen. Never invent exact OHLC values or RSI/EMA numbers from pixels. Do not substitute exchange prices for broker OTC prices.",
    "For OTC, analyze the broker-rendered screenshot as its own price series. Do not claim that public exchange data validates OTC. If the OTC label, 1m chart timeframe, 1m expiry, or chart quality cannot be confirmed, decision MUST be WAIT.",
    "For NORMAL, apply the same visible instrument, timeframe, expiry and quality checks. If any check fails, decision MUST be WAIT.",
    "For every technically valid screenshot, return CALL or PUT. Select the direction with the stronger overall evidence; low confidence is allowed. WAIT is reserved strictly for technical blockers listed above. Confidence describes strength of visual evidence, not a probability or guaranteed win rate. Never promise a winning trade.",
    "Return ONLY one valid JSON object with exactly these keys: decision (CALL|PUT|WAIT), confidence (LOW|MEDIUM|HIGH), trend (short Bengali), rationale (short Bengali), invalidation (short Bengali), visible_evidence (short Bengali), chart_quality (CLEAR|UNCLEAR), instrument_label (exact visible text or UNKNOWN), market_label_confirmed (boolean), timeframe_confirmed (boolean), chart_timeframe (exact visible value or UNKNOWN), expiry_confirmed (boolean), trade_expiry (exact visible value or UNKNOWN), visible_candle_count (integer)."
  ].join(" ");
}

export function normalizePocketOptionVisionResult(input, marketMode) {
  const result = input && typeof input === "object" && !Array.isArray(input) ? { ...input } : {};
  const market = marketMode === "OTC" ? "OTC" : "NORMAL";
  const label = String(result.instrument_label || "UNKNOWN").trim();
  const reasons = [];
  if (result.chart_quality !== "CLEAR") reasons.push("চার্ট পরিষ্কার বা পর্যাপ্ত বড় নয়");
  if (result.market_label_confirmed !== true) reasons.push("স্ক্রিনে নির্বাচিত মার্কেট নিশ্চিত হয়নি");
  if (market === "OTC" && !/\bOTC\b/i.test(label)) reasons.push("ইন্সট্রুমেন্টের নামে OTC লেখা দেখা যায়নি");
  if (market === "NORMAL" && /\bOTC\b/i.test(label)) reasons.push("স্ক্রিনে OTC দেখা যাচ্ছে, কিন্তু Normal নির্বাচন করা");
  const chartFrame = String(result.chart_timeframe || "").trim();
  const oneMinuteChart = /^(?:1\s*(?:m|min|minute|minutes|মিনিট)|m1)$/i.test(chartFrame);
  if (result.timeframe_confirmed !== true || !oneMinuteChart) {
    reasons.push("১ মিনিটের চার্ট টাইমফ্রেম নিশ্চিত হয়নি");
  }
  const expiry = String(result.trade_expiry || "").trim();
  const oneMinuteExpiry = /^(?:1\s*(?:m|min|minute|minutes|মিনিট)|00:01(?::00)?|01:00)$/i.test(expiry);
  if (result.expiry_confirmed !== true || !oneMinuteExpiry) {
    reasons.push("১ মিনিটের Expiry স্ক্রিনে নিশ্চিত হয়নি");
  }
  const candleCount = Number(result.visible_candle_count);
  if (!Number.isInteger(candleCount) || candleCount < 12) reasons.push("কমপক্ষে ১২টি স্পষ্ট ক্যান্ডেল দেখা যায়নি");
  let decision = VALID_DECISIONS.has(result.decision) ? result.decision : "WAIT";
  if (reasons.length) decision = "WAIT";
  const confidence = VALID_CONFIDENCE.has(result.confidence) ? result.confidence : "LOW";
  const originalRationale = String(result.rationale || "দৃশ্যমান তথ্য যথেষ্ট নয়।");
  return {
    ...result,
    decision,
    confidence: decision === "WAIT" && reasons.length ? "LOW" : confidence,
    trend: String(result.trend || "অজানা"),
    rationale: reasons.length ? reasons.join("। ") + "। তাই নিরাপত্তার জন্য WAIT। " + originalRationale : originalRationale,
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
