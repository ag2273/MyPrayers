// The Quran Foundation token proxy behind https://mawaqeet.nileorbit.com/api/quran-token.
//
// Quran Foundation's Content APIs (and Content Sync) need an OAuth2 client-credentials token, and their rules say the
// client secret must never ship inside a mobile app. So the app asks this function for a short-lived access token;
// the function asks Quran Foundation with the id and secret it reads from Cloudflare's secret store
// (QF_CLIENT_ID, QF_CLIENT_SECRET), and hands back the token and the client id only. The secret never leaves here.

export const DEFAULT_AUTH_BASE = "https://oauth2.quran.foundation";
export const DEFAULT_API_BASE = "https://apis.quran.foundation/content/api/v4";
export const DEFAULT_SCOPE =
  "content.quran.read content.sync.read content.tafsirs.read content.translations.read content.audio.read";

// Renew this long before Quran Foundation's own expiry, so a token handed out is never about to die.
const EARLY_SECONDS = 120;

let cached = null; // { token, expiresAt, clientId } for this isolate

export function resetCacheForTests() {
  cached = null;
}

function json(status, body) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });
}

/**
 * Answers one request. [fetchFn] reaches Quran Foundation (the platform fetch in production, a fake in tests) and
 * [now] gives the time in milliseconds.
 */
export async function handleTokenRequest(request, env, fetchFn = fetch, now = Date.now) {
  if (request.method !== "GET") return json(405, { error: "method_not_allowed" });
  const id = env.QF_CLIENT_ID;
  const secret = env.QF_CLIENT_SECRET;
  if (!id || !secret) return json(503, { error: "not_configured" });
  const apiBase = env.QF_API_BASE || DEFAULT_API_BASE;

  const t = now();
  if (!cached || cached.clientId !== id || cached.expiresAt - EARLY_SECONDS * 1000 <= t) {
    let response;
    try {
      response = await fetchFn((env.QF_AUTH_BASE || DEFAULT_AUTH_BASE) + "/oauth2/token", {
        method: "POST",
        headers: {
          authorization: "Basic " + btoa(id + ":" + secret),
          "content-type": "application/x-www-form-urlencoded",
          "user-agent": "Mawaqeet/1.0",
        },
        body: new URLSearchParams({ grant_type: "client_credentials", scope: env.QF_SCOPE || DEFAULT_SCOPE }).toString(),
      });
    } catch (e) {
      return json(502, { error: "upstream_unreachable" });
    }
    // Never pass Quran Foundation's answer through: only the two fields the app needs leave this function.
    if (!response.ok) return json(502, { error: "upstream_refused", status: response.status });
    let body;
    try {
      body = await response.json();
    } catch (e) {
      return json(502, { error: "upstream_bad_answer" });
    }
    const expiresIn = Number(body.expires_in);
    if (typeof body.access_token !== "string" || !(expiresIn > 0)) return json(502, { error: "upstream_bad_answer" });
    cached = { token: body.access_token, expiresAt: t + expiresIn * 1000, clientId: id };
  }
  return json(200, {
    access_token: cached.token,
    expires_in: Math.floor((cached.expiresAt - t) / 1000) - EARLY_SECONDS,
    client_id: id,
    api_base: apiBase,
  });
}
