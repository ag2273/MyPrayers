// Cloudflare Pages Function: GET /api/quran-token. The logic and its tests live in tools/quran-token/.
import { handleTokenRequest } from "../../tools/quran-token/token.js";

export const onRequest = (context) => handleTokenRequest(context.request, context.env);
