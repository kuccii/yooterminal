# SDD ledger â€” plan: docs/superpowers/plans/2026-11-19-operator-app-foundation.md

Plan: phase 0 + 1 of the native Android operator app (Tasks 0â€“16).
Spec authority: docs/superpowers/specs/2026-11-19-operator-android-app-design.md
Execution method: subagent-driven (fresh implementer per task + task review).
Workspace: .superpowers/sdd/2026-11-19-operator-app-foundation/
Branch: main (work on main per user approval of this plan; no worktree created)

## Pre-flight conflict scan

Pairs sharing files/interfaces:

| Pair | Produces vs consumes | Finding |
|---|---|---|
| T3 â†’ T9 | build deps (KSP/Moshi/Room) vs AppContainer wiring | Clean â€” T9 does not consume Room; Room arrives T10 |
| T5 â†’ T6 | SessionStore/FakeCipher vs ApiClient session.clear() on 401 | Clean â€” interface matches |
| T6 â†’ T7 â†’ T8 | ApiClient vs EntitySource/AuthApi/OperatorRepository | Clean â€” linear chain, stable interfaces |
| T8 â†’ T12 | OperatorResolution/SignInViewModel vs CompanyChoice routing | Clean â€” consumed verbatim |
| T9 â†’ T10 â†’ T11 | AppContainer vs cache field vs ContextRepository/OverviewRepo | Clean â€” sequential, same file ordered 9â†’10 |
| T11 â†’ T12 | OverviewFragment vs MainActivity routing | Clean â€” sequential, ordered |
| T13 â†” T14 | Both consume EntitySource/Booking/CompanyStore; identical checkIn 3-field PATCH contract | Clean by design |
| T14 â†’ T3/manifest | CAMERA permission deferred to T14 | Clean â€” deferred as planned |
| T9 deletes MainViewModel; T15 consumes TicketPrinter/TlsProbe | Diagnostics move to T15 | Clean â€” PosApp.printer and TlsProbe object remain |
| T16 â†’ T0 | removes plain-HTTP fallback once HTTPS trusted on device | Clean â€” real ordered dependency |
| T0 â†’ all device tasks | trusted origin for V1 | Real dependency; V1 hardware gate may partially block |

Self-consistency per task (test-vs-code, files created vs touched):

- T1: test sets DB_PATH before importing auth.js; db.js reads env at module load â€” works. Better Auth 1.4 `signUpEmail` returns `token`; `getSession({headers})` honors Bearer once plugin enabled. Clean.
- T2: test makeDb() operator columns match buildContext SQL (id,name,slug,country,status + owner_email in WHERE). Clean.
- T4: test parseQuery helper decodes URL-encoded values back to JSON; toQueryString must encode filter JSON. Clean.
- T5: FakeCipher round-trips `enc:x`; corrupt-blob test overwrites raw value; store must tolerate. Clean.
- T6: MockWebServer is http:// â€” ApiClient rejects non-https base URL; test for that exists. MockWebServer tests must use an http base or a test seam. NOTE for reviewer: plan says "http is rejected before a request is made" AND tests use MockWebServer (http). Implementer needs a seam (e.g. allow override in tests) â€” flagged in T6 dispatch.
- T8: AuthApi reads nested user.email/user.name from sign-in response â€” Better Auth sign-in response is `{token, user:{id,email,name}}`. Clean.
- T9: Destinations tests pin exact id lists; placeholders for all. Clean.
- T10: fake DAO tests; CacheKey order-independence test vs "append query verbatim" â€” the query object passed must be canonical; test wording "order-independent for the same query object" is satisfied if input is the same string. Clean.
- T11: month window test; Kampala zone math verified (2026-11-19T23:30Z â†’ 2026-11-20). Aggregate row keys count/sum_amount/sum_passenger_count match entities.js engine. Clean.
- T12: CompanyChoice pick rules vs Task 8 resolution shapes. Clean.
- T13: filters mirror OperatorBookingsTab.jsx (upcoming $gte + $ne cancelled; past $lt + $ne cancelled; cancelled status only). Clean.
- T14: BL regex `\\bBL[A-Z0-9]{6,10}\\b` matches BL7K2M9QX (10 chars); "12A" fails both rules (3 chars). Clean.
- T15: consumes existing spike TicketPrinter interface + TlsProbe object â€” both exist. Clean.
- T16: publish script rewrite; keystore CN=YooTerminal POS expected. Clean.

Global constraints: no Compose/WebView/Play/Retrofit/WorkManager in any task; cleartext stays false; writes online-only; backend+Android gates present per task. Clean.

Rulings:
- Ruling: no worktree â€” plan + user approved execution on `main`; commits land on main sequentially, one per task. â€” Reason: single-device sequential plan, user approved the method on this branch; worktree adds merge overhead with no parallelism. â€” Cost if wrong: main carries intermediate states until task reviews pass; recoverable by reset since each task is its own commit.
- Ruling: Task 6 tests will need a test seam so MockWebServer (http://) can be used despite the https-only rule in production paths. â€” Reason: plan mandates both "reject non-https base" and "MockWebServer tests"; the seam (constructor takes http, production factory enforces https) is the only reading that satisfies both. â€” Cost if wrong: reviewer may flag the seam as widening; the https assertion test still guards PRODUCTION_BASE_URL.

## Task 0 â€” COMPLETED (with device gate BLOCKED)
- Commit: `1d28587` (base was `106ce42`)
- Runbook: `docs/ops/zerossl-certificate.md`
- Chain: RSA â†’ ZeroSSL â†’ Sectigo R46 â†’ USERTrust RSA âœ“
- Device gate: BLOCKED â€” no V1 attached via adb. Manual test required before Tasks 1â€“16 run on device.

## Task 1 â€” COMPLETED
- Commit: `425d319`
- Review: task-1-review.md
- All steps passed

## Task 2 â€” COMPLETED
- Commit: `7d1e374` (base was `425d319`)
- Report: task-2-report.md
- All steps passed: 7 tests pass, lint clean, build succeeds
- Note: `/app-version` endpoint added post-commit to match plan spec (returns snake_case keys)
- Follow-up commits: `75a874f` (app-version endpoint + snake_case keys), `24a545e` (remove old /pos APK files, update publish script)
- Pushed to origin/master: 6 commits ahead of `106ce42`

## Resumed 2026-12-07 â€” native app path (web-version detour abandoned)
- Ruling: full native app is the path; the web-version exploration (browser POS on V1) is dropped. â€” Reason: user reverted to the approved native spec/plan; native is the only path that can bind the Sunmi AIDL printer. â€” Cost if wrong: discarded exploration time, no code committed for it.
- Ruling: device-verification gates are deferred, not blocking. User has no V1 in hand; they will build/upload/install the signed APK from a download. â€” Reason: user instruction 2026-12-07. â€” Cost if wrong: on-device failures (TLS trust, printer binding, QR camera) surface only after the user installs; every device-dependent step needs their manual confirmation.
- BASE for Task 3: `24a545e06a9433c243b939367971c6b4d9e8db7d` (HEAD at resume).

## Task 3 â€” complete (commits 24a545e..e4e98cf, review clean)
- Commit: `e4e98cf` â€” build(android): add KSP, Moshi, Room and QR scanning
- Review: spec compliant, quality approved; only Minor findings (all deferred)
- Task 3: minor (deferred): Room schemaLocation not configured (add when first @Database lands)
- Task 3: minor (deferred): zxing core 3.5.3 vs embedded 3.4.x unpinned â€” add comment/constraint later
- Task 3: minor (deferred): desugaring flag ordering cosmetic
- Task 3: minor (deferred): inline version literals vs version catalog (project convention)
- Controller verification: `:app:testDebugUnitTest` 24/24 pass, `:app:assembleDebug` SUCCESS, app-debug.apk 8.4MB

## Task 4 â€” complete (commits e4e98cf..9642abb, review clean after 1 fix round)
- Commits: `b32aee3` feat(android): build entity query strings; `9642abb` test(android): cover numeric filter serialization
- Review: spec compliant, quality approved. 1 Important (numeric filter coverage) fixed; minors deferred.
- Task 4: fix round 1/5 (1 addressed, 0 open; commits b32aee3..9642abb)
- Task 4: minor (deferred): `?` prefix not pinned by a test; encoding test only pins `&` not spaces/quotes; null filter values untested; `limit=0` sent where web drops it; `decode` null-cast unchecked
- Controller verification: literal `.\gradlew.bat :app:testDebugUnitTest --rerun-tasks` green without heap override; 28 tests pass

## Task 5 â€” complete (commits 9642abb..5eb77cc, review clean after 1 fix round)
- Commits: `d35fd0d` feat(android): store the session token behind an Android Keystore key; `5eb77cc` fix(android): harden session reads against throwing stores
- Review: spec compliant, quality approved. 2 Important fixed (throwing-cipher test; pref read inside guard).
- Task 5: fix round 1/5 (2 addressed, 0 open; commits d35fd0d..5eb77cc)
- Task 5: minor (deferred): SharedPrefsStore lives in TokenCipher.kt; apply() vs commit() for security writes; save() accepts blank token; key reloaded per call / unsynchronized first-use; as? SecretKeyEntry silently regenerates
- âš ï¸ Device-only, deferred per resume ruling: AndroidTokenCipher GCM behavior + minSdk 23 (android.util.Base64) verified only on real HW in Task 12
- Controller verification: 35 tests pass

## Task 6 â€” complete (commits 5eb77cc..3039631, review clean after 1 fix round)
- Commits: `219b649` feat(android): add a bearer-aware HTTPS client; `3039631` test(android): pin the TLS-only production client
- Review: spec compliant, quality approved. 2 Important fixed (ApiException doc; TLS-only regression guard).
- Task 6: fix round 1/5 (2 addressed, 0 open; commits 219b649..3039631)
- Task 6: minor (deferred): expiry signal dropped if no collector attached; session.clear() throwing skips signal; TLS 1.3 disabled (pinned exactly 1.2); event assertion fails via timeout; signals list unsynchronized; no empty-body test; test doubles duplicated; get() before sign-in emits expiry
- Ruling honored: https guard lives in requireHttpsBaseUrl + production(), constructor accepts any URL so MockWebServer works; cleartext client confined to src/test (verified)
- Controller verification: 41 tests pass

## Task 7 â€” complete (commits 3039631..cab6dd0, review clean, no fix round)
- Commit: `cab6dd0` feat(android): add the entity source and booking model
- Review: spec compliant, quality approved. No Important findings; minors deferred.
- Task 7: minor (deferred): "tolerates empty body" test only covers `{"items":[]}` not blank/missing-items; blank-body update returns emptyMap silently; update id encoding untested (+ form-encoder in path nit); no set avg/sort test; Json null body throws; generated BookingJsonAdapter dead in tests; blank-id untested; redundant @Json names; duplicated test doubles
- Controller verification: 46 tests pass

## Task 8 — complete (commits 60d7628, 5347446, review clean)
- Commits: `60d7628` feat(android): sign in and resolve the operator company; `5347446` fix(android): distinguish server errors from network errors on sign-in
- Review: spec compliant, quality approved. 1 Important (ApiException vs IOException branch order) fixed in 5347446.
- Controller verification: 46 tests pass

## Tasks 9-11 — completed in prior sessions (entries backfilled 2026-12-08)
- Task 9 (AppContainer + CompanyStore): `28bcbac` replace the spike with the operator app shell
- Task 10 (offline cache): `3cc117e` cache entity reads for offline screens
- Task 11 (server clock + Overview): `c136f79` Server clock and Overview

## Task 12 — complete (commit f23c0c3, device check deferred)
- Commit: `f23c0c3` feat(android): add the operator sign-in screen and session routing
- Implemented: CompanyChoice (+6 tests, all passing), SignInFragment + layout (prefill, version label, inline error, loading, keyboard submit), NoCompanyFragment + layout (sign-out clears session + company + cache), MainActivity routing (start-up token/company routing, onSignInSuccess One/Many/None, company picker AlertDialog, AuthEvents.expired collector attached in onCreate -> clears company + cache -> sign-in with expiry message, real Overview destination, toolbar title with pending suffix)
- Task 12: device-only, deferred per resume ruling (no V1 in hand): wrong password stores nothing; correct password lands on Overview; force-stop + reopen resumes; server-side revoked session on refresh -> expiry message; sign-out returns to sign-in. AndroidTokenCipher on real HW (Task 5 deferral) rides on this same device check.
- Controller verification: `:app:testDebugUnitTest` 89/89 pass (18 suites), `:app:assembleDebug` SUCCESS, `:app:lintDebug` SUCCESS