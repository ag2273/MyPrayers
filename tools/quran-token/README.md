# Quran token proxy

The Quran tab reads the Madinah Mushaf from [Quran Foundation](https://api-docs.quran.foundation). Its Content APIs
use OAuth2 client credentials, and the client secret must never ship inside the app. So the site serves
`GET /api/quran-token` (a Cloudflare Pages Function in `functions/api/quran-token.js`, logic in `token.js` here): it
trades the secret for a short-lived access token and hands the app only that token, the client id and the API base.

## Setup (once, by the owner)

In the Cloudflare dashboard: **Workers & Pages → the site's Pages project → Settings → Variables and Secrets**, add
for **Production** (and Preview, if wanted), each as type **Secret** (encrypted):

| Name | Value |
| --- | --- |
| `QF_CLIENT_ID` | the client id of the Quran Foundation app (Dev Console) |
| `QF_CLIENT_SECRET` | its client secret |

Optional plain variables: `QF_AUTH_BASE` (default `https://oauth2.quran.foundation`), `QF_API_BASE` (default
`https://apis.quran.foundation/content/api/v4`), `QF_SCOPE`. Then redeploy. Until the secrets are there the endpoint
answers `503 not_configured`, and the app shows each page as not downloaded yet.

Never put the secret in this repository, an issue or a chat.

## Tests

```sh
node --test tools/quran-token/token.test.mjs
```
