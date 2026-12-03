// Pure local-file import helpers for CANDLEMIND AI. No network or storage access.
function parseTimestamp(value) {
  if (typeof value === "number" || /^\d+(?:\.\d+)?$/.test(String(value ?? "").trim())) {
    const numeric = Number(value);
    if (!Number.isFinite(numeric) || numeric <= 0) return NaN;
    // Unix seconds are commonly exported by charting tools; normalize to milliseconds.
    return numeric < 1e12 ? numeric * 1000 : numeric;
  }
  return Date.parse(String(value ?? ""));
}

function splitCsvLine(line) {
  const cells = [];
  let value = "", quoted = false;
  for (let i = 0; i < line.length; i++) {
    const char = line[i];
    if (char === '"' && line[i + 1] === '"' && quoted) {
      value += '"'; i++;
    } else if (char === '"') {
      quoted = !quoted;
    } else if (char === "," && !quoted) {
      cells.push(value.trim()); value = "";
    } else {
      value += char;
    }
  }
  if (quoted) throw new Error("CSV contains an unclosed quoted field");
  cells.push(value.trim());
  return cells;
}

function parseCsv(text) {
  const lines = String(text).replace(/^\uFEFF/, "").split(/\r?\n/).filter(line => line.trim());
  if (lines.length < 3) throw new Error("CSV needs a header and at least two candle rows");
  const headers = splitCsvLine(lines[0]).map(value => value.toLowerCase());
  if (new Set(headers).size !== headers.length) throw new Error("CSV contains duplicate column names");
  for (const required of ["timestamp", "open", "high", "low", "close"]) {
    if (!headers.includes(required)) throw new Error("CSV is missing required column: " + required);
  }
  return lines.slice(1).map((line, index) => {
    const cells = splitCsvLine(line);
    if (cells.length > headers.length) throw new Error("CSV row " + (index + 2) + " has more fields than the header");
    const row = {};
    headers.forEach((header, i) => { row[header] = cells[i] ?? ""; });
    if (!row.timestamp) throw new Error("CSV row " + (index + 2) + " has no timestamp");
    return row;
  });
}

function normalizeImportedRows(rows) {
  if (!Array.isArray(rows)) throw new TypeError("Candle data must be an array");
  return rows.map((row, index) => {
    if (!row || typeof row !== "object") throw new Error("Candle row " + (index + 1) + " is not an object");
    const timestamp = parseTimestamp(row.timestamp ?? row.time ?? row.date);
    if (!Number.isFinite(timestamp)) throw new Error("Candle row " + (index + 1) + " has an invalid timestamp");
    const values = {};
    for (const key of ["open", "high", "low", "close"]) {
      values[key] = Number(row[key]);
      if (row[key] === null || row[key] === "" || !Number.isFinite(values[key])) {
        throw new Error("Candle row " + (index + 1) + " has invalid " + key);
      }
    }
    const volume = row.volume === "" || row.volume === null || row.volume === undefined ? null : Number(row.volume);
    if (volume !== null && (!Number.isFinite(volume) || volume < 0)) {
      throw new Error("Candle row " + (index + 1) + " has invalid volume");
    }
    return { timestamp, ...values, volume, confirmed: row.confirmed !== false };
  });
}

function parseCandleFile(text, filename = "candles.csv") {
  let rows;
  if (String(filename).toLowerCase().endsWith(".json")) {
    const parsed = JSON.parse(text);
    rows = Array.isArray(parsed) ? parsed : parsed?.bars;
    if (!Array.isArray(rows)) throw new Error("JSON must be an array or contain a bars array");
  } else {
    rows = parseCsv(text);
  }
  return normalizeImportedRows(rows);
}

export { parseTimestamp, parseCsv, normalizeImportedRows, parseCandleFile };
