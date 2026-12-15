// Run with: node --test tools/quran-token/
import { test, beforeEach } from "node:test";
import assert from "node:assert/strict";
import { handleTokenRequest, resetCacheForTests } from "./token.js";

const env = { QF_CLIENT_ID: "client-123", QF_CLIENT_SECRET: "very-secret-value" };
const get = () => new Request("https://mawaqeet.nileorbit.com/api/quran-token");

function fakeQf({ status = 200, body = { access_token: "tok-1", expires_in: 3600, token_type: "bearer", scope: "content.sync.read" } } = {}) {
  const calls = [];
  const fn = async (url, init) => {
    calls.push({ url, init });
    return new Response(JSON.stringify(body), { status, headers: { "content-type": "application/json" } });
  };
  fn.calls = calls;
  return fn;
}

beforeEach(() => resetCacheForTests());

test("returns a token and the client id, never the secret", async () => {
  const qf = fakeQf();
  const res = await handleTokenRequest(get(), env, qf, () => 0);
  assert.equal(res.status, 200);
  const text = await res.text();
  assert.ok(!text.includes(env.QF_CLIENT_SECRET));
  const body = JSON.parse(text);
  assert.equal(body.access_token, "tok-1");
  assert.equal(body.client_id, "client-123");
  assert.ok(body.expires_in > 0 && body.expires_in < 3600);
  assert.equal(res.headers.get("cache-control"), "no-store");
});

test("asks Quran Foundation with client credentials over basic auth", async () => {
  const qf = fakeQf();
  await handleTokenRequest(get(), env, qf, () => 0);
  assert.equal(qf.calls.length, 1);
  assert.equal(qf.calls[0].url, "https://oauth2.quran.foundation/oauth2/token");
  assert.equal(qf.calls[0].init.headers.authorization, "Basic " + btoa("client-123:very-secret-value"));
  assert.match(qf.calls[0].init.body, /grant_type=client_credentials/);
  assert.match(qf.calls[0].init.body, /content.sync.read/);
});

test("reuses the token until shortly before it expires", async () => {
  const qf = fakeQf();
  await handleTokenRequest(get(), env, qf, () => 0);
  await handleTokenRequest(get(), env, qf, () => 1000 * 1000);
  assert.equal(qf.calls.length, 1);
  await handleTokenRequest(get(), env, qf, () => 3500 * 1000);
  assert.equal(qf.calls.length, 2);
});

test("rejects other methods", async () => {
  const res = await handleTokenRequest(new Request("https://x/api/quran-token", { method: "POST" }), env, fakeQf());
  assert.equal(res.status, 405);
});

test("says when the secrets are not set", async () => {
  const res = await handleTokenRequest(get(), {}, fakeQf());
  assert.equal(res.status, 503);
});

test("does not pass Quran Foundation's refusal through", async () => {
  const qf = fakeQf({ status: 401, body: { error: "invalid_client", detail: "client very-secret-value unknown" } });
  const res = await handleTokenRequest(get(), env, qf, () => 0);
  assert.equal(res.status, 502);
  const text = await res.text();
  assert.ok(!text.includes("very-secret-value"));
  assert.ok(!text.includes("invalid_client"));
});

test("a broken answer is an error, not a token", async () => {
  const res = await handleTokenRequest(get(), env, fakeQf({ body: { nope: 1 } }), () => 0);
  assert.equal(res.status, 502);
});
