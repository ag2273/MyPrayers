# Quran reader and recitation: sources, licences and options

Research for a possible Quran reader + recitation feature in «مواقيت» Mawaqeet. Researched 2026-12-14. Every URL below was accessed on 2026-12-14 unless it says otherwise.

Out of scope, by the owner's decision: khatma plans and daily wird features.

## Update: verified on the sites themselves (2026-12-14, second pass)

After the first pass the owner allowed the blocked hosts. This section was checked directly on each site and **overrides anything below that disagrees with it**. One host is still unreachable: `www.mp3quran.net` (mp3quran.net redirects there and it was not on the allowed list).

### Corrections to the first pass

1. **Quran Foundation (quran.com) is now a usable offline source, not a dead end.** The FAQ (https://api-docs.quran.foundation/docs/tutorials/faq/) and Developer Terms (https://api-docs.quran.foundation/legal/developer-terms/) say:
   - The APIs are free: "We do not charge per-request, subscription, or usage fees."
   - A mobile app uses OAuth2 **PKCE without a client secret** (only backend apps get a secret). It needs a free app in the Developer Console.
   - **Correction (checked https://api-docs.quran.foundation/docs/quickstart/ and the Content Sync getting-started page):** PKCE is for Quran ID / user APIs only. Content APIs and Content Sync use **client credentials**, and "a browser or mobile app must not embed a Content API client_secret": the app must call our own small backend, which holds the secret. For Mawaqeet that means a tiny token proxy (e.g. a Cloudflare Worker next to the existing mawaqeet.nileorbit.com site). Production Content permissions, including `content.sync.read`, are granted immediately in the Developer Console.
   - **Content Sync** is the permitted way to keep an offline copy of Quran text (`quran_core`), mushaf layouts (`mushafs`), tafsirs, translations and recitation rows. Sync at least every 7 days *when connectivity permits*; "previously synced content may remain available while connectivity … is unavailable, even beyond seven days". Building an offline copy from regular API responses is not allowed, and the 1-week cache limit applies to anything not synced.
   - **Font files and Mushaf images** obtained through QF may be **cached or bundled in the app**, if we keep an active Developer Console account and credit Quran Foundation; they may be distributed only inside the app.
   - **Recitations may be downloaded for offline listening with no 1-week limit** when the user asks for it (or turns on offline downloads), files stay in app-private storage, and the app does not let users export them. Credit QF and the reciter; do not rehost.
   - Credit line required: "Quran data provided by Quran Foundation." in Settings/About/Credits. Ads, donations and paid apps are allowed; reselling the data is not.
   - Their content cannot be pre-packaged into the APK or published in a public repo (except fonts/mushaf images as above).
   - Arabic tafsirs available (checked `api.quran.com/api/v4/resources/tafsirs`): Muyassar, Wasit (Tantawi), Ibn Kathir, Tabari, Qurtubi, Sa'di, Baghawi. Verse-by-verse recitations: 12; full-surah reciters: 14. One full-surah reciter (Alafasy, `chapter_recitations/7`) totals **1.72 GB** for 114 files.

2. **Asbab al-nuzul and ahkam now have a clean, verse-linked, free source: Quranpedia («الموسوعة القرآنية», run by مركز أصول).** Checked https://api.quranpedia.net/ (usage policy), https://api.quranpedia.net/dumps?lang=en and https://api.quranpedia.net/dumps/LICENSE.md (version 2026-12-12):
   - Licence: "Free to use inside apps … no attribution required". Republishing the data as a downloadable dataset needs credit + version. Classical works are stated to be shared heritage; contemporary works and translations stay with their owners. Content is corrected continuously; stay current via `/v1/changes?since=<version>`.
   - API needs no authentication (limits 120 req/min, 10,000/day per IP). Official versioned **dumps** (gzipped JSON + SHA-256) are offered as the alternative to scraping.
   - Per-ayah services: tafsir, i'rab, **asbab**, **nasikh/mansukh**, meanings (gharib), topics, fatwas, qira'at, similar ayat, notes, translations. Example: 2:144 options include `asbab`, `nasekh`, `qiraat`, `fatwa`.
   - Verse-linked dumps with measured gz sizes: **asbab** — al-Wahidi *Asbab al-Nuzul* (book 2919, 248 KB, 564 ayat; sample checked: 1:1 has Wahidi's narration with isnad), al-Muzaini *al-Muharrar fi Asbab al-Nuzul* (book 460, 444 KB, contemporary); **ahkam** — al-Qurtubi *al-Jami' li-Ahkam al-Qur'an* (366, 12.9 MB), al-Jassas *Ahkam al-Qur'an* (314, 2.5 MB), al-Kiya al-Harrasi (315, 0.5 MB), al-Bayhaqi (78, 0.4 MB), al-Sayis *Tafsir Ayat al-Ahkam* (328), al-Sabuni *Rawa'i' al-Bayan* (900, 0.7 MB, contemporary), *Nayl al-Maram* (183, 1.4 MB); **tafsir** — al-Muyassar (KFGQPC edition, 2012, 0.6 MB), al-Sa'di (3, 4.1 MB), Ibn Kathir (136, 8.3 MB), al-Tabari (4, 10 MB), al-Baghawi (2, 4.6 MB), al-Jalalayn (272, 0.9 MB), al-Wasit Tantawi (321, 13.6 MB), al-Wasit al-Zuhaili (70, 2.5 MB). Ibn al-'Arabi's *Ahkam* and al-Suyuti's *Lubab al-Nuqul* are in the catalogue but have no verse-linked dump.
   - **13 riwayat** as text (each ~0.4 MB gz): Hafs, Hafs text-only, Hafs Nasta'liq, colour tajweed, Warsh, Qalun (two editions incl. Libyan Awqaf), al-Bazzi, Qunbul, al-Duri, al-Susi, Shu'bah. Core bundle (all text + per-ayah services) 52.5 MB.
   - Caution: on 2026-11-30 Quranpedia **removed 34 books for copyright reasons** and requires anyone holding them to delete them. An app using dumps must follow removals (via the changes feed), and contemporary works (Muyassar, Wasit, Muharrar, Sabuni) remain the authors' property.

3. **KFGQPC (qurancomplex.gov.sa) — new site in beta.** fonts.qurancomplex.gov.sa now redirects to https://qurancomplex.gov.sa/fonts. It lists Quran fonts for Hafs (v3.0, v2.2, v0.13, Nasta'liq), Warsh, Qalun, Shu'bah, al-Duri, al-Susi, al-Bazzi. Downloaded `hafs-3.0.zip` (0.85 MB): it holds **KFGQPC Hafs V3.0 TTF (301 KB)** and a DOCX of the full Quran text. The font's embedded EULA: "Permission is hereby granted, Free of Cost … to Use, Copy, Distribute", but it "cannot be Sold, Modified …". The same metadata also says "may not be reproduced, modified without the express written approval" — the same mixed wording as before, so a short permission email is still wise. The homepage lists a **"منصة مطوري برمجيات القرآن الكريم" (Quran developer platform) — "قريباً" (coming soon)**: a digital Madinah mushaf as a Unicode font for several riwayat, with Excel/CSV/SQL/JSON exports. No 604-page QCF fonts are offered on the new site; those come via QF (point 1) or QUL.

4. **Tanzil**: licence text confirmed verbatim at https://tanzil.net/docs/text_license (CC BY 3.0; verbatim copies only; credit "Tanzil Project" and link tanzil.net; include the notice).

5. **QUL (qul.tarteel.ai)**: every resource checked (mushaf layouts incl. KFGQPC V1/V2/V4 and "Mushaf Qatar", all major Arabic tafsirs, recitation timing files) shows **"Licence: Not yet confirmed"**, and downloads need a (free) sign-in. Useful as a reference, not as a cleared source. QUL lists a *Mushaf Qatar* 604-page / 15-line Madani layout rendered with the **QPC Hafs font** (the one font with a free-distribution EULA).

6. **EveryAyah**: the site publishes no licence or terms; its "Contact Us" points to quran.com's help desk. Files are identical to `cdn.islamic.network` (same byte size for Alafasy 1:1). Treat as "no stated licence". **Islamic Network CDN**: no terms at the root (403). **mp3quran**: not checked (host still blocked).

### Revised options

- **Option A+ (recommended now): Madinah pages via Quran Foundation + Quranpedia for scholarship.**
  - Mushaf pages: QF Content Sync `mushafs` layout + QF-served QCF page fonts (allowed to bundle/cache with credit). Text from QF `quran_core`. Synced once on first use, then works offline.
  - Tafsir, asbab al-nuzul, ahkam, nasikh/mansukh, i'rab, other riwayat: Quranpedia dumps, downloaded as optional packs (each 0.25–13 MB), kept current via the changes feed.
  - Audio: QF recitations (verse-by-verse with timings for highlight-while-reciting, or full surah), stream or download on user request, in app-private storage.
  - Needs: one free QF Developer Console app (client id only, PKCE), credit lines in About, a periodic background sync when online.
- **Option C (fallback / first step)**: Tanzil or KFGQPC Hafs text + KFGQPC Hafs V3 font, reflowed (not page-faithful), ~2 MB, no third-party account at all; Quranpedia packs and QF audio can still be added.
- **Option B (page images)**: still not advised.

### Questions this changes
- Do we accept a free Quran Foundation developer account and its terms (credit line, weekly sync when online)? If yes, page-faithful Madinah pages and offline audio are cleared without writing to KFGQPC.
- Which tafsir / ahkam / asbab packs to offer at launch?

## How the sources were checked

- **GitHub repositories**: shallow-cloned or read through `raw.githubusercontent.com`. The commits read are listed under [Sources](#sources). Font licences were read from the font files' own `name` tables with `fontTools`. Tafsir sizes were measured on the cloned data.
- **Search snippets**: used where the official site was blocked. These are marked **[snippet]**. A snippet is the search engine's excerpt of the page. The page itself was not opened, so the wording needs a check before anyone relies on it.
- **Blocked from this environment**: the session's network proxy refused every non-GitHub host. That covers tanzil.net, fonts.qurancomplex.gov.sa, qurancomplex.gov.sa, qul.tarteel.ai, api.quran.com, api-docs.quran.com, alquran.cloud, cdn.islamic.network, everyayah.com, mp3quran.net, quranenc.com, files.quran.app, download.quranicaudio.com, cdn.jsdelivr.net, api.quranpedia.net and zenodo.org. The `gh api` endpoint was refused for these repos too, but `git clone` and `raw.githubusercontent.com` worked. As a result:
  - no audio or page-image file could be downloaded or measured
  - QUL's per-resource licence labels could not be read
  - the Tanzil and KFGQPC terms come from verbatim copies kept in GitHub repositories, plus snippets.

Treat everything marked **unverified** as an open item.

---

## 1. Quran text and Mushaf sources

### 1.1 Tanzil.net (Uthmani and Simple text, Hafs)

- **What**: verified Unicode Quran text in several variants: `uthmani`, `uthmani-min`, `simple`, `simple-min`, `simple-plain` and `simple-clean`. Snapshot sizes as JSON: `uthmani` is 1.76 MB and `simple-clean` is 1.17 MB ([risan/quran-json `data/tanzil/`](https://github.com/risan/quran-json/tree/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/tanzil)).
- **Licence**: the notice recorded verbatim in risan/quran-json's source register reads: *"Tanzil Quran Text / Copyright (C) 2007-2021 Tanzil Project / Creative Commons Attribution 3.0. Permission is granted to copy and distribute verbatim copies of this text, but CHANGING IT IS NOT ALLOWED."* ([`data/meta/sources.json`](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/meta/sources.json); canonical page https://tanzil.net/docs/text_license, blocked).
- **Further conditions**, from copies of the full notice **[snippet]**:
  - The text "can be used in any website or application, provided that its source (Tanzil Project) is clearly indicated, and a link is made to tanzil.net to enable users to keep track of changes."
  - "This copyright notice shall be included in all verbatim copies of the text, and shall be reproduced appropriately in all files derived from or containing substantial portion of this text."

  Sources: [unpkg quran-json README](https://unpkg.com/quran-json@1.0.1/README.md), [npm tanzil-downloader](https://npmjs.com/package/tanzil-downloader).
- **Translations on Tanzil are not covered.** They are "for non-commercial purposes only" **[snippet]** ([OPUS Tanzil](https://opus.nlpl.eu/Tanzil/corpus/version/Tanzil)).
- **Verification**: Tanzil describes three stages **[snippet]**:
  1. a candidate text built by comparing earlier digital copies
  2. rule-based automatic checks
  3. manual verification against the Madinah Mushaf, with per-verse checksums.

  Tanzil claims the Uthmani text "completely match[es] the Medina Mushaf". No independent audit was found ([tanzil.net/docs/tanzil_project](https://tanzil.net/docs/tanzil_project) [snippet]; [MASAQ dataset description](https://data.mendeley.com/datasets/9yvrzxktmr/3) [snippet]).
- **For Mawaqeet**: free, may be bundled, works offline. Conditions:
  - Credit "Tanzil Project" and link to tanzil.net in the About screen.
  - Ship the notice with the data file.
  - Never edit the text. Normalising it for search should be kept as a separate, derived index.

  Tanzil's Uthmani text is not encoded for the KFGQPC fonts, so it does not render 1:1 with them. Use the KFGQPC/QPC-encoded text with the KFGQPC fonts.

### 1.2 KFGQPC (King Fahd Glorious Quran Printing Complex) fonts and text

**Uthmanic Hafs font (`KFGQPC HAFS Uthmanic Script`, v0.18).** This is one Unicode font for the whole Quran. The copy in quran.com's repo is 242 KB as TTF and 88 KB as WOFF2 ([`public/fonts/quran/hafs/uthmanic_hafs/`](https://github.com/quran/quran.com-frontend-next/tree/4e2473e7fc659554f493234833f2466146a0c5b4/public/fonts/quran/hafs/uthmanic_hafs)). Its embedded `name` table, read with fontTools, carries two texts that conflict:

- ID 0 (copyright): *"All rights reserved. This Font is the property of King Fahd Glorious Quran Printing Complex, and may not be reproduced, modified without the express written approval of King Fahd Glorious Quran Printing Complex."*
- ID 13 (licence, an EULA): *"Permission is hereby granted, Free of Cost, to any person obtaining a copy of this Font accompanying this license, the rights to Use, Copy, Distribute, subject to the following conditions: 1. The Font Software cannot be Sold, Modified, Altered, Translated, Reverse Engineered, Decompiled, Disassembled, Reproduced or Attempted to discover the Source Code of this Font in no means. 2. The Font Software is provided "AS IS" …"*

ScanCode classifies this licence as **"Proprietary Free"** ([scancode-toolkit licence record](https://github.com/aboutcode-org/scancode-toolkit/blob/develop/src/licensedcode/data/licenses/kfgqpc-uthmanic-script-hafs.LICENSE)). A Wikimedia ticket quotes the Complex's English font page: the font is "available for copying, distribution and usage free of charge in the personal, commercial and all individual fields…" **[snippet]** ([phabricator T301871](https://phabricator.wikimedia.org/T301871)).

Reading: bundling the unmodified font in a free app fits the EULA. Subsetting, converting to WOFF2 or any other modification is not allowed.

**Per-page QCF fonts (Madinah 1405/1421 layout).** These are 604 fonts, one per page, each holding that page's glyphs. With them a page renders identically to print and every word can be highlighted.

| Set | Files | TTF | WOFF2 | TTF set, gzipped |
|---|---|---|---|---|
| QCF V1 (old Madinah 1405 print) | 604 | 94.9 MB | 48.0 MB | 54.4 MB |
| QCF V2 (1421 print) | 604 | 208.1 MB | 97.7 MB | 136.0 MB |
| QCF V4 tajweed, COLRv1 | 604 | 167.0 MB | 50.9 MB | 68.8 MB |
| QCF V4 tajweed, OT-SVG (3 themes) | — | 2.02 GB in total | — | — |

These sizes were measured in [quran.com-frontend-next `public/fonts/quran/hafs/`](https://github.com/quran/quran.com-frontend-next/tree/4e2473e7fc659554f493234833f2466146a0c5b4/public/fonts/quran/hafs).

What the fonts' own metadata says:

- **V1** (`p1.ttf`): "King Fahad Complex, All rights reserved."; made by "Harf Information Technology". There is no licence grant.
- **V2** (`p1.ttf`): "Test Font, KFGQPC". There is no licence grant.
- **V4 tajweed**: "NOT FOR SALE, ONLY CHARITIABLE (SADAQA) PURPOSE ONLY. PRINTING AND PUBLISHING NOT PERMITTED WITHOUT PRIOR PERMISSION FROM KING FAHAD GLORIOUS QURAN PRINTING COMPLEX AND DAR ALMARIFA EASY QURAN."

**Unverified**: the licence terms the Complex states on fonts.qurancomplex.gov.sa for the QCF page fonts and for its Warsh, Qalun, Shu'bah, Duri and Susi fonts. The site was blocked. quran.com ships V1, V2 and V4 publicly, and QUL distributes them, but the files themselves grant no licence. Before shipping them, get written confirmation from the Complex, or find the licence QUL shows on its font resource pages.

**KFGQPC riwayat text (Hafs, Warsh, Qalun, Duri, Shu'bah, Susi, Nastaleeq/IndoPak).** Qur'anpedia publishes per-mushaf dumps of the KFGQPC electronic mushaf texts. Its licence, as quoted in risan/quran-json's source register ([`sources.json`](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/meta/sources.json); canonical https://api.quranpedia.net/dumps/LICENSE.md, blocked):

- *"Free to use inside apps, websites, bots, and research tools -- no attribution required … Republishing this data -- in full or in part -- as a downloadable database or dataset requires: (1) crediting Qur'anpedia.net as the source with a link, and (2) stating this dump's version."*
- It also "requires keeping a copy current via /api/v1/changes and holds the distributor responsible for outdated text".

risan/quran-json re-publishes these as `qpc-hafs`, `warsh`, `qalun`, `duri`, `shubah`, `susi` and `hafs-nastaliq`, at about 2.0–2.1 MB of JSON each ([`data/quranpedia/`](https://github.com/risan/quran-json/tree/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/quranpedia)). Its README warns:

- Warsh, Qalun, Duri and Susi number their verses differently from Hafs. Each verse carries `number_in_hafs`.
- Per-ayah audio, translations and tafsir all use Hafs numbering.

Source: [README](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/README.md).

### 1.3 DigitalKhatt: an openly licensed Madinah-style mushaf

- **What**: a typesetting engine with its own Quran fonts, "New Madina", "Old Madina" and "IndoPak". It reflows a justified mushaf page.
- **Licences**: the code is MIT. The fonts are **SIL Open Font License 1.1** ([digitalkhatt-js README and font LICENSE files](https://github.com/DigitalKhatt/digitalkhatt-js/tree/94b9f97d16fb23a25aa26b4c6395f0494f79f3c8)).
- **Android**: there is a demo, [DigitalKhatt/mushaf-android](https://github.com/DigitalKhatt/mushaf-android) (MIT). Tarteel sponsors the project.
- **Size**: the WebAssembly engine plus the Madina font assets are about 5 MB (`digitalkhattwasm.wasm` 4.6 MB, `libmadina.wasm` 0.39 MB).
- **Caveats**:
  - It is a third-party re-typesetting, not KFGQPC's own artwork or text, so it would not count as "the Complex's mushaf" for trust purposes.
  - It runs through a WASM/native engine, which is much harder to integrate than a font.

### 1.4 quran.com / Quran Foundation (QF)

- **API access needs OAuth2 client credentials.** Content API tokens come from `POST /oauth2/token` with `grant_type=client_credentials`. The docs say: *"Do not expose client_secret to browser or mobile code"*. The token and client ID go in the `x-auth-token` and `x-client-id` headers **[snippet]** ([QF OAuth2 quickstart](https://api-docs.quran.com/docs/quickstart/), [manual authentication](https://api-docs.quran.com/docs/quickstart/manual-authentication/)).
  - A Play app calling QF directly would therefore need a backend proxy. That conflicts with the owner's "100% free, no server" posture, and the secret could not live in this public repo.
- **The developer terms restrict offline use.** Version updated 2026-11-20 **[snippet]**:
  - The grant is "non-exclusive, revocable, non-transferable, non-sublicensable".
  - Caching or storing QF Content is barred for longer than 1 week, unless it comes through their Content Sync APIs.
  - "Derived Materials" that "permit reconstruction" of QF Content stay under those restrictions.

  Source: [developer terms](https://api-docs.quran.com/legal/developer-terms/). **Conclusion: QF's API does not suit an offline-first app.** Use the underlying open datasets (QUL, Tanzil, KFGQPC) instead.
- **Verse and word timings**: QF's chapter-audio endpoint returns `timestamps` per verse with word `segments` when called with `segments=true` **[snippet]** ([chapter audio docs](https://api-docs.quran.com/docs/content_apis_versioned/chapter-reciter-audio-file/)). The same timing data is exported through QUL (§1.5).
- **quran.com-frontend-next**: the README carries an MIT badge pointing to `LICENSE.txt`. That file does **not** exist at HEAD 4e2473e (raw URL returns 404), so the code licence is unverified. Either way, the fonts in `public/` are KFGQPC's (§1.2) and are not covered by any code licence.

### 1.5 QUL: Quranic Universal Library (Tarteel)

- **What**: a CMS plus download portal for:
  - Quran scripts, word by word and ayah by ayah
  - **mushaf layouts**: a `pages` table with `page_number`, `line_number`, `line_type`, `is_centered`, `first_word_id` and `last_word_id`, offered as SQLite or images
  - fonts
  - tafsirs and translations
  - recitations, with **segment timings** for word and ayah highlighting
  - metadata such as juz, hizb and rub.

  Sources: [datasets](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/datasets.md), [mushaf layout tutorial](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/tutorial-mushaf-layout-end-to-end.md), [recitation tutorial](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/tutorial-recitation-end-to-end.md).
- **No public API**: "QUL primarily provides downloadable datasets", in JSON or SQLite ([FAQ](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/faq.md)).
- **Licence**: the QUL **code** is MIT ([LICENSE](https://github.com/TarteelAI/quranic-universal-library/blob/main/LICENSE)). The **data** is licensed per resource. The FAQ says: *"Each resource has its own licence, shown on its page. Check it before production use. Many resources still show "Licence not yet confirmed": treat those as not cleared until the licence is added."* ([FAQ](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/faq.md)). The resource pages on qul.tarteel.ai were blocked, so **the licence of each specific layout, font, tafsir or segment file is unverified**.
- **Audio**: recitation exports point at `audio-cdn.tarteel.ai`. QUL says: *"Download the files and self-host them … do not hotlink `audio-cdn.tarteel.ai` at runtime."* ([recitation tutorial](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/tutorial-recitation-end-to-end.md)). So QUL is not a free streaming source.

### 1.6 quran/quran_android (Quran for Android)

- **Code licence**: GPL-3.0 ([LICENSE](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/LICENSE)).
- **The README asks for more than the GPL does**:
  - *"Please keep use of this code for non-profit purposes only."*
  - *"the data is licensed under the various licenses of the data's authors (typically, this is CC BY-NC-ND …)"*
  - Madani page images come from [quran.com-images](https://github.com/quran/quran.com-images). Qaloon and Naskh images are used "with permission" of their publishers.

  Source: [README](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/README.md).
- **quran.com-images**: its scripts are GPL, but "the actual fonts and pages … belong to the King Fahd Quran Complex" ([README](https://github.com/quran/quran.com-images/blob/dbda5689691defc7e3b28314cc2d035ff027795c/README.md)).
- **How the app ships its data**:
  - **Pages**: PNG page images in width buckets (1024, 1260, 1920) are downloaded as zips from `https://files.quran.app/hafs`. Ayah-info databases (glyph bounds for highlighting) come from `…/databases/ayahinfo/` ([`MadaniPageProvider.kt`](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/pages/common/madani/src/main/kotlin/com/quran/labs/androidquran/pages/common/madani/MadaniPageProvider.kt), [`DefaultPageSizeCalculator.kt`](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/pages/common/madani/src/main/kotlin/com/quran/labs/androidquran/pages/common/madani/size/DefaultPageSizeCalculator.kt)).
  - **Gapless audio**: per-surah MP3s from `download.quranicaudio.com`, plus a timing database for each reciter ([`GaplessDownloadStrategy.kt`](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/app/src/main/java/com/quran/labs/androidquran/service/download/GaplessDownloadStrategy.kt)).
  - **Per-ayah audio**: from `mirrors.quranicaudio.com/everyayah/…` ([`common/audio/catalogs/hafs.json`](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/common/audio/catalogs/hafs.json)).
  - Flavours exist for madani, naskh, qaloon and warsh ([`app/src/`](https://github.com/quran/quran_android/tree/01c4809af57928bcf050cf42711a4f2518d639a6/app/src)).
- **Size of a full image set**: **unverified**, because files.quran.app was blocked. A rough estimate of 60–150 MB for one 604-page set at 1260 px is an assumption, not a measurement.

### 1.7 Other text and JSON packages

- **fawazahmed0/quran-api**: The Unlicense (public-domain dedication) for the repo ([LICENSE](https://github.com/fawazahmed0/quran-api/blob/1/LICENSE)). It serves 440+ translations through jsDelivr ([README](https://github.com/fawazahmed0/quran-api/blob/1/README.md)). The Unlicense covers only the repo's own work. Each translation and Arabic edition keeps its upstream terms, and the README gives no per-edition licence.
- **risan/quran-json**: CC BY-SA 4.0 for the dataset. Each source keeps its own terms, which are recorded per file with checksums in `meta/sources.json`. It is the best-documented provenance register found ([README](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/README.md)). Content: 15 scripts, 130 translations, and audio links only.
- **alquran.cloud / Islamic Network**: from its terms **[snippet]**:
  - You may "reproduce, embed, store and display the text freely, for any non-commercial purpose". Commercial reproduction "requires no permission from us but a respectful acknowledgement of the source".
  - For audio: "All audio files used on this website and third party libraries own and retain their respective copyrights."

  Source: [terms](https://alquran.cloud/terms-and-conditions).
- **QuranEnc.com** (translations, and an Arabic Mukhtasar): republishing is allowed on 7 conditions: no modification, credit the publisher and QuranEnc, state the version, keep the transcript info, report notes, keep it updated, no inappropriate ads ([quran-json `sources.json`](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/meta/sources.json); [QuranEnc API page](https://quranenc.com/en/home/api), blocked).

---

## 2. Tafsir

### 2.1 Where verse-linked tafsir exists

**spa5k/tafsir_api** is the most practical aggregate ([README](https://github.com/spa5k/tafsir_api/blob/311a038bf532fa84566ca1bb2cdbeb210da3d5ed/README.md)):

- 123 tafsirs as static JSON, at `tafsir/{edition}/{surah}.json` and `/{surah}/{ayah}.json`.
- The repo is MIT ([LICENSE](https://github.com/spa5k/tafsir_api/blob/311a038bf532fa84566ca1bb2cdbeb210da3d5ed/LICENSE)). That covers the code only: the texts come from QUL, quran.com and altafsir.com, each under its own terms.
- The README recommends self-hosting rather than relying on jsDelivr.
- It keeps a public list of known misalignments: [`data/known_source_errors.json`](https://github.com/spa5k/tafsir_api/blob/311a038bf532fa84566ca1bb2cdbeb210da3d5ed/data/known_source_errors.json).

The requested Arabic tafsirs are all present, keyed by ayah. Sizes were measured on the clone:

- "unique" is the de-duplicated text, because ayahs grouped in the source share one text.
- "deflate" is that text compressed with zlib level 6, roughly what a compressed SQLite or zip download would be.

| Tafsir (slug) | Upstream | Unique text | Compressed | Status of the work |
|---|---|---|---|---|
| Muyassar, KFGQPC (`ar-tafsir-muyassar`, QUL 38) | QUL | 2.1 MB | 0.6 MB | Modern (KFGQPC committee). **Copyrighted**; redistribution terms unverified |
| Ibn Kathir, d. 774 AH (`ar-tafsir-ibn-kathir`, QUL 22) | QUL | 24.7 MB | 5.5 MB | Work is public domain. Includes editors' notes `[[في جـ…]]` from a modern critical edition, so the edition's rights are unverified |
| al-Sa'di, d. 1376 AH / 1956 (`ar-tafseer-al-saddi`, QUL 24; also `ar-tafsir-as-saadi`, QUL 308) | QUL | 5.7 MB | 1.6 MB | Author died 1956: public domain under life+50 (e.g. KSA) and from 1 Jan 2027 under life+70 (author's reasoning, not legal advice) |
| al-Tabari, d. 310 AH (`ar-tafsir-al-tabari`, QUL 37) | QUL | 36.7 MB | 8.4 MB | Public-domain work; digitisation source unverified |
| al-Qurtubi, d. 671 AH (`ar-tafseer-al-qurtubi`, QUL 23) | QUL | 32.2 MB | 7.7 MB | Public-domain work. **Its title is *al-Jami' li-Ahkam al-Qur'an***: this is the verse-linked ahkam source |
| al-Baghawi, d. 516 AH (`ar-tafsir-al-baghawi`, QUL 27) | QUL | 14.4 MB | 3.3 MB | Public-domain work |
| Jalalayn (`ar-tafsir-al-jalalayn`, QUL 523) | QUL | 2.7 MB | 0.7 MB | Public-domain work |
| al-Wasit, Tantawi, d. 2010 (`ar-tafsir-al-wasit`, QUL 26) | QUL | 17.4 MB | 4.7 MB | **Copyrighted**: the author died recently |
| al-Mukhtasar, Tafsir Center (`ar-tafsir-al-mukhtasar`, QUL 251) | QUL | 1.9 MB | 0.5 MB | Copyrighted. QuranEnc republication terms may apply (unverified for this key) |
| Asbab al-Nuzul, al-Wahidi, **English** (`en-asbab-al-nuzul-by-al-wahidi`) | altafsir.com | 0.8 MB | 0.2 MB | Modern English translation; copyright of the translator/altafsir. **Not cleared** |

Other Arabic entries also exist, including Adwa' al-Bayan, al-Durr al-Manthur (Suyuti), Ibn Abi Hatim, Fath al-Qadir, al-Alusi, al-Razi and al-Tahrir wa al-Tanwir. See the edition table in the [README](https://github.com/spa5k/tafsir_api/blob/311a038bf532fa84566ca1bb2cdbeb210da3d5ed/README.md).

### 2.2 Data-quality findings (spot checks on the clone)

- **Ibn Kathir 2:1 is misaligned.** Its 63,897 characters start with commentary on 1:7: «أَيْ: غَيْرِ صِرَاطِ الْمَغْضُوبِ عَلَيْهِمْ…». The 1:7 entry itself has only 3,152 characters. This is not in `known_source_errors.json`.
- **The Muyassar edition is not the bare KFGQPC text.** It prepends surah introductions ("تسمية السورة", "من مقاصد السورة") to the first ayah. The ayah text itself (2:2) matches KFGQPC's Muyassar wording.
- **Mukhtasar and Bayan-ul-Quran misalignments are documented** upstream, as QUL issues #968 and #1055.

**Implication**: "trustworthy" needs a review pass. Pin a release, keep an issue channel open, and show "report an error" in the UI.

---

## 3. Asbab al-nuzul and ahkam al-Qur'an

**Honest answer: no clean, verse-linked, clearly licensed Arabic dataset was found for al-Wahidi's *Asbab al-Nuzul*, al-Suyuti's *Lubab al-Nuqul*, al-Jassas's or Ibn al-'Arabi's *Ahkam al-Qur'an*.**

- **OpenITI (KITAB project) has the full Arabic texts** as plain-text mARkdown, derived from Shamela and other libraries:
  - **al-Wahidi**: [`0468IbnAhmadWahidiNaysaburi.AsbabNuzul`](https://github.com/OpenITI/0475AH/tree/261c51d1e97ba6c02a35d6aeea88e91e9349f8c6/data/0468IbnAhmadWahidiNaysaburi/0468IbnAhmadWahidiNaysaburi.AsbabNuzul), 5 versions. The Shamela 11314 version is 916 KB and comes from al-Humaydan's edition (Dar al-Islah, 2nd ed. 1412/1992).
  - **al-Suyuti**: [`0911Suyuti.LubabNuqul`](https://github.com/OpenITI/0925AH/tree/d09b86e88061df914c2ed4e0e5d733d339ce5381/data/0911Suyuti/0911Suyuti.LubabNuqul), 4 versions.
  - **al-Jassas**: [`0370IbnCaliJassas.AhkamQuran`](https://github.com/OpenITI/0375AH/tree/d78ed8794e933aa6a8fec8cbaf3954ae70673165/data/0370IbnCaliJassas/0370IbnCaliJassas.AhkamQuran), 4 versions.
  - **Ibn al-'Arabi**: [`0543IbnCarabiIshbili.AhkamQuran`](https://github.com/OpenITI/0550AH/tree/f9d419f2d0ec90dd0270d23fb12665a8f064342e/data/0543IbnCarabiIshbili/0543IbnCarabiIshbili.AhkamQuran), 3 versions.
- **The texts are structured by section headings and page markers, not by ayah.** Verses appear as quotes, «قوله تعالى: {…}». The Wahidi file has 86 section headings for the whole book.
- **The licence is unverified.** The OpenITI GitHub repos carry no LICENSE file, and the Zenodo release licence could not be read (zenodo.org blocked; [release list](https://kitab-project.org/corpus/releases) [snippet]). The underlying classical works are public domain, but the modern editions' apparatus is not. OpenITI's "clean" pass removed paratext such as introductions and footnotes, per the version metadata.
- **English Wahidi** exists verse-linked in tafsir_api, from altafsir.com. It is a modern translation and not cleared.

**Workarounds, from least to most effort:**

1. **Ahkam**: use **al-Qurtubi** (*al-Jami' li-Ahkam al-Qur'an*), which is already verse-linked (§2.1), and label it "أحكام القرآن (القرطبي)". Ibn Kathir and al-Tabari also discuss rulings and asbab inline.
2. **Asbab**: use the tafsirs that carry asbab narrations inline: al-Tabari, Ibn Kathir, al-Durr al-Manthur (Suyuti), and al-Baghawi.
3. **Build a verse-linked asbab and ahkam set**:
   - Parse the OpenITI texts.
   - Match the `{…}` quotes against Tanzil `simple-clean` to get ayah keys automatically.
   - Hand-review every match.
   - Publish the result openly, for example as a contribution to QUL.

   This is a real data project of weeks, not days, and needs a qualified reviewer. The OpenITI licence must be confirmed first.

---

## 4. Recitation audio

| Source | What | Terms found | Timing data |
|---|---|---|---|
| **everyayah.com** | Per-ayah MP3s at `everyayah.com/data/{Reciter}/{sss}{aaa}.mp3`. 79 recitations listed in its `recitations.js` ([snapshot](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/audio/everyayah.json)) | **No licence.** "its license, terms and readme paths all return 404" ([`sources.json`](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/meta/sources.json)). Per a mirror, a disclaimer for its timing files requires "link back to our site" **[snippet]** ([maqra ayah-images](https://huggingface.co/datasets/maqra-project/ayah-images)) | Per-ayah files make ayah highlighting trivial: one file per ayah |
| **mp3quran.net** (API v3) | Per-surah MP3s, 288 recordings. 220 Hafs, 13+2+1 Warsh, 11+1 Qalun, Duri 5+6, Shu'bah 3, Susi 2, and others ([snapshot](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/audio/mp3quran.json)) | **No licence found**; risan links to the files but does not copy them ([`sources.json`](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/meta/sources.json)). Unverified | None found |
| **Islamic Network CDN** (`cdn.islamic.network`) | Per-ayah: 22 recordings at 128 kbps, 30 at 64 kbps, others at 32–320 kbps. Per-surah: 158 at 128 kbps ([by-ayah](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/audio/islamic_network_by_ayah.json), [by-surah](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/data/audio/islamic_network_by_surah.json)) | The text terms allow free use with acknowledgement. For audio, "third party libraries own and retain their respective copyrights" **[snippet]** ([terms](https://alquran.cloud/terms-and-conditions)). A developer question on commercial audio use had no visible answer **[snippet]** ([forum #257](https://community.islamic.network/d/257-commercial-use-of-quran-audio-text-via-your-cdnapi-educational-app)) | None found |
| **QuranicAudio / quran.com** | Gapless per-surah MP3s used by quran_android, with a per-reciter timing DB ([code](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/app/src/main/java/com/quran/labs/androidquran/service/download/GaplessDownloadStrategy.kt)) | quran_android: data is typically "CC BY-NC-ND" ([README](https://github.com/quran/quran_android/blob/01c4809af57928bcf050cf42711a4f2518d639a6/README.md)). The QF API needs OAuth and limits caching (§1.4) | Yes: verse and word segments (QF API; QUL export) |
| **QUL recitations** | Ayah-by-ayah and gapless audio plus `segments`, `timestamp_from` and `timestamp_to` | Per-resource licence (unverified). Do not hotlink Tarteel's CDN; self-host ([tutorial](https://github.com/TarteelAI/quranic-universal-library/blob/main/app/views/docs/markdown/tutorial-recitation-end-to-end.md)) | **Yes**, word and ayah |
| **KFGQPC's own recordings** | The Complex's reciters | Offers "digital copies of its Qur'anic recitations for free general use" in "computer apps, broadcasting channels, internet websites" **[snippet]** ([qurancomplex.gov.sa ?p=3979](https://qurancomplex.gov.sa/en/?p=3979)). Which reciters this covers is unverified | Not found |

**Size of one reciter's full Quran**: not measured, because every audio host was blocked. An estimate:

- A full murattal recitation runs about 25–30 hours. One user upload of Alafasy at 128 kbps reports "about 30 hours" and "1.6 GB" **[snippet]** ([HF RASHID778/Quran-Full](https://huggingface.co/datasets/RASHID778/Quran-Full)).
- So about 1.4–1.7 GB at 128 kbps, about 0.7–0.85 GB at 64 kbps, and about 0.35–0.45 GB at 32 kbps. This is arithmetic (kbps × duration). Mujawwad recitations are longer.

**Verdict**: none of the free audio hosts publishes a clear licence for bundling or re-hosting. **Streaming from the host, and letting the user download per surah into app-private storage, is common practice**: quran_android does it with quranicaudio and everyayah mirrors. It is still not a written licence. Before launch, ask in writing (§8), or limit the choice to recordings that are clearly cleared, such as the KFGQPC recordings, once confirmed.

---

## 5. Trustworthiness

- **KFGQPC** prints and checks the Madinah Mushaf under the Saudi Ministry of Islamic Affairs. Its own apps describe a "High Resolution Processed Digital Copy" **[snippet]** ([Arab News](https://www.arabnews.pk/node/1361556/saudi-arabia), [App Store "Quran Hafs by KFGQPC"](https://apps.apple.com/sa/app/id1616321992)).
- **No formal certification scheme for third-party Quran apps was found**:
  - A KSU/Taibah proposal for digital-Quran certification sought funding and was not a live programme **[snippet]** ([Arab News](https://www.arabnews.pk/node/1041046/saudi-arabia)).
  - Apps commonly self-declare "uses the KFGQPC edition" or "Tanzil verified text".
- **Indonesia** requires an LPMQ *tashih* (PMA 44/2016) for any medium carrying the Quran text ([risan/quran-json README](https://github.com/risan/quran-json/blob/6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123/README.md)). This matters only if Mawaqeet targets Indonesia.
- **Practical trust posture**:
  - Use KFGQPC-origin text and fonts, unmodified.
  - Show the source, edition and version in the app.
  - Pin data versions with checksums.
  - Offer "report an error".
  - Do not run Quran text through any transform. Tanzil and the KFGQPC EULA both forbid changes, and it is also the right thing to do.

---

## 6. Open-source Android apps to learn from

- **quran/quran_android** (GPL-3.0, Kotlin): the reference for page images, ayah-bounds highlighting, gapless audio with timing DBs, and download management.
  - Mawaqeet has no LICENSE yet. **Copying any of its code would make Mawaqeet a derivative work, which must then be released under GPL-3.0** with source, and the README also asks for non-profit use.
  - Studying the architecture without copying code is fine.
  - Its data (page images, audio) is not GPL. It is "typically CC BY-NC-ND", and its servers are donor-funded, so **do not point Mawaqeet at files.quran.app**.
- **DigitalKhatt/mushaf-android** (MIT, OFL fonts): the cleanest licence position for a page-faithful mushaf. It is a demo, not a product.
- **quran.com-frontend-next**: a reference for rendering the QCF V1/V2/V4 fonts and for word highlighting with segments. Its code licence is unverified (§1.4).

---

## 7. Licensing summary

| Source | What | Licence / terms | Free Play app may redistribute? | Attribution | Offline OK? |
|---|---|---|---|---|---|
| Tanzil | Uthmani / Simple text (Hafs) | CC BY 3.0, verbatim only | **Yes**, unmodified | Yes: "Tanzil Project" + link to tanzil.net + notice in file | Yes |
| KFGQPC Uthmanic Hafs font v0.18 | One Unicode font | KFGQPC EULA: free use/copy/distribute; no modify/sell | **Yes**, unmodified, not sold | Keep the embedded licence | Yes |
| KFGQPC QCF V1/V2 page fonts | 604 per-page fonts | "All rights reserved" / "Test Font"; no grant in files | **Unverified**: ask KFGQPC or confirm via QUL | Unknown | Yes, if allowed |
| KFGQPC QCF V4 tajweed | Colour per-page fonts | "Charitable only, not for sale; publishing needs permission" | **Unverified**: needs permission | Unknown | — |
| Qur'anpedia KFGQPC dumps | Hafs, Warsh, Qalun, Duri, Shu'bah, Susi, Nastaleeq text | Free in apps; republishing as a dataset needs credit + version; keep current | **Yes** in-app | Not required in-app (credit anyway) | Yes, but keep updated |
| DigitalKhatt | Madina / Old Madina / IndoPak fonts + engine | OFL 1.1 + MIT | **Yes** | OFL/MIT notices | Yes |
| QUL (Tarteel) | Layouts, word scripts, tafsir, segments | Code MIT; data per resource, many "not yet confirmed" | **Per resource, unverified** | Per resource | Yes (downloadable) |
| Quran Foundation API | Text, tafsir, audio, timings | OAuth client credentials; revocable licence; no caching > 1 week | **No** for an offline app | — | **No** |
| quran_android code | App code | GPL-3.0 + "non-profit" request | Only if Mawaqeet goes GPL-3.0 | GPL notices | — |
| quran_android data | Page images, audio | "typically CC BY-NC-ND"; donor servers | No (don't hotlink) | — | — |
| spa5k/tafsir_api | 123 tafsirs JSON | MIT code; texts from QUL/quran.com/altafsir | Classical texts likely; modern ones no | Credit upstream | Yes (self-host) |
| Classical tafsir (Ibn Kathir, Tabari, Qurtubi, Baghawi, Jalalayn) | Works | Public domain; editions' apparatus may not be | **Likely yes** (edition source unverified) | Credit digitiser | Yes |
| Muyassar (KFGQPC), Wasit (Tantawi), Mukhtasar | Modern tafsir | Copyrighted; terms unverified | **Unverified**: ask | — | — |
| OpenITI | Wahidi, Suyuti, Jassas, Ibn al-'Arabi full texts | Licence unverified (none in repos) | Unverified | Cite OpenITI | Yes |
| alquran.cloud text | Text editions | Free; commercial needs acknowledgement | Yes | Acknowledge | Yes |
| Islamic Network CDN audio | Recitations | Reciters retain copyright | Stream: grey; bundle: **no** | — | Download: grey |
| everyayah.com | Per-ayah MP3 | No licence published | Stream/download: grey; bundle: **no** | Link back (timings) | Download: grey |
| mp3quran.net | Per-surah MP3, many riwayat | No licence found | Stream/download: grey; bundle: **no** | — | Download: grey |
| KFGQPC recordings | Complex's reciters | "free general use … in computer apps" [snippet] | **Likely yes** (unverified) | Credit KFGQPC | Yes |

"Grey" means it is widely done but no written permission was found. Get one before launch.

---

## 8. Storage estimates

| Item | Size | Basis |
|---|---|---|
| Quran text only (one script, Hafs) | about 1.2–1.8 MB JSON; about 0.5 MB compressed | measured (Tanzil snapshots) |
| Text for all 7 KFGQPC riwayat/scripts | about 14.5 MB JSON | measured (Qur'anpedia snapshots) |
| Word-by-word script + mushaf layout DB (QUL) | a few MB (**unverified**) | QUL pages blocked |
| Uthmanic Hafs font | 0.24 MB | measured |
| Font-rendered mushaf, QCF V1 (604 TTF) | 95 MB on disk; about 54 MB download (gz) | measured |
| Font-rendered mushaf, QCF V2 | 208 MB on disk; about 136 MB download | measured |
| Tajweed QCF V4 COLRv1 | 167 MB on disk; about 69 MB download | measured |
| DigitalKhatt engine + Madina font | about 5 MB | measured |
| Image mushaf (604 PNG pages, one width) | about 60–150 MB (**unverified estimate**) | not measurable |
| Tafsir, small (Muyassar / Jalalayn / Mukhtasar) | 2–3 MB each, 0.5–0.7 MB compressed | measured |
| Tafsir, medium (Sa'di / Baghawi / Wasit) | 6–17 MB, 1.6–4.7 MB compressed | measured |
| Tafsir, large (Ibn Kathir / Qurtubi / Tabari) | 25–37 MB, 5.5–8.4 MB compressed | measured |
| One reciter, full Quran | about 1.4–1.7 GB at 128 kbps; about 0.7–0.85 GB at 64 kbps | estimate (§4) |
| One surah of audio | Al-Baqarah ≈ 2 h ≈ 110 MB at 128 kbps; short surahs < 1 MB | estimate |

---

## 9. Options

### Option A: font-rendered Madinah mushaf (recommended direction)

- **Text and layout**:
  - KFGQPC QPC Hafs word-by-word text and a 604-page Madinah layout DB (QUL or Qur'anpedia).
  - Rendered with KFGQPC fonts: either the single **Uthmanic Hafs** font, which is cleared, or the **QCF V1/V2 per-page** fonts, which give a page-exact result but need permission.
  - Fallback if QCF permission is not granted: **DigitalKhatt** (OFL), or Uthmanic Hafs with the QUL line layout.
- **Highlighting**: users highlight or bookmark at verse level, keyed by `surah:ayah` in Room. Highlight-while-reciting uses QUL segment timings.
- **Tafsir**: optional **download packs**, one per tafsir, as compressed SQLite. Muyassar and Jalalayn are small (under 1 MB) and could be bundled if their licences are cleared.
- **Ahkam**: al-Qurtubi pack. **Asbab**: inline in al-Tabari and Ibn Kathir now; a dedicated set later (§3).
- **Audio**: per user choice, stream or download per surah or per reciter, from a source with written permission.
- **Riwayat**: Warsh, Qalun, Duri, Shu'bah and Susi as text from the Qur'anpedia dumps with KFGQPC riwayah fonts (font licence unverified). Audio comes from mp3quran's riwayah recordings (licence unverified). Per-ayah features must map through `number_in_hafs`.
- **Size**:
  - APK grows by about 3–5 MB: text, layout and the Hafs font.
  - Page fonts are an optional download of 54 MB (V1) or 136 MB (V2).
  - Tafsir packs are 0.5–8 MB each.
  - Audio is user-chosen.
- **Pros**: crisp at any zoom, dark mode for free, small, searchable, word-level highlighting, matches the print page with QCF fonts.
- **Cons**: the QCF licence needs written confirmation; more rendering work than images.

### Option B: image pages, like quran_android

- **What**: 604 pre-rendered page PNGs plus a glyph-bounds DB for highlighting.
- **Size**: about 60–150 MB per resolution (unverified).
- **Pros**: pixel-exact print look; simple renderer.
- **Cons**:
  - **No cleared image source.** quran_android's images are KFGQPC artwork, "typically CC BY-NC-ND", on donor servers. Self-rendering them from QCF fonts inherits the QCF licence question.
  - Larger; blurry or heavy on tablets; dark mode by inverting the image; no reflow; needs its own bounds DB.

### Option C: text-only Uthmani reader

- **What**: Tanzil Uthmani text (CC BY 3.0) in the KFGQPC Uthmanic Hafs font (EULA), reflowed by surah, not page-faithful.
- **Size**: about 2 MB total; bundle it in the APK.
- **Pros**: every licence is clear today; tiny; fully offline from first launch; easy verse highlighting, search and tafsir side panel. Riwayat text can be added at about 2 MB each.
- **Cons**: not the printed Madinah page (no page/line fidelity), which many users expect.

### Recommendation

1. **Ship C first, built so it can grow into A.** It is licence-clean and small, and it covers verse highlighting, bookmarks and the tafsir panel.
   - Data: Tanzil Uthmani or the KFGQPC QPC text, plus the Uthmanic Hafs font.
   - Tafsir: Jalalayn bundled; al-Tabari, Ibn Kathir, al-Qurtubi and al-Baghawi as downloadable packs; Muyassar and Sa'di once their terms are confirmed.
   - Audio: streaming with per-surah download.
2. **In parallel, write to KFGQPC** for the QCF V1/V2 page fonts and the riwayah fonts, and to the audio hosts.
3. **Add A's page view** once permission arrives, or with DigitalKhatt if it does not.
4. **Avoid B.**
5. **Never depend on the Quran Foundation API**: OAuth secret, revocable licence, one-week cache limit.

---

## 10. Open questions for the owner

1. **Page fidelity**: is a reflowed Uthmani text (C) acceptable for v1, or is the printed Madinah page (A with QCF) a must from day one?
2. **Licence for Mawaqeet**: will the app stay closed-source? If so, no quran_android code may be reused. If you would choose GPL-3.0, reuse becomes possible, but its README still asks for non-profit use.
3. **Permission letters**: should we write to KFGQPC (QCF fonts, Muyassar, riwayah fonts, recordings), everyayah, mp3quran and Islamic Network before building audio?
4. **Tafsir scope**: which tafsirs at launch? Classical public-domain works are lowest-risk. Muyassar, Sa'di (life+70 expiry 1 Jan 2027), Wasit and Mukhtasar need clearance.
5. **Asbab/ahkam**: is "Qurtubi as ahkam + asbab inline in Tabari/Ibn Kathir" enough for v1, or fund the verse-linking data project (§3), which needs a qualified reviewer?
6. **Riwayat**: Hafs only at launch, or Warsh and Qalun too? They change verse numbering for audio, tafsir and highlights.
7. **Audio defaults**: streaming only, or download as well? Which bitrate (64 vs 128 kbps, about 0.8 vs 1.6 GB per reciter)? Highlight-while-reciting (needs segment data and its licence)?
8. **Hosting**: if any data must be self-hosted, as QUL asks for audio, is a free static host such as GitHub Releases acceptable? It must hold no secrets.
9. **Error reporting**: who reviews user reports of text or tafsir errors?

---

## Sources

Repositories read (commit, date):

- [risan/quran-json](https://github.com/risan/quran-json) @ `6523a9ad3b73bb7e8cb3a9cdf0ea774b8bab3123` (2026-10-01)
- [spa5k/tafsir_api](https://github.com/spa5k/tafsir_api) @ `311a038bf532fa84566ca1bb2cdbeb210da3d5ed` (2026-11-16)
- [quran/quran_android](https://github.com/quran/quran_android) @ `01c4809af57928bcf050cf42711a4f2518d639a6` (2026-12-14)
- [quran/quran.com-frontend-next](https://github.com/quran/quran.com-frontend-next) @ `4e2473e7fc659554f493234833f2466146a0c5b4` (2026-12-01)
- [quran/quran.com-images](https://github.com/quran/quran.com-images) @ `dbda5689691defc7e3b28314cc2d035ff027795c` (2026-02-21)
- [TarteelAI/quranic-universal-library](https://github.com/TarteelAI/quranic-universal-library), `main` as of 2026-12-14 (docs under `app/views/docs/markdown/`)
- [DigitalKhatt/digitalkhatt-js](https://github.com/DigitalKhatt/digitalkhatt-js) @ `94b9f97d16fb23a25aa26b4c6395f0494f79f3c8` (2026-12-10); [DigitalKhatt/mushaf-android](https://github.com/DigitalKhatt/mushaf-android), `HEAD`
- [fawazahmed0/quran-api](https://github.com/fawazahmed0/quran-api), branch `1`
- [OpenITI/0375AH](https://github.com/OpenITI/0375AH) @ `d78ed879…`, [0475AH](https://github.com/OpenITI/0475AH) @ `261c51d1…`, [0550AH](https://github.com/OpenITI/0550AH) @ `f9d419f2…`, [0925AH](https://github.com/OpenITI/0925AH) @ `d09b86e8…`
- [aboutcode-org/scancode-toolkit](https://github.com/aboutcode-org/scancode-toolkit/blob/develop/src/licensedcode/data/licenses/kfgqpc-uthmanic-script-hafs.LICENSE), `develop`

Web pages: these were known only through search snippets, because the hosts were blocked. All are linked inline above and marked **[snippet]**.
