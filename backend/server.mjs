// ElderEase backend: POST /chat -> Claude -> { reply }.
// Keeps the Anthropic API key on the server; the app only knows this URL and APP_TOKEN.

import http from "node:http";
import crypto from "node:crypto";
import Anthropic from "@anthropic-ai/sdk";
import { MODEL, systemPrompt, validateRequest } from "./prompt.mjs";

const PORT = Number(process.env.PORT || 8787);
const APP_TOKEN = process.env.APP_TOKEN || "";
const MAX_BODY_BYTES = 64 * 1024;
const RATE_LIMIT_PER_MINUTE = 20;

if (!APP_TOKEN) {
  console.warn("WARNING: APP_TOKEN is not set - anyone who finds this server can use your API key.");
}

// Credentials come from ANTHROPIC_API_KEY (or an `ant auth login` profile when run locally).
const client = new Anthropic();

const recentRequests = new Map(); // ip -> timestamps in the last minute

function rateLimited(ip) {
  const now = Date.now();
  const list = (recentRequests.get(ip) || []).filter((t) => now - t < 60_000);
  list.push(now);
  recentRequests.set(ip, list);
  return list.length > RATE_LIMIT_PER_MINUTE;
}

function tokenMatches(given) {
  if (!APP_TOKEN) return true;
  const a = Buffer.from(String(given || ""));
  const b = Buffer.from(APP_TOKEN);
  return a.length === b.length && crypto.timingSafeEqual(a, b);
}

function send(res, status, body) {
  res.writeHead(status, { "Content-Type": "application/json; charset=utf-8" });
  res.end(JSON.stringify(body));
}

async function readJson(req) {
  let size = 0;
  const chunks = [];
  for await (const chunk of req) {
    size += chunk.length;
    if (size > MAX_BODY_BYTES) throw Object.assign(new Error("Body too large"), { status: 413 });
    chunks.push(chunk);
  }
  try {
    return JSON.parse(Buffer.concat(chunks).toString("utf8"));
  } catch {
    throw Object.assign(new Error("Invalid JSON"), { status: 400 });
  }
}

const FALLBACK_REPLY = {
  en: "Sorry, I can't answer that right now. If you need help, press the red SOS button.",
  fil: "Pasensya na po, hindi ko masagot iyan ngayon. Kung kailangan ninyo ng tulong, pindutin ang pulang SOS button.",
};

export async function askClaude({ messages, language, alias }) {
  const response = await client.beta.messages.create({
    model: MODEL,
    max_tokens: 4096, // replies are a few spoken sentences
    output_config: { effort: "low" }, // short conversational replies; low effort keeps them fast
    betas: ["server-side-fallback-2026-07-01"],
    fallbacks: "default", // if the model declines, the API retries on a fallback model in the same call
    system: systemPrompt({ language, alias }),
    messages,
  });

  if (response.stop_reason === "refusal") {
    return FALLBACK_REPLY[language === "fil" ? "fil" : "en"];
  }
  const text = response.content
    .filter((block) => block.type === "text")
    .map((block) => block.text)
    .join("")
    .trim();
  return text || FALLBACK_REPLY[language === "fil" ? "fil" : "en"];
}

const server = http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/health") return send(res, 200, { ok: true });
  if (req.method !== "POST" || req.url !== "/chat") return send(res, 404, { error: "Not found" });

  if (!tokenMatches(req.headers["x-app-token"])) return send(res, 401, { error: "Unauthorized" });
  if (rateLimited(req.socket.remoteAddress || "unknown")) return send(res, 429, { error: "Too many requests" });

  let body;
  try {
    body = await readJson(req);
  } catch (err) {
    return send(res, err.status || 400, { error: err.message });
  }

  const { messages, error } = validateRequest(body);
  if (error) return send(res, 400, { error });

  try {
    const reply = await askClaude({ messages, language: body.language, alias: body.alias });
    return send(res, 200, { reply });
  } catch (err) {
    if (err instanceof Anthropic.AuthenticationError) {
      console.error("Anthropic API key is missing or invalid.");
      return send(res, 502, { error: "AI service is not configured." });
    } else if (err instanceof Anthropic.RateLimitError) {
      return send(res, 503, { error: "AI service is busy, try again shortly." });
    } else if (err instanceof Anthropic.APIError) {
      console.error(`Anthropic API error ${err.status}: ${err.message}`);
      return send(res, 502, { error: "AI service error." });
    }
    console.error("Unexpected error", err);
    return send(res, 500, { error: "Internal error" });
  }
});

server.listen(PORT, () => console.log(`ElderEase backend listening on http://localhost:${PORT}`));
