const MAX_IMAGE_BYTES = 8 * 1024 * 1024;
const MIME_TYPES = new Set(["image/png", "image/jpeg", "image/webp"]);

const STRATEGY = `You are CANDLEMIND AI, a conservative visual price-action chart analyst.
Analyze only what is visibly supported by the screenshot. Never invent prices, levels, candles, or market structure.
Trend:
- Uptrend requires visible Higher Highs AND Higher Lows. Only BUY may be considered.
- Downtrend requires visible Lower Lows AND Lower Highs. Only SELL may be considered.
Location:
- BUY requires price near a clearly visible support zone in an uptrend.
- SELL requires price near a clearly visible resistance zone in a downtrend.
Rejection:
- BUY requires visible bullish rejection at support, such as a meaningful lower wick and bullish response.
- SELL requires visible bearish rejection at resistance, such as a meaningful upper wick and bearish response.
Return WAIT if trend, level, rejection, or chart visibility is unclear; if price is mid-range; or if conditions conflict.
A valid BUY requires all three: uptrend, support proximity, bullish rejection.
A valid SELL requires all three: downtrend, resistance proximity, bearish rejection.
Return only JSON: {"signal":"BUY|SELL|WAIT","reason":"one short sentence in English"}.
Do not provide confidence percentages, prices, or extra fields.`;

function response(data, status = 200) {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });
}

function bytesToBase64(bytes) {
  let binary = "";
  for (const byte of bytes) binary += String.fromCharCode(byte);
  return btoa(binary);
}

function base64ToBytes(value) {
  const binary = atob(value);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) bytes[i] = binary.charCodeAt(i);
  return bytes;
}

async function encryptionKey(secret) {
  if (!/^[a-f0-9]{64}$/i.test(secret || "")) throw new Error("API_KEY_ENCRYPTION_SECRET must be 64 hexadecimal characters.");
  const raw = new Uint8Array(secret.match(/.{2}/g).map(x => parseInt(x, 16)));
  return crypto.subtle.importKey("raw", raw, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
}

async function encryptSecret(value, secret) {
  const key = await encryptionKey(secret);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ciphertext = await crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, new TextEncoder().encode(value));
  return JSON.stringify({ version: 1, iv: bytesToBase64(iv), data: bytesToBase64(new Uint8Array(ciphertext)) });
}

async function decryptSecret(value, secret) {
  const record = JSON.parse(value);
  if (record.version !== 1) throw new Error("Unsupported encrypted secret version.");
  const key = await encryptionKey(secret);
  const plaintext = await crypto.subtle.decrypt({ name: "AES-GCM", iv: base64ToBytes(record.iv) }, key, base64ToBytes(record.data));
  return new TextDecoder().decode(plaintext);
}

function detectProvider(apiKey, requested) {
  if (requested === "gemini" || requested === "openai") return requested;
  if (apiKey.startsWith("AIza")) return "gemini";
  if (apiKey.startsWith("sk-")) return "openai";
  throw new Error("Provider শনাক্ত করা যায়নি; Gemini অথবা OpenAI নির্বাচন করুন।");
}

function parseImage(body) {
  let mimeType = body.mimeType || "image/png";
  let base64 = body.image || body.imageBase64;
  if (typeof base64 !== "string") throw new Error("Base64 image অনুপস্থিত।");
  const dataUrl = base64.match(/^data:(image\/(?:png|jpeg|webp));base64,([A-Za-z0-9+/=]+)$/);
  if (dataUrl) {
    mimeType = dataUrl[1];
    base64 = dataUrl[2];
  }
  if (!MIME_TYPES.has(mimeType)) throw new Error("শুধু PNG, JPEG এবং WebP ছবি গ্রহণযোগ্য।");
  if (!/^[A-Za-z0-9+/]+={0,2}$/.test(base64) || base64.length % 4 !== 0) throw new Error("Base64 image সঠিক নয়।");
  const size = Math.floor(base64.length * 3 / 4);
  if (!size || size > MAX_IMAGE_BYTES) throw new Error("ছবির আকার ৮ MB-এর বেশি হতে পারবে না।");
  return { mimeType, base64 };
}

function validateResult(raw) {
  const parsed = JSON.parse(raw.replace(/^\s*```(?:json)?\s*/i, "").replace(/\s*```\s*$/, ""));
  const signal = String(parsed.signal || "").toUpperCase();
  if (!["BUY", "SELL", "WAIT"].includes(signal)) throw new Error("Vision model invalid signal দিয়েছে।");
  const reason = String(parsed.reason || "").replace(/[\r\n]+/g, " ").trim().slice(0, 240);
  if (!reason) throw new Error("Vision model কোনো কারণ দেয়নি।");
  return { signal, reason };
}

async function callGemini(apiKey, image) {
  const endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent";
  const res = await fetch(endpoint, {
    method: "POST",
    headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
    body: JSON.stringify({
      contents: [{ role: "user", parts: [{ text: STRATEGY }, { inline_data: { mime_type: image.mimeType, data: image.base64 } }] }],
      generationConfig: { temperature: 0.1, responseMimeType: "application/json" }
    })
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error?.message || "Gemini API request ব্যর্থ হয়েছে।");
  const text = data.candidates?.[0]?.content?.parts?.map(p => p.text || "").join("");
  if (!text) throw new Error("Gemini কোনো বিশ্লেষণ ফেরত দেয়নি।");
  return validateResult(text);
}

async function callOpenAI(apiKey, image) {
  const res = await fetch("https://api.openai.com/v1/responses", {
    method: "POST",
    headers: { "Content-Type": "application/json", "Authorization": "Bearer " + apiKey },
    body: JSON.stringify({
      model: "gpt-4.1-mini",
      store: false,
      input: [{ role: "user", content: [
        { type: "input_text", text: STRATEGY },
        { type: "input_image", image_url: "data:" + image.mimeType + ";base64," + image.base64, detail: "high" }
      ] }],
      text: { format: { type: "json_object" } },
      temperature: 0.1
    })
  });
  const data = await res.json();
  if (!res.ok) throw new Error(data.error?.message || "OpenAI API request ব্যর্থ হয়েছে।");
  const text = (data.output || []).flatMap(item => item.content || []).filter(item => item.type === "output_text").map(item => item.text).join("");
  if (!text) throw new Error("OpenAI কোনো বিশ্লেষণ ফেরত দেয়নি।");
  return validateResult(text);
}

async function authorized(request, env) {
  const supplied = request.headers.get("X-App-Token") || "";
  const expected = env.APP_TOKEN || "";
  if (!supplied || !expected) return false;
  const a = new TextEncoder().encode(supplied);
  const b = new TextEncoder().encode(expected);
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
  return diff === 0;
}

async function saveKey(request, env) {
  if (!env.CANDLEMIND_KEYS || !env.API_KEY_ENCRYPTION_SECRET) return response({ success: false, error: "KV বা encryption secret কনফিগার করা হয়নি।" }, 500);
  let body;
  try { body = await request.json(); } catch { return response({ success: false, error: "Request JSON সঠিক নয়।" }, 400); }
  const apiKey = typeof body.apiKey === "string" ? body.apiKey.trim() : "";
  if (apiKey.length < 20 || apiKey.length > 300) return response({ success: false, error: "API Key-এর দৈর্ঘ্য সঠিক নয়।" }, 400);
  let provider;
  try { provider = detectProvider(apiKey, body.provider || "auto"); } catch (e) { return response({ success: false, error: e.message }, 400); }
  try {
    const encrypted = await encryptSecret(apiKey, env.API_KEY_ENCRYPTION_SECRET);
    await env.CANDLEMIND_KEYS.put("ACTIVE_API_KEY", encrypted);
    await env.CANDLEMIND_KEYS.put("ACTIVE_PROVIDER", provider);
    return response({ success: true, provider });
  } catch (e) {
    return response({ success: false, error: "API Key সংরক্ষণ ব্যর্থ: " + (e.message || "অজানা encryption/KV সমস্যা") }, 500);
  }
}

async function analyze(request, env) {
  if (!await authorized(request, env) && !adminAuthorized(request, env)) return response({ success: false, error: "অননুমোদিত অনুরোধ। Admin পাসওয়ার্ড দিয়ে Scanner খুলুন।" }, 401);
  if (!env.CANDLEMIND_KEYS || !env.API_KEY_ENCRYPTION_SECRET) return response({ success: false, error: "সার্ভার কনফিগারেশন অসম্পূর্ণ।" }, 500);
  const length = Number(request.headers.get("Content-Length") || 0);
  if (length > 12 * 1024 * 1024) return response({ success: false, error: "Request body অতিরিক্ত বড়।" }, 413);
  let body;
  try { body = await request.json(); } catch { return response({ success: false, error: "Request JSON সঠিক নয়।" }, 400); }
  let image;
  try { image = parseImage(body); } catch (e) { return response({ success: false, error: e.message }, 400); }
  try {
    const stored = await env.CANDLEMIND_KEYS.get("ACTIVE_API_KEY");
    const provider = await env.CANDLEMIND_KEYS.get("ACTIVE_PROVIDER");
    if (!stored || !provider) return response({ success: false, error: "Admin পেজে আগে AI API Key সংরক্ষণ করুন।" }, 503);
    const apiKey = await decryptSecret(stored, env.API_KEY_ENCRYPTION_SECRET);
    const result = provider === "gemini" ? await callGemini(apiKey, image) : await callOpenAI(apiKey, image);
    return response({ success: true, signal: result.signal, reason: result.reason, provider, timestamp: new Date().toISOString() });
  } catch (e) {
    return response({ success: false, error: e.message || "Vision বিশ্লেষণ ব্যর্থ হয়েছে।" }, 502);
  }
}

function adminAuthorized(request, env) {
  const expected = env.ADMIN_PASSWORD || "";
  const header = request.headers.get("Authorization") || "";
  if (!expected || !header.startsWith("Basic ")) return false;
  try {
    const decoded = atob(header.slice(6));
    const separator = decoded.indexOf(":");
    if (separator < 0 || decoded.slice(0, separator) !== "admin") return false;
    const supplied = decoded.slice(separator + 1);
    const a = new TextEncoder().encode(supplied);
    const b = new TextEncoder().encode(expected);
    if (a.length !== b.length) return false;
    let diff = 0;
    for (let i = 0; i < a.length; i++) diff |= a[i] ^ b[i];
    return diff === 0;
  } catch {
    return false;
  }
}

function adminChallenge() {
  return new Response("Admin authentication required.", {
    status: 401,
    headers: { "WWW-Authenticate": 'Basic realm="CANDLEMIND Admin", charset="UTF-8"', "Cache-Control": "no-store" }
  });
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/save-key") {
      if (!adminAuthorized(request, env)) return adminChallenge();
      if (request.method !== "POST") return response({ success: false, error: "Method not allowed." }, 405);
      return saveKey(request, env);
    }
    if (url.pathname === "/analyze") {
      if (request.method !== "POST") return response({ success: false, error: "Method not allowed." }, 405);
      return analyze(request, env);
    }
    if (url.pathname === "/health") return response({ success: true, system: "CANDLEMIND AI", status: "online" });
    if ((url.pathname === "/" || url.pathname === "/index.html") && env.ASSETS) {
      if (!adminAuthorized(request, env)) return adminChallenge();
      return env.ASSETS.fetch(new Request(new URL("/index.html", url), { method: "GET" }));
    }
    if ((url.pathname === "/admin" || url.pathname === "/admin/") && env.ASSETS) {
      if (!adminAuthorized(request, env)) return adminChallenge();
      return env.ASSETS.fetch(new Request(new URL("/admin.html", url), { method: "GET" }));
    }
    return response({ success: false, error: "Not found." }, 404);
  }
};
