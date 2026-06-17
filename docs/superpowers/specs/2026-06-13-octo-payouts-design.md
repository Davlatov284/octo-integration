# OCT Payouts Module — Design Spec

Date: 2026-06-13
Status: approved by user (brainstorming Q&A)
API reference: `docs/api/octo-payouts-spec.md` (merged from `docs/api/oct-payouts-uzcard-humo.pdf`, doc v1.5)
Builds on: the shipped payment-acceptance library v0.1.0 (`docs/superpowers/specs/2026-06-12-octo-payment-library-design.md`)

## 1. Goal

Add the OCTO **OCT Payouts** API (B2C credit-transfer — sending money TO a recipient's HUMO/Uzcard card) to the existing library as a new package, exposed as `octo.payouts()` alongside `payments()`/`cards()`/`fiscal()`. Same DX philosophy: the developer supplies business data + credentials once; the library hides JWT token management, the two-stage init→payout flow, status polling, and the distinct error space. Ships as **v0.2.0** (additive, backward-compatible).

## 2. Confirmed decisions (brainstorming)

| Decision | Value |
|---|---|
| Integration | New `io.github.davlatov284.octo.payout` package in `octo-core`; starter extended. One client, one dependency. |
| Token mgmt | Auto-managed transparent JWT — fetched on demand, cached thread-safely, auto-refreshed before expiry and on auth failure. `payouts().login()` exposed for advanced use. |
| Base URLs | `octo.payout.base-url` + `octo.payout.checkout-url`, both default `https://secure.octo.uz`, configurable. |
| BRV/detailSenderData | Structural validation only; server enforces the threshold (210). No hard-coded BRV. |
| Medium post | Add a short Uzbek OCT Payouts section. |
| Version | 0.2.0 |

## 3. Package structure

```
octo-core/.../octo/
├── OctoClient.java                 + payoutLogin/payoutPassword/payoutBaseUrl/payoutCheckoutUrl/
│                                     payoutTokenRefreshMargin builder fields; + payouts() accessor + field
├── payout/
│   ├── PayoutsApi.java             octo.payouts(): login / init / execute / status
│   ├── PayoutToken.java            record(accessToken, expiresAt Instant); internal cache value
│   ├── InitPayoutRequest.java      builder (recipient/sender/document/amount/cardType/productId/…)
│   ├── PayoutInit.java             /init response record (octoPayoutUUID, status, totalAmount, currency, cardType)
│   ├── Payout.java                 /payout + /payout_info response record
│   ├── PayoutStatus.java           enum INIT/CHECKED/PENDING/SUCCEEDED/FAILED/UNRESOLVED/UNKNOWN + fromApi
│   ├── PayoutError.java            enum 101..105/201..220/301/601/900 + UNKNOWN + fromCode(int)
│   ├── DocType.java                enum PASSPORT/DRIV_LIC/INS_POL/ID_CARD + apiValue
│   ├── RecipientData.java          builder (lastName,firstName req; pan, CardExpiry exp req; pinfl,birthDate,userId,phone,email opt)
│   ├── SenderData.java             builder (lastName,firstName,pinfl req; middleName opt)
│   └── SenderDocument.java         builder (nationality,docType,seriesNumber,docExpires,birthDate — all req when present)
├── internal/
│   └── OctoHttpTransport.java      + postWithBearer / getWithBearer / postNoAuth (see §6)
├── exception/
│   ├── OctoApiException.java       + errDescription field/accessor (additive; 3-arg ctor delegates null)
│   └── (OctoNetworkException, OctoValidationException reused)
└── model/                          reuse Currency, CardVendor (uzcard/humo → cardType), CardExpiry (YYMM)

octo-spring-boot-starter/.../spring/
├── OctoProperties.java             + nested Payout { login, password, baseUrl, checkoutUrl, tokenRefreshMargin }
└── OctoAutoConfiguration.java      wire payout fields into OctoClient.builder() (no new bean, no controller)
```

## 4. Authentication (auto-managed JWT)

- `OctoClient.Builder` gains: `payoutLogin(String)`, `payoutPassword(String)`, `payoutBaseUrl(String)` (default `https://secure.octo.uz`), `payoutCheckoutUrl(String)` (default same), `payoutTokenRefreshMargin(Duration)` (default 60s). Stored on `OctoConfig` (record grows — internal, fine).
- `PayoutsApi` holds an `AtomicReference<PayoutToken>` (or synchronized accessor). `currentToken()`:
  1. if cached token present and `now < expiresAt - margin` → reuse;
  2. else `POST {payoutBaseUrl}/lk/login {login,password}` → parse `access_token` + compute `expiresAt` from `expires_in` (fallback parse `expires_at`); cache; return.
- Every payout call calls `currentToken()` then `transport.postWithBearer/getWithBearer(url, body, token)`.
- On `OctoApiException` with `error == 104` (INVALID_MERCHANT_SECRET) **or** an auth-class failure mid-call, invalidate the cache, fetch once more, retry the call a single time. (Login itself is never retried this way — avoids loops.)
- Thread-safety: token fetch guarded so concurrent first-callers don't stampede (double-checked under a lock, or `synchronized` on a private monitor). Correctness over micro-optimization.
- `payouts().login()` returns a fresh `PayoutToken` (advanced/manual; also used by tests).
- Validation: if any payout method is called without `payoutLogin`/`payoutPassword` configured → `OctoValidationException` with a clear message ("octo.payout.login/password required to use payouts()"). Credentials are NOT required to build the client (payments-only users unaffected).

## 5. API surface

`PayoutsApi` (obtained via `octo.payouts()`):

| Method | Endpoint | Returns | Notes |
|---|---|---|---|
| `PayoutInit init(InitPayoutRequest r)` | POST `{base}/api/payouts/init` | `PayoutInit` | auto-UUID `shopTransactionId` at build(); writes octoShopId/octoSecret into body |
| `Payout execute(String octoPayoutUUID)` | POST `{base}/api/payouts/payout` | `Payout` | UUID 30-min TTL; guards non-blank |
| `Payout status(String octoPayoutUUID)` | GET `{checkout}/api/payouts/payout_info/{uuid}` | `Payout` | safe to poll; guards non-blank |
| `PayoutToken login()` | POST `{base}/lk/login` | `PayoutToken` | advanced/manual |

`InitPayoutRequest.builder()`:
- `recipient(RecipientData)` — required.
- `sender(SenderData)` — required.
- `senderDocument(SenderDocument)` — optional (include for amounts above the BRV threshold).
- `amount(BigDecimal, Currency)` — required, positive (validated; matches payments convention).
- `cardType(CardVendor)` — required (UZCARD/HUMO → apiValue uzcard/humo). bank_card is rejected with `OctoValidationException` (payouts support only Humo/Uzcard).
- `productId(String)` — required.
- `description(String)` — required.
- `language(Language)` — optional.
- `shopTransactionId(String)` — optional; auto-UUID at `build()` (crash-safe recovery, mirrors payments deviation 6b/7), readable before send.
- `build()` auto-fills nothing credential-related (octoShopId/octoSecret injected by `PayoutsApi` from config at call time).

`InitPayoutRequest` serialization writes: `octoShopId`, `octoSecret` (from config), `shopTransactionId`, `userData{...}`, `senderData{...}`, `detailSenderData{...}` (only when present), `totalAmount`, `currency`, `cardType`, `productId`, `description`, `language?`. `exp` via `CardExpiry.toApiValue()` (YYMM, Locale.ROOT). Amounts via `OctoJson.write` (plain BigDecimal, no scientific notation).

Response records parse from `data.*` (camelCase here): `PayoutInit(shopTransactionId, octoPayoutUUID, status, rawStatus, totalAmount, currency, cardType)`; `Payout(shopTransactionId, octoPayoutUUID, status, rawStatus, totalAmount, currency, cardType, maskedPan, cardCountry, payoutTime, description, createTime, errorCode, processingReference)`. All numeric/optional fields null-safe via `OctoJson` helpers; dates kept as raw `String` (documented formats — no parsing in v0.2.0). `maskedPan` is already masked by OCTO; `PayoutToken.toString()` redacts the access token.

## 6. Transport additions (internal, small)

`OctoHttpTransport` currently injects snake_case credentials when `withCredentials=true` and has `postData/postRoot/getData`. Add:
- `JsonNode postWithBearer(String absoluteUrlOrPath, ObjectNode body, String bearer)` — sets `Authorization: Bearer`, NO body-cred injection, returns `data` node after envelope check.
- `JsonNode getWithBearer(String url, String bearer)` — GET with Bearer.
- `JsonNode postNoAuth(String url, ObjectNode body)` — for `/lk/login` (no auth header, no cred injection).
- These accept a full base URL (payout base/checkout differ from the payments `baseUrl`), so the methods take an absolute URL the caller builds (`payoutBaseUrl + path`). Existing payment methods keep using `config.baseUrl()` unchanged.
- Envelope handling reused as-is: numeric non-zero `error` → `OctoApiException` (now carrying `errDescription`); 5xx/429/408 non-envelope → `OctoNetworkException`; status-aware classification from payments deviation log applies unchanged.
- `errDescription` extraction: in `checkEnvelope`, when building `OctoApiException`, also read `errDescription` and pass it. `OctoApiException` gains a 4-arg ctor `(int, String errMessage, String apiMessageForDevelopers, String errDescription)`; the existing 3-arg delegates with `errDescription=null`. New accessor `errDescription()`.

## 7. Error handling

- `PayoutError` enum: AUTH 101 IP_NOT_ALLOWED, 102 BAD_REQUEST, 103 TOO_MANY_REQUESTS, 104 INVALID_MERCHANT_SECRET, 105 MERCHANT_PAYOUTS_DISABLED; VALIDATION 201 INVALID_AMOUNT, 202 INVALID_CARD_DATA, 203 INVALID_EXP, 204 INVALID_UUID, 206 INVALID_PAYOUT_STATUS, 207 INVALID_PAYOUT_METHOD, 208 INVALID_CURRENCY_FORMAT, 209 INVALID_NATIONALITY_FORMAT, 210 DETAIL_SENDER_DATA_REQUIRED, 211 MERCHANT_CURRENCY_NOT_ALLOWED, 212 UNSUPPORTED_CURRENCY, 213 PAYOUT_NOT_FOUND, 214 PAYOUT_TTL_EXPIRED, 220 FIELD_VALIDATION_FAILED; EXTERNAL 301 EXTERNAL_VALIDATION_FAILED; LIMIT 601 LIMIT_VALIDATION_FAILED; SYSTEM 900 SYSTEM_ERROR; UNKNOWN(-1). `code()` + `fromCode(int)`.
- Failures surface as `OctoApiException` (shared with payments) — callers read `errorCode()` and, for payouts, `PayoutError.fromCode(e.errorCode())`. `errDescription()` carries Limit Service detail. This keeps one exception type across the library.
- `OctoNetworkException` (no auto-retry on mutating init/execute beyond the single auth-refresh retry) + `OctoValidationException` (pre-flight) reused.

## 8. Starter

- `OctoProperties` gains nested `Payout`: `login`, `password`, `baseUrl` (default `https://secure.octo.uz`), `checkoutUrl` (default same), `tokenRefreshMargin` (Duration, default 60s).
- `OctoAutoConfiguration.octoClient(...)` wires these into the builder when present. Payout creds are optional — a payments-only app with no `octo.payout.*` still starts; payouts() then throws `OctoValidationException` only if actually called.
- No new bean, no webhook controller (payouts have no callbacks — status is polled).
- `spring-configuration-metadata.json` regenerates with the new properties (configuration-processor already on).

## 9. Testing

- **octo-core (WireMock):** login (token shape, expires_in→expiresAt); init full-contract body (octoShopId/octoSecret camelCase, userData/senderData, detailSenderData only when present, exp YYMM, plain-decimal amount, auto-UUID shopTransactionId); execute (UUID body, SUCCEEDED/FAILED/UNRESOLVED parse incl. maskedPan/processingReference); status (GET path, all fields incl. errorCode/createTime); token caching (1 login for N calls), auto-refresh after expiry+margin, 104-triggers-single-refresh-retry, refresh-on-expired; error-code mapping (201/210/601 with errDescription/900); PayoutStatus incl. UNRESOLVED + UNKNOWN fallback; cardType bank_card rejected; missing payout creds → OctoValidationException; PayoutToken.toString redaction.
- **starter:** `ApplicationContextRunner` — `octo.payout.*` binds onto the client; payments-only context (no payout props) still builds and `payouts()` throws only on use.
- All against WireMock (`wiremock-jetty12`), no network. Target: green reactor build.

## 10. Documentation deliverables

- `README.md` + `README.uz.md`: new section "OCT Payouts (B2C credit transfer) / OCT To'lovlar (kartaga pul o'tkazish)" — what OCT is (credit vs debit), config (`octo.payout.*` table rows), quick start (init→execute→status), recipient/sender/document builders, BRV/detailSenderData rule + caveat, error table (payout codes), polling-for-final-status note, "no payout webhook" note, base-URL "confirm with OCTO" caveat. Both keep code-block parity.
- `MEDIUM_POST.md` (Uzbek): short OCT Payouts section (what it is, 3-call flow, code snippet, link).
- English Javadoc on all new public types.
- `docs/api/octo-payouts-spec.md` (already written) + PDF moved to `docs/api/oct-payouts-uzcard-humo.pdf` (done).

## 11. Versioning & compatibility

- Bump all module versions `0.1.0` → `0.2.0` (parent + children + the `octo-core` dependency-management pin).
- Backward compatible: only additions. `OctoApiException` gains a ctor + accessor (existing ctor preserved). `OctoConfig` record grows (internal). No public payments API changes.
- Re-tag `v0.2.0` after merge (manual, like v0.1.0).

## 12. Out of scope (v0.2.0)

- Daily 09:00 merchant-balance check (internal OCTO/ABS process; not merchant-callable).
- Token-based payouts (PDF: unsupported in this version — PAN only).
- Payout webhooks/notifications (none exist).
- Parsing payout date strings into temporal types (kept raw String; documented formats).
- Hard-coded BRV threshold / min-max amount enforcement (server-side; values volatile/TBD).

## 13. Open risks

- Actual payout base hosts unknown — defaults to `secure.octo.uz`, configurable, README-flagged. If OCTO uses a different host, set the property; no code change needed.
- `recipientPinfl`/`recipientBirthDate` required-flags ambiguous in PDF — treated optional; server validates.
- The single auth-refresh-retry assumes `error 104` reliably signals token rejection; if OCTO uses a different code for expired tokens, the retry simply won't trigger and the original `OctoApiException` surfaces (safe, just less magic) — README documents manual `login()` as the fallback.
