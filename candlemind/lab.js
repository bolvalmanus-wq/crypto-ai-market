import { normalizeBars } from "./market-data.js";
import { replayCandles } from "./replay.js";
import { analyzeStudies } from "./indicators.js";
import { parseCandleFile } from "./import.js";
import { buildSignals } from "./signal.js";
import { createDemoBars } from "./demo-data.js";

const $ = id => document.getElementById(id);
let lastResult = null;
const esc = value => String(value ?? "").replace(/[&<>"']/g, ch => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
})[ch]);

function hideResults() {
  for (const id of ["summary", "patterns", "signals", "latest"]) $(id).hidden = true;
  lastResult = null;
  $("export").disabled = true;
}

function downloadJson(value, filename) {
  const blob = new Blob([JSON.stringify(value, null, 2)], { type: "application/json" });
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement("a");
  anchor.href = url;
  anchor.download = filename;
  anchor.click();
  URL.revokeObjectURL(url);
}

function showStats(normalized, replay) {
  const overall = replay.overall;
  const testRate = replay.signalStatsBySplit.test.directionalHitRate;
  const stats = [
    ["Candles", replay.candleCount], ["Evaluated", overall.evaluated],
    ["Next UP", overall.up], ["Next DOWN", overall.down], ["Flat", overall.flat],
    ["Missing volume", normalized.quality.missingVolume], ["Data gaps", normalized.quality.gaps],
    ["BUY signals", replay.signalStats.buy], ["SELL signals", replay.signalStats.sell],
    ["Test hit rate", testRate === null ? "—" : (testRate * 100).toFixed(1) + "%"]
  ];
  $("stats").innerHTML = stats.map(([label, value]) =>
    '<div class="stat"><b>' + esc(value) + '</b><span>' + esc(label) + "</span></div>"
  ).join("");
  $("method").textContent = "Source: " + normalized.metadata.source + " · " +
    normalized.metadata.symbol + " · " + normalized.metadata.timeframe + " · " +
    normalized.metadata.market + " · Features use current and earlier candles only; next candle is only an outcome label.";
  $("summary").hidden = false;

  $("patternRows").innerHTML = replay.patternStats.length
    ? replay.patternStats.map(pattern => "<tr><td>" + esc(pattern.label) + "</td><td>" +
      esc(pattern.samples) + '</td><td class="good">' + esc(pattern.correct) +
      '</td><td class="bad">' + esc(pattern.incorrect) + "</td><td>" +
      esc(pattern.flat) + "</td><td>" +
      (pattern.hitRate === null ? "—" : esc((pattern.hitRate * 100).toFixed(1) + "%")) +
      "</td></tr>").join("")
    : '<tr><td colspan="6">এই ডেটায় কোনো directional pattern পাওয়া যায়নি।</td></tr>';
  $("patterns").hidden = false;

  const studies = analyzeStudies(normalized.bars).latest;
  const studyRows = [];
  for (const [key, value] of Object.entries(studies)) {
    if (value && typeof value === "object") {
      for (const [subKey, number] of Object.entries(value)) studyRows.push([key + " · " + subKey, number]);
    } else studyRows.push([key, value]);
  }
  $("studyRows").innerHTML = studyRows.map(([key, value]) =>
    "<tr><td>" + esc(key) + "</td><td>" +
    (value === null || !Number.isFinite(value) ? "Warm-up / N/A" : esc(Number(value).toFixed(6))) +
    "</td></tr>"
  ).join("");
  $("latest").hidden = false;

  const current = buildSignals(normalized.bars).signals.at(-1);
  const card = $("signalCard");
  card.className = "signal-card " + (current.action === "BUY" ? "buy" :
    current.action === "SELL" ? "sell" : "analyzing");
  $("currentSignal").textContent = current.action;
  $("currentMeta").textContent = current.ready
    ? "Score " + current.score + " · Strength " + current.strengthScore + "/100"
    : "পর্যাপ্ত তথ্য পাওয়া যাচ্ছে না — কোনো দিকনির্দেশক সিগন্যাল নেই";
  $("currentReasons").textContent = current.reasons.join(" | ");

  const split = replay.signalStatsBySplit;
  $("signalRows").innerHTML = ["train", "validation", "test"].map(name => {
    const row = split[name];
    const rate = row.directionalHitRate === null ? "—" :
      (row.directionalHitRate * 100).toFixed(1) + "%";
    return "<tr><td>" + name + "</td><td>" + row.evaluated + "</td><td>" +
      row.buy + "</td><td>" + row.sell + "</td><td>" + row.correct +
      "</td><td>" + row.incorrect + "</td><td>" + row.flat +
      "</td><td>" + rate + "</td></tr>";
  }).join("");
  $("signals").hidden = false;
}

function runAnalysis(bars, metadata) {
  hideResults();
  $("status").textContent = "ফাইল যাচাই ও replay চলছে…";
  try {
    const normalized = normalizeBars(bars, metadata);
    if (!normalized.valid) throw new Error(normalized.error +
      (normalized.row !== undefined ? " (row " + (normalized.row + 1) + ")" : ""));
    const replay = replayCandles(normalized.bars, {
      market: normalized.metadata.market,
      timeframe: normalized.metadata.timeframe,
      source: normalized.metadata.source
    });
    if (!replay.valid) throw new Error(replay.error);
    lastResult = { metadata: normalized.metadata, quality: normalized.quality, replay };
    showStats(normalized, replay);
    $("status").textContent = "সফল: " + normalized.bars.length +
      "টি closed candle যাচাই হয়েছে। ফলাফল লোকাল ব্রাউজারেই তৈরি হয়েছে।";
    $("export").disabled = false;
    return true;
  } catch (error) {
    hideResults();
    $("status").textContent = "বিশ্লেষণ করা যায়নি: " + (error?.message || "অজানা ত্রুটি");
    return false;
  }
}

async function checkApiHealth() {
  const target = $("apiHealth");
  try {
    const response = await fetch("/api/candlemind/health", {
      headers: { Accept: "application/json" }, cache: "no-store"
    });
    const data = await response.json();
    if (!response.ok || data?.schema !== "candlemind-health-v1" || data.status !== "ok") {
      throw new Error("Backend health check failed");
    }
    target.textContent = "Backend API: সংযুক্ত · read-only research mode";
    target.className = "good";
  } catch {
    target.textContent = "Backend API: পাওয়া যাচ্ছে না · CSV/JSON লোকাল বিশ্লেষণ চালু";
    target.className = "warn";
  }
}

async function analyze() {
  const file = $("file").files[0];
  if (!file) return;
  if (file.size > 20 * 1024 * 1024) {
    $("status").textContent = "ফাইল ২০ MB-এর বেশি। ছোট CSV/JSON ফাইল ব্যবহার করুন।";
    return;
  }
  $("analyze").disabled = true;
  try {
    const bars = parseCandleFile(await file.text(), file.name);
    runAnalysis(bars, {
      symbol: $("symbol").value, timeframe: $("timeframe").value,
      market: $("market").value, source: $("source").value
    });
  } catch (error) {
    hideResults();
    $("status").textContent = "বিশ্লেষণ করা যায়নি: " + (error?.message || "অজানা ত্রুটি");
  } finally {
    $("analyze").disabled = false;
  }
}

$("file").addEventListener("change", () => {
  $("analyze").disabled = !$("file").files.length;
  $("analyze").textContent = $("file").files.length ? "বিশ্লেষণ শুরু করুন" : "ফাইল নির্বাচন করুন";
});
$("analyze").addEventListener("click", analyze);

$("otcFetch").addEventListener("click", async () => {
  const button = $("otcFetch");
  button.disabled = true;
  hideResults();
  try {
    // The provider requires a lower-case "_otc" suffix; normalize the suffix
    // after upper-casing the instrument code to avoid accidental 400 responses.
    const symbol = $("symbol").value.trim().toUpperCase().replace(/_OTC$/, "_otc");
    if (!/^[A-Z0-9]{3,18}_otc$/.test(symbol)) {
      throw new Error("OTC Symbol অবশ্যই EURUSD_otc-এর মতো হতে হবে।");
    }
    const tfMap = { "1M": 60, "5M": 300, "15M": 900, "30M": 1800, "1H": 3600, "4H": 14400 };
    const timeframe = $("timeframe").value;
    $("status").textContent = "তৃতীয় পক্ষের OTC feed থেকে closed candles আনা হচ্ছে…";
    const response = await fetch("/api/candlemind/otc?symbol=" +
      encodeURIComponent(symbol) + "&tf=" + tfMap[timeframe] + "&limit=300", {
      headers: { Accept: "application/json" }, cache: "no-store"
    });
    const payload = await response.json();
    if (!response.ok) throw new Error((payload.error || "OTC request failed") +
      (payload.setup ? " — " + payload.setup : "") +
      (payload.detail ? " — " + payload.detail : ""));
    if (!Array.isArray(payload.bars) || !payload.metadata?.symbol || !payload.metadata?.source) {
      throw new Error("OTC provider response format is invalid");
    }
    $("market").value = "OTC";
    $("source").value = payload.metadata.source;
    const ok = runAnalysis(payload.bars, {
      symbol: payload.metadata.symbol, timeframe, market: "OTC", source: payload.metadata.source
    });
    if (ok) $("status").textContent = "OTC feed থেকে " + payload.bars.length +
      "টি closed candle এসেছে। Provider gaps: " +
      (payload.metadata.providerGaps?.missingBars ?? "অজানা") +
      ". ব্রোকার চার্টের সঙ্গে symbol/time/price মিলিয়ে নিন।";
  } catch (error) {
    hideResults();
    $("status").textContent = "OTC ডেটা আনা যায়নি: " + (error?.message || "অজানা ত্রুটি");
  } finally {
    button.disabled = false;
  }
});

$("demo").addEventListener("click", () => {
  const bars = createDemoBars();
  $("symbol").value = "DEMO-ASSET";
  $("timeframe").value = "1M";
  $("market").value = "DEMO";
  $("source").value = "Synthetic demo data — NOT a live market feed";
  runAnalysis(bars, {
    symbol: "DEMO-ASSET", timeframe: "1M", market: "DEMO",
    source: "Synthetic demo data — NOT a live market feed"
  });
  $("status").textContent = "Demo data বিশ্লেষণ হয়েছে। এটি কৃত্রিম ডেটা, বাস্তব মার্কেট নয়।";
});

$("template").addEventListener("click", () => {
  const rows = [
    { timestamp: "2024-01-01T00:00:00.000Z", open: 100, high: 101, low: 99.5, close: 100.5, volume: 1200 },
    { timestamp: "2024-01-01T00:01:00.000Z", open: 100.5, high: 101.4, low: 100.2, close: 101.1, volume: 1350 },
    { timestamp: "2024-01-01T00:02:00.000Z", open: 101.1, high: 101.3, low: 100.4, close: 100.7, volume: 980 }
  ];
  downloadJson({ bars: rows }, "candlemind-candle-template.json");
});
$("export").addEventListener("click", () => {
  if (lastResult) downloadJson(lastResult, "candlemind-replay-results.json");
});

checkApiHealth();
