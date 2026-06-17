# OCT Payouts API — Canonical Specification

Source: `oct-payouts-uzcard-humo.pdf` (28 pp, Russian, "OCT Выплаты (HUMO/Uzcard) — Спецификация для мерчантов", doc version 1.5, 26 May 2026). Translated/merged 2026-06-13.

OCT = **Original Credit Transaction**: a *credit* operation that sends money **to** a recipient's HUMO/Uzcard card (B2C payout), as opposed to the payment-acceptance API (which debits a payer). This is a separate API with its own authentication, endpoints, error codes, and statuses.

## 1. Auth & base URLs

- **Auth:** JWT Bearer. `POST /lk/login` with `{login, password}` returns `data.access_token` (type `Bearer`, `expires_in` 1800 s = 30 min). All other calls send `Authorization: Bearer {access_token}`. Token must be refreshed after expiry.
- **Additional body credentials:** `/api/payouts/init` ALSO requires `octoShopId` (number) + `octoSecret` (string) in the JSON body — **camelCase**, unlike the payments API's snake_case `octo_shop_id`/`octo_secret`.
- **Base URLs (placeholders in PDF — actual hosts must be confirmed with OCTO):**
  - `{{base_url}}` — `/lk/login`, `/api/payouts/init`, `/api/payouts/payout`
  - `{base_checkout_url}` — `/api/payouts/payout_info/{octoPayoutUUID}`
- **Envelope (all endpoints):** `error` (int, 0 = success), `errMessage` (string), `errDescription` (string — populated for Limit Service errors, 600-series), `data` (object, null on error). Note `errDescription` is NEW vs the payments API.

## 2. Endpoints

### 2.1 POST `/lk/login` — obtain auth token

Request body: `{ "login": "...", "password": "..." }` (both STRING, required; issued by OCTO).

Success `data`: `access_token` (string), `token_type` ("Bearer"), `expires_in` (number, sec), `expires_at` (string `yyyy-MM-dd HH:mm:ss`), `role` {id, name, displayName, actions{...}, admin}.

```json
{"error":0,"errMessage":"","data":{"access_token":"eyhbG…","expires_in":1800,
 "expires_at":"2025-07-23 18:41:05","token_type":"Bearer",
 "role":{"id":4,"name":"Ypabl","displayName":"Ypabl",
   "actions":{"merchantDefault":true,"merchantRefunds":true,"merchantCreateSub":true},"admin":false}}}
```
Error: `{"error":1,"errMessage":"not_found","data":null}`.

### 2.2 POST `/api/payouts/init` — initiate payout (validation stage)

Headers: `Authorization: Bearer {token}`, `Content-Type: application/json`.
Validates and pre-approves; returns `octoPayoutUUID` + status `CHECKED` (or `FAILED`). Use the UUID for `/payout`.

Request fields:

| Field | Type | Req | Description |
|---|---|---|---|
| octoShopId | Number | Yes | Shop ID (merchant cabinet) |
| octoSecret | String | Yes | Shop secret (merchant cabinet) — keep server-side |
| shopTransactionId | String | Yes | Merchant-unique txn id (dedup) |
| userData | Object | Yes | Recipient info |
| userData.userId | String | No | Recipient id in merchant DB |
| userData.phone | String | No | Recipient phone |
| userData.email | String | No | Recipient email |
| userData.lastName | String | Yes | Recipient last name |
| userData.firstName | String | Yes | Recipient first name |
| userData.recipientPinfl | String | (per docs example) | Recipient PINFL |
| userData.recipientBirthDate | String | (per docs example) | `dd.MM.yyyy` |
| userData.pan | String | Yes | Recipient card number |
| userData.exp | String | Yes | Card expiry **YYMM** ("ГГММ"; example `2808`) |
| senderData | Object | Yes | Sender (merchant director) info |
| senderData.lastName | String | Yes | Director last name |
| senderData.firstName | String | Yes | Director first name |
| senderData.middleName | String | No | Director middle name |
| senderData.pinfl | String | Yes | Sender PINFL |
| detailSenderData | Object | No* | *Required when amount > 36 BRV (uzcard) or > 50 BRV (humo); else error 210 |
| detailSenderData.nationality | String | Yes if block sent | alpha-3 ISO 3166 |
| detailSenderData.docType | String | Yes if block sent | PASSPORT / DRIV_LIC / INS_POL / ID_CARD |
| detailSenderData.seriesNumber | String | Yes if block sent | Document series+number |
| detailSenderData.docExpires | String | Yes if block sent | `dd.MM.yyyy` |
| detailSenderData.birthDate | String | Yes if block sent | `dd.MM.yyyy` |
| totalAmount | Number | Yes | Amount in sum |
| currency | String | Yes | ISO-4217 alpha (UZS) |
| cardType | String | Yes | `uzcard` / `humo` |
| productId | String | Yes | Merchant entity id this payout relates to (policy/order/refund…) |
| description | String | Yes | Payout description |
| language | String | No | Payment-form language; `ru` documented; default browser/`en` |

Success `data`: `shopTransactionId`, `octoPayoutUUID`, `status` (CHECKED), `totalAmount`, `currency`, `cardType`.

```json
{"error":0,"errMessage":"","errDescription":"","data":{
 "shopTransactionId":"c9211e0f-…","octoPayoutUUID":"e3f40dc3-…",
 "status":"CHECKED","totalAmount":1000.0,"currency":"UZS","cardType":"humo"}}
```
Error (HTTP 400): `{"error":601,"errMessage":"LIMIT_VALIDATION_FAILED","errDescription":"Разовый лимит…","data":null}`.

Notes: payout is by PAN only (token payouts not supported in this version). Supported schemes: HUMO, Uzcard.

### 2.3 POST `/api/payouts/payout` — execute payout

Headers: Bearer. Body: `{ "octoPayoutUUID": "…" }` (string, required — from `/init`).
Calls processing; status → `SUCCEEDED` / `FAILED` / `UNRESOLVED`.

Success `data`: `shopTransactionId`, `octoPayoutUUID`, `status`, `totalAmount`, `cardCountry`, `maskedPan`, `payoutTime` (`dd.MM.yyyy HH:mm:ss`), `currency`, `cardType`, `processingReference` (present when SUCCEEDED).

```json
{"error":0,"errMessage":"","errDescription":"","data":{
 "shopTransactionId":"1f78980c-…","octoPayoutUUID":"f7ca8d68-…","status":"SUCCEEDED",
 "totalAmount":100,"cardCountry":"UZB","maskedPan":"860055******8700",
 "payoutTime":"13.10.2025 11:39:53","currency":"UZS","cardType":"uzcard",
 "processingReference":"002569874830"}}
```
Error (HTTP 500): `{"error":900,"errMessage":"SYSTEM_ERROR","errDescription":"","data":null}`.

Note: the `octoPayoutUUID` from `/init` lives **30 minutes**; after expiry `/payout` errors and the payout must be re-initiated.

### 2.4 GET `/api/payouts/payout_info/{octoPayoutUUID}` — status check

Headers: Bearer. Path param `octoPayoutUUID`. Safe to poll at any stage.

Success `data`: `shopTransactionId`, `octoPayoutUUID`, `status`, `totalAmount`, `currency`, `cardType`, `maskedPan`, `cardCountry`, `payoutTime` (`dd.MM.yyyy HH:mm:ss`, may be absent), `description`, `createTime` (`dd.MM.yyyy HH:mm:ss`), `errorCode` (string internal code to give support), `processingReference`.

```json
{"error":0,"errMessage":"","errDescription":"","data":{
 "shopTransactionId":"1588461d-…","octoPayoutUUID":"8e919258-…","status":"FAILED",
 "totalAmount":1000.00,"currency":"UZS","cardType":"humo","maskedPan":"986009******7334",
 "cardCountry":"UZB","payoutTime":"25.03.2026 18:39:55",
 "description":"Local test…","createTime":"25.03.2026 18:29:55",
 "errorCode":"901","processingReference":"002569874830"}}
```
Error (HTTP 400): `{"error":204,"errMessage":"INVALID_UUID","errDescription":"","data":null}`.

## 3. Payout flow (two-stage)

1. Recipient initiates a payout on the merchant side.
2. Merchant `POST /init` → status `INIT`.
3. OCTO BE validates → `CHECKED` (ok) or `FAILED` (validation failed); returns `octoPayoutUUID`.
4. Merchant `POST /payout` with the UUID → `PENDING`; OCTO calls the processing center.
5. Processing returns → `SUCCEEDED` / `FAILED`; if OCTO can't determine the outcome → `UNRESOLVED`.
6. Merchant polls `GET /payout_info/{uuid}` for the final status.

Why two stages: pre-validate, prevent unauthorized payouts, traceable operations.
`UNRESOLVED` = final result temporarily undetermined; OCTO will update to SUCCEEDED/FAILED; if it persists, contact OCTO support.

(Doc also describes a daily 09:00 merchant-balance availability check — an internal OCTO/ABS process, not a merchant-callable API. Out of scope for the client.)

## 4. Transaction statuses

| Status | Meaning |
|---|---|
| INIT | Initiated, not yet validated |
| CHECKED | Validation passed (init success) |
| PENDING | Sent to processing, awaiting response |
| SUCCEEDED | Payout completed |
| FAILED | Payout canceled/failed |
| UNRESOLVED | Final result temporarily undetermined (was `UNKNOWN` before doc v1.4) |

## 5. Error codes

Format: HTTP 400 (+500 for system) with `{error, errMessage, errDescription}`. `errDescription` is populated for Limit Service (600-series) errors.

**100–199 Authentication & access:**
| Code | errMessage | HTTP | Cause |
|---|---|---|---|
| 101 | IP_NOT_ALLOWED | 403 | Merchant IP not whitelisted |
| 102 | BAD_REQUEST | 400 | Invalid request body (JSON won't parse) |
| 103 | TOO_MANY_REQUESTS | 429 | Rate limit exceeded |
| 104 | INVALID_MERCHANT_SECRET | 401 | Wrong merchant secret |
| 105 | MERCHANT_PAYOUTS_DISABLED | 503 | Payouts disabled for this merchant |

**200–299 Data validation:**
| Code | errMessage | HTTP | Cause |
|---|---|---|---|
| 201 | INVALID_AMOUNT | 400 | Amount ≤ 0 or bad format |
| 202 | INVALID_CARD_DATA | 400 | Invalid card data (PAN fails) |
| 203 | INVALID_EXP | 400 | Invalid/expired card expiry |
| 204 | INVALID_UUID | 400 | Invalid UUID format |
| 206 | INVALID_PAYOUT_STATUS | 400 | Payout in wrong status for the operation |
| 207 | INVALID_PAYOUT_METHOD | 400 | Unsupported card type (not HUMO/UZCARD) |
| 208 | INVALID_CURRENCY_FORMAT | 400 | Currency not ISO 4217 |
| 209 | INVALID_NATIONALITY_FORMAT | 400 | Bad nationality format |
| 210 | DETAIL_SENDER_DATA_REQUIRED | 400 | detailSenderData required (>36 BRV uzcard / >50 BRV humo) |
| 211 | MERCHANT_CURRENCY_NOT_ALLOWED | 400 | Currency not allowed for merchant |
| 212 | UNSUPPORTED_CURRENCY | 400 | Currency unsupported by system |
| 213 | PAYOUT_NOT_FOUND | 404 | No payout for the given UUID |
| 214 | PAYOUT_TTL_EXPIRED | 400 | Payout TTL expired (timeout) |
| 220 | FIELD_VALIDATION_FAILED | 400 | Field validation error |

**300–399 External validation:**
| Code | errMessage | HTTP | Cause |
|---|---|---|---|
| 301 | EXTERNAL_VALIDATION_FAILED | 400 | External check failed |

**600–699 Limit Service:**
| Code | errMessage | HTTP | Cause |
|---|---|---|---|
| 601 | LIMIT_VALIDATION_FAILED | 400 | Payout limit exceeded (see errDescription) |

**900–999 System:**
| Code | errMessage | HTTP | Cause |
|---|---|---|---|
| 900 | SYSTEM_ERROR | 500 | Unexpected internal error |

## 6. docType reference

PASSPORT (паспорт), DRIV_LIC (driver's licence), INS_POL (insurance policy), ID_CARD (ID card / national passport).

## 7. BRV thresholds (volatile — confirm current value with OCTO)

`detailSenderData` becomes mandatory when amount > 36 BRV (uzcard) or > 50 BRV (humo). Per doc: from 1 Aug 2025, 1 BRV = 412 000 sum (= 41 200 000 tiyin). The BRV value changes over time, so the library does NOT hard-code it — it relies on the server's `210 DETAIL_SENDER_DATA_REQUIRED`.

## 8. Date/number formats

- Card expiry `exp`: **YYMM** (e.g. `2808`).
- `recipientBirthDate`, `detailSenderData.docExpires`, `detailSenderData.birthDate`: **`dd.MM.yyyy`**.
- `payoutTime`, `createTime`: **`dd.MM.yyyy HH:mm:ss`**.
- `expires_at` (login): **`yyyy-MM-dd HH:mm:ss`**.
- `totalAmount`: number in sum.

## 9. Open questions / notes

- Actual `base_url` / `base_checkout_url` hosts not in the PDF — must be confirmed with OCTO; library defaults both to `https://secure.octo.uz` and makes them configurable.
- `recipientPinfl` / `recipientBirthDate` appear in the request example but their required-flags are not in the field table; treated as optional (server validates).
- Min/max payout amounts are marked `[УКАЖИТЕ]` (TBD) in the PDF — not enforced client-side.
- `payout_info.errorCode` is a string internal code distinct from the envelope `error` int; surfaced raw for support.
- No payout webhook/notification exists — final status is obtained by polling `/payout_info`.
