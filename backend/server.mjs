import http from "node:http";

const PORT = Number(process.env.PORT || 8787);
const AI_API_KEY = process.env.AI_API_KEY;
const AI_BASE_URL = process.env.AI_BASE_URL;
const AI_MODEL = process.env.AI_MODEL;
const ALLOWED_ORIGIN = process.env.ALLOWED_ORIGIN || "*";
const WINDOW_MS = 60_000;
const MAX_REQUESTS = 20;
const clients = new Map();

function send(res, status, data) {
  res.writeHead(status, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "Access-Control-Allow-Origin": ALLOWED_ORIGIN,
    "Access-Control-Allow-Headers": "Content-Type",
    "Access-Control-Allow-Methods": "POST, OPTIONS, GET"
  });
  res.end(JSON.stringify(data));
}

function allowed(ip) {
  const now = Date.now();
  const entry = clients.get(ip);
  if (!entry || now - entry.start >= WINDOW_MS) {
    clients.set(ip, { start: now, count: 1 });
    return true;
  }
  entry.count += 1;
  return entry.count <= MAX_REQUESTS;
}

const server = http.createServer(async (req, res) => {
  const pathname = new URL(req.url || "/", "http://localhost").pathname.replace(/\\/+$/, "") || "/";
  if (req.method === "OPTIONS") return send(res, 204, {});
  if (req.method === "GET" && (pathname === "/health" || pathname === "/")) {
    return send(res, 200, { ok: true, service: "JARVIS AI gateway" });
  }
  if (req.method !== "POST" || pathname !== "/chat") {
    return send(res, 404, { error: "Not found" });
  }
  if (!allowed(req.socket.remoteAddress || "unknown")) {
    return send(res, 429, { error: "Too many requests. Try again shortly." });
  }
  if (!AI_API_KEY || !AI_BASE_URL || !AI_MODEL) {
    return send(res, 503, { error: "AI provider is not configured on the server yet." });
  }

  try {
    let raw = "";
    for await (const chunk of req) {
      raw += chunk;
      if (raw.length > 20_000) {
        return send(res, 413, { error: "Request too large." });
      }
    }

    const body = JSON.parse(raw || "{}");
    const message = typeof body.message === "string" ? body.message.trim() : "";
    if (!message || message.length > 4_000) {
      return send(res, 400, { error: "Message must contain 1–4000 characters." });
    }

    const history = Array.isArray(body.history)
      ? body.history.slice(-8).filter(item =>
          item &&
          ["user", "assistant"].includes(item.role) &&
          typeof item.content === "string"
        ).map(item => ({ role: item.role, content: item.content.slice(0, 2_000) }))
      : [];

    const endpoint = AI_BASE_URL.replace(/\/$/, "");
    const upstream = await fetch(`${endpoint}/chat/completions`, {
      method: "POST",
      headers: {
        "Authorization": `Bearer ${AI_API_KEY}`,
        "Content-Type": "application/json"
      },
      body: JSON.stringify({
        model: AI_MODEL,
        messages: [
          {
            role: "system",
            content: "You are JARVIS, a helpful, respectful personal assistant. Reply naturally in the language used by the user. Do not claim to control the phone unless the app explicitly performs that action."
          },
          ...history,
          { role: "user", content: message }
        ],
        temperature: 0.7
      }),
      signal: AbortSignal.timeout(30_000)
    });

    if (!upstream.ok) {
      return send(res, 502, { error: "The AI provider returned an error." });
    }
    const result = await upstream.json();
    const answer = result?.choices?.[0]?.message?.content;
    if (typeof answer !== "string" || !answer.trim()) {
      return send(res, 502, { error: "The AI provider returned an empty response." });
    }
    return send(res, 200, { reply: answer.trim() });
  } catch {
    return send(res, 500, { error: "Unable to process this request." });
  }
});

server.listen(PORT, "0.0.0.0", () => {
  console.log(`JARVIS gateway listening on port ${PORT}`);
});
