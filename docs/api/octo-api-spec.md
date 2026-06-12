# OCTO Payment API — Canonical Specification (merged from help.octo.uz/en, fetched 2026-06-12)

## 1) Auth & Base URL

- **API base URL:** `https://secure.octo.uz` (all merchant API calls, `Content-Type: application/json`)
- **Hosted payment page (prod):** `https://pay2.octo.uz` (returned in `octo_pay_url` / `redirectUrl`)
- **Dev/test payment-page hosts seen in doc examples:** `pay-dev.octo.uz`, `dev-pay.octo.uz` (no sandbox API host is documented)
- **Merchant cabinet:** register at `https://merchant.octo.uz/register`, login at `https://merchant.octo.uz/login`. `octo_shop_id` and `octo_secret` are obtained there.
- **Authentication:** body-parameter credentials only — `octo_shop_id` (int/Long) + `octo_secret` (String, UUID-like) inside the JSON request body of `prepare_payment`, `set_accept`, `refund`, `bind_card`, `bind_card/check_sms_key`, `block_card_token`, `fiscal-data`. **No HTTP-header auth, no request signing/HMAC.** Calls must be server-to-server (secret must never be exposed client-side).
- The intermediate calls `pay/{octo_payment_UUID}`, `verificationInfo/{octo_payment_UUID}`, `check_sms_key`, `check_pan` carry **no credentials**; they are authorized implicitly by the `octo_payment_UUID` / `paymentId` / `verifyId` issued in prior steps (failures still surface as `error: 2, "Wrong secret"`).
- Auth failure contract: `{"error": 2, "errMessage": "Wrong secret", "data": null}`.
- Callback authenticity: see §9 (sha1 signature for status notifications; `octo_secret` echo for capture-confirmation callbacks).

Standard response envelope (all endpoints): `error` (int, 0 = success), `errMessage` (string, preferred), `errorMessage` (string, **deprecated** duplicate of errMessage), `data` (object, null on error), `apiMessageForDevelopers` (string, informational). Docs warn that in the future all fields except `error`/`errMessage` will move inside `data` — parsers should read from `data.*`.

---

## 2) Endpoints

### 2.1 POST `/prepare_payment` — create payment

Initiates a payment. One-stage when `auto_capture=true` (default, immediate debit); two-stage when `auto_capture=false` (hold, later capture via `set_accept`). Returns `octo_pay_url` (redirect customer there for the OCTO-hosted flow) and `octo_payment_UUID` (used in all subsequent calls). Same request shape for OCTO-site and partner-site flows.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| octo_shop_id | Long | Yes | Shop's unique ID (Personal Account) |
| octo_secret | String | Yes | Shop's secret key (Personal Account) |
| shop_transaction_id | String | Yes | Unique merchant-side transaction ID (deduplication) |
| auto_capture | Boolean | No | true = one-stage (default); false = two-stage hold |
| test | Boolean | No | true = test payment; omitted/false = real transaction |
| init_time | String | Yes | Creation time, `yyyy-MM-dd HH:mm:ss` |
| user_data | Object | No | Customer info shown on payment page |
| user_data.user_id | String | Yes* | User ID in shop DB (*required if user_data present) |
| user_data.phone | String | Yes* | User phone (*if user_data present) |
| user_data.email | String | Yes* | User email (*if user_data present) |
| total_sum | BigDecimal | Yes | Total payment amount |
| currency | String | Yes | e.g. UZS, USD, RUB |
| description | String | Yes | Product description |
| basket | Array | No | Fiscalization items (see §2.12 for per-item fields) |
| basket[].position_desc | String | Yes* | Item name (Latin letters, digits, spaces, `-._()`); *if basket present |
| basket[].count | BigDecimal | Yes* | Quantity |
| basket[].price | Double | Yes* | Unit price |
| basket[].spic | String | No | IKPU/SPIC classifier code |
| basket[].inn | String | Yes* | Merchant TIN (legal entities) — OR `pinfl` for sole proprietors (fiscal-data page) |
| basket[].pinfl | String | — | PINFL, individual entrepreneurs (alternative to inn) |
| basket[].package_code | String | Yes* | Product/service package code |
| basket[].nds | Int | Yes* | VAT: 0 = no VAT, 1 = VAT included |
| payment_methods | Array | No | `[{"method": "bank_card"|"uzcard"|"humo"}]` |
| return_url | String | No | Absolute URL for post-payment redirect; must identify the payment |
| notify_url | String | Yes | Merchant callback URL for status notifications |
| language | String | No | en, uz, ru |
| ttl | Integer | No | Payment lifetime in minutes (example: 15) |

Response:

| Field | Type | Description |
|---|---|---|
| error | Integer | 0 = success |
| errMessage / errorMessage | String | Error text (errorMessage deprecated) |
| data.shop_transaction_id | String | Merchant transaction ID |
| data.octo_payment_UUID | String | OCTO payment UUID |
| data.status | String | e.g. `created` |
| data.octo_pay_url | String | Hosted payment page URL |
| data.refunded_sum | Double | Refunded amount |
| data.total_sum | Double | Total amount |
| apiMessageForDevelopers | String | Informational |
| *(top level)* shop_transaction_id, octo_payment_UUID, status, octo_pay_url, refunded_sum, total_sum | mixed | Legacy duplicates of `data.*` — transitional, prefer `data.*` |

Example request:
```json
{
  "octo_shop_id": 123,
  "octo_secret": "537da54b-835a-4968-9864-c2ae02c5902e",
  "shop_transaction_id": "0000_0000_0000_0000_0010",
  "auto_capture": true,
  "test": false,
  "init_time": "2024-05-02 09:17:00",
  "user_data": {"user_id": "Johnny Depp", "phone": "998901234567", "email": "octo@mail.com"},
  "total_sum": 1000.0,
  "currency": "UZS",
  "description": "TEST_PAYMENT",
  "basket": [{"position_desc": "Salted or brackish water fish", "count": 1, "price": 100.0,
              "spic": "00305001001000000", "inn": "123456", "package_code": "1425207", "nds": 1}],
  "payment_methods": [{"method": "bank_card"}, {"method": "uzcard"}, {"method": "humo"}],
  "return_url": "https://octo.uz",
  "notify_url": "https://notify-url.uz",
  "language": "uz",
  "ttl": 15
}
```
Example success response:
```json
{
  "error": 0,
  "data": {
    "shop_transaction_id": "c9211e0f-c6ba-4d97-b8be-fb230ef3985b",
    "octo_payment_UUID": "e3f40dc3-4955-412a-853a-2ddd28d3201f",
    "status": "created",
    "octo_pay_url": "https://pay2.octo.uz/pay/e3f40dc3-4955-412a-853a-2ddd28d3201f?language=uz",
    "refunded_sum": 0,
    "total_sum": 1000.0
  },
  "apiMessageForDevelopers": "",
  "shop_transaction_id": "c9211e0f-c6ba-4d97-b8be-fb230ef3985b",
  "octo_payment_UUID": "e3f40dc3-4955-412a-853a-2ddd28d3201f",
  "status": "created",
  "octo_pay_url": "https://pay2.octo.uz/pay/e3f40dc3-4955-412a-853a-2ddd28d3201f?language=uz",
  "refunded_sum": 0,
  "total_sum": 1000.0
}
```
Example error response:
```json
{"error": 2, "errMessage": "Wrong secret", "data": null, "errorMessage": "Wrong secret",
 "apiMessageForDevelopers": "The ErrorMessage field is outdated. Please switch to errMessage for unification of the responses."}
```

### 2.2 POST `/prepare_payment` (status-check variant) — verify transaction status

There is **no dedicated check-status endpoint**. Calling `prepare_payment` with ONLY these three fields returns the current status of an existing transaction instead of creating one.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| octo_shop_id | Integer | Yes | Shop ID |
| octo_secret | String | Yes | Secret key |
| shop_transaction_id | String | Yes | Merchant-side transaction ID |

Response: `error` (int), `data.shop_transaction_id`, `data.octo_payment_UUID`, `data.status`; on error also `errMessage`, deprecated `errorMessage`, optional `apiMessageForDevelopers`.

```json
// request
{"octo_shop_id": 123, "octo_secret": "537da54b-835a-4968-9864-c2ae02c5902e", "shop_transaction_id": "0000_0000_0000_0000_0010"}
// response
{"error": 0, "data": {"shop_transaction_id": "c9211e0f-c6ba-4d97-b8be-fb230ef3985b",
 "octo_payment_UUID": "e3f40dc3-4955-412a-853a-2ddd28d3201f", "status": "created"}}
```

### 2.3 POST `/pay/{octo_payment_UUID}` — payment confirmation with card data (partner-site flow)

Submit raw card data collected on the partner's site (requires PCI DSS). `octo_payment_UUID` from `prepare_payment` goes in the URL path; no credentials in the body.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| pan | String | Yes | Card number |
| exp | String | Yes | 4-digit expiry; example "2602" = YY=26, MM=02 (see §11 on format wording) |
| method | String | Yes | bank_card / uzcard / humo |
| cvc2 | String | Yes | CVC2 (empty string allowed for uzcard/humo) |
| cardHolderName | String | Yes | Name as on card |
| email | String | Yes | Required if `user_data` was sent in prepare_payment |

Response (key fields; full transaction object):

| Field | Type | Description |
|---|---|---|
| error / errMessage | int / string | 0 = success / error text |
| data.id | int | Transaction ID — used as `paymentId` in check_sms_key |
| data.uuid | string | Transaction UUID |
| data.processorKey | string | Processing ID (nullable) |
| data.merchantId / data.merchant | int / object | Merchant ID / info |
| data.merchantTransId | string | Merchant transaction ID |
| data.initialSum / totalSum / splittedSum | decimal | Amounts |
| data.currency | string | e.g. UZS |
| data.convertSum / convertRate / convertCurrency | decimal/string | Conversion data (nullable) |
| data.selectedMethod | string | Selected method (nullable) |
| data.createTime / expireTime / peyedTime / expiredHoldTime / merCreateTime | long | Epoch ms timestamps (`peyedTime` misspelling is verbatim API) |
| data.description | string | Description |
| data.autoCapture / withoutSite / isTest / refundLocked | bool | Flags |
| data.returnUrl | string | Return URL |
| data.redirectUrl | string | OTP/SMS or 3DS page URL, e.g. `https://pay2.octo.uz/uzcard/sms/{uuid}` |
| data.details.cardInfo | object | first6, last4, issuerCountryCode, cardHolder, saveToken |
| data.details.transType | string | e.g. SMS |
| data.hold | object | Hold data (nullable) |
| data.payMethods | array | `[{only, method}]` |
| data.status | string | e.g. created |
| data.basket | object | Basket (nullable) |
| data.user | object | email, phone, user_id |
| data.language | string | uz/ru/en |
| data.tariffId | int | Tariff ID |
| data.riskLevel | int | Risk level (in table, absent from example) |
| data.fee / refundedSum | decimal | Fee / refunded (in example, absent from table) |
| data.bankCode | string | e.g. RB |
| data.cardInputType | string | merchant_site / octo_page |
| data.tag | string | e.g. ticket |
| data.test | bool | Test flag |

Example request:
```json
{"pan": "8600313260861293", "exp": "2602", "method": "uzcard", "cvc2": "",
 "cardHolderName": "CardHolder Name", "email": "client@mail.com"}
```
Example success response (abridged to verbatim structure):
```json
{
  "error": 0, "errMessage": "",
  "data": {
    "id": 5520, "uuid": "04b7f6dd-4693-4afa-96e9-f42790413de7", "processorKey": null,
    "merchantId": 242, "merchant": null, "merchantTransId": "638421f6-dbc0-4875-8ff9-c6ffe3766087",
    "initialSum": 1000.00, "totalSum": 1000.00, "splittedSum": 1000.00, "currency": "UZS",
    "convertSum": null, "convertRate": null, "convertCurrency": null, "selectedMethod": null,
    "createTime": 1732700367802, "expireTime": 1732701267781, "peyedTime": null,
    "expiredHoldTime": null, "merCreateTime": 15420000, "description": "TEST_PAYMENT",
    "autoCapture": true, "withoutSite": false, "isTest": false, "refundLocked": false,
    "returnUrl": "octo.uz",
    "redirectUrl": "https://pay2.octo.uz/uzcard/sms/04b7f6dd-4693-4afa-96e9-f42790413de7",
    "details": {"cardInfo": {"first6": "860031", "last4": "1293", "issuerCountryCode": "UZ",
                "cardHolder": "CardHolder Name", "saveToken": null}, "transType": "SMS"},
    "hold": null,
    "payMethods": [{"only": null, "method": "bank_card"}, {"only": null, "method": "uzcard"}, {"only": null, "method": "humo"}],
    "status": "created", "basket": null,
    "user": {"email": "client@mail.com", "phone": "998901234567", "user_id": "Elbek"},
    "language": "uz", "tariffId": 2, "fee": null, "refundedSum": 0.00, "bankCode": "RB",
    "cardInputType": "merchant_site", "tag": "ticket", "test": false
  }
}
```
Error: `{"error": 2, "errMessage": "Wrong secret", "data": null}`

### 2.4 POST `/pay/{octo_payment_UUID}` — payment confirmation by token

Same endpoint, alternative body using a saved card token instead of card data.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| card_token | string | Yes | Customer's saved card token (issued via tokenization, §5) |
| method | string | Yes | bank_card / uzcard / humo |
| email | string | Yes | Required if `user_data` was provided earlier |

Example request: `{"card_token": "TOKEN", "method": "uzcard", "email": "client@mail.com"}`

Response: identical transaction object to §2.3 (same verbatim example on the page: `status: "created"`, `transType: "SMS"`, `redirectUrl` pointing to the SMS/OTP page). Payer must then complete OTP.

### 2.5 GET `/verificationInfo/{octo_payment_UUID}` — OTP verification info

Path parameter only; no body. Returns the data needed for `check_sms_key`.

Response:

| Field | Type | Description |
|---|---|---|
| error / errMessage | Integer / String | 0 = success / empty |
| data.verifyId | Integer | Verification process ID (needed for check_sms_key) |
| data.phone | String | Masked phone, e.g. `+998** *****33` |
| data.secondsLeft | Integer | Seconds until OTP expiry; **0 = expired** (still returned with error=0) |

```json
{"error": 0, "errMessage": "", "data": {"verifyId": 819, "phone": "+998** *****33", "secondsLeft": 221}}
```

### 2.6 POST `/check_sms_key` — verify OTP (payment flow)

On success the debit (one-stage) or hold (two-stage) is executed and the full final transaction object is returned.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| smsKey | String | Yes | OTP code from SMS |
| paymentId | int | Yes | `data.id` from the pay response |
| verifyId | int | Yes | `data.verifyId` from verificationInfo (example sends it as string "819") |

Response: full transaction object as in §2.3 plus: `data.details.commission` (string, e.g. "2.00"), `data.details.cardType` (e.g. uzcard), `data.fee` (decimal), `data.transferSum` (amount after fee, e.g. 980.0000 of 1000), `data.provCode`, `data.riskLevel`, `data.processingReference`, `data.optionalData`, `data.forConsideration`, `data.auditedAt`, `data.auditorId`, `data.requestProcessingStatus`, `data.requestProcessingTryCount`, `data.currentStep`, `data.tspId`, and `data.fiscalDetails` {fiscalClassifierIds: List<int>, status (success/failure), errorCode, message (e.g. "accepted"), createTime}.

```json
// request
{"smsKey": "317168", "paymentId": 822, "verifyId": "819"}
// response (abridged, verbatim values)
{"error": 0, "errMessage": "", "data": {"id": 5520, "uuid": "04b7f6dd-4693-4afa-96e9-f42790413de7",
 "processorKey": "010967385013", "totalSum": 1000.00, "currency": "UZS", "selectedMethod": "uzcard",
 "peyedTime": 1732700437809, "status": "succeeded",
 "redirectUrl": "https://dev-pay.octo.uz/status/04b7f6dd-4693-4afa-96e9-f42790413de7",
 "details": {"transType": "SMS", "commission": "2.00", "cardType": "uzcard"},
 "fee": 20.0000, "transferSum": 980.0000, "refundedSum": 0.00, "provCode": "uzcard",
 "riskLevel": 0, "bankCode": "RB", "processingReference": "1732700437604_5520",
 "cardInputType": "merchant_site", "tag": "ticket",
 "fiscalDetails": {"fiscalClassifierIds": [18], "status": "success", "errorCode": "0",
                   "message": "accepted", "createTime": "1732700438714"}, "test": false}}
```

### 2.7 POST `/check_pan` — OTP resend

Resends the OTP during the partner-site flow; returns a fresh verifyId and countdown.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| pan | string | Yes | Card number used for the transaction |
| expDate | string | Yes | Expiry, YYMM (e.g. "2601") |
| paymentId | int | Yes | Payment identifier (example shows string placeholder) |

Response: `error`, `errMessage`, `data.verifyId` (int), `data.phone` (masked), `data.secondsLeft` (int).

```json
// success
{"error": 0, "errMessage": "", "data": {"verifyId": 856, "phone": "+998** *****33", "secondsLeft": 120}}
// failure
{"error": 17, "errMessage": "Maximum number of SMS resend attempts", "data": null}
```
Constraint: client may enter a wrong OTP at most 3 times; exceeding cancels the transaction and requires new payment registration.

### 2.8 POST `/set_accept` — capture or cancel a held (two-stage) payment

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| octo_shop_id | int | Yes | Shop ID |
| octo_secret | string | Yes | Secret key |
| octo_payment_UUID | string | Yes | OCTO payment UUID |
| accept_status | string | Yes | `capture` (confirm/debit) or `cancel` (release hold) |
| final_amount | decimal | Yes (capture; cancel page lists it optional for partial cancel) | Final amount; may be less than held amount — difference is automatically refunded |

Response: `error`, `data.shop_transaction_id`, `data.octo_payment_UUID`, `data.status` (e.g. succeeded/failed), `data.octo_pay_url`, `data.transfer_sum` (net after deductions), `data.refunded_sum`, `data.total_sum`, `data.payed_time` (`YYYY-MM-DD HH:MM:SS`), `apiMessageForDevelopers`; error envelope as usual.

```json
// capture request
{"octo_shop_id": 123, "octo_secret": "537da54b-835a-4968-9864-c2ae02c5902e",
 "octo_payment_UUID": "6b6b4477-ab8b-49dc-97eb-638b15b9b3e9", "accept_status": "capture", "final_amount": 10.00}
// success
{"error": 0, "data": {"shop_transaction_id": "6354c573-040a-490f-8d1f-2bb5c89b6d9d",
 "octo_payment_UUID": "6b6b4477-ab8b-49dc-97eb-638b15b9b3e9", "status": "succeeded",
 "octo_pay_url": "https://dev-pay.octo.uz/pay/6b6b4477-ab8b-49dc-97eb-638b15b9b3e9?language=uz",
 "transfer_sum": 980.00, "refunded_sum": 0.00, "total_sum": 1000.00,
 "payed_time": "2024-12-18 16:15:34"}, "apiMessageForDevelopers": ""}
// cancel request (full or partial)
{"octo_shop_id": "{{merchant_id}}", "octo_secret": "6665a780-6715-45ab-83e2-74f012867a26",
 "octo_payment_UUID": "{{octo_payment_UUID}}", "accept_status": "cancel", "final_amount": 700.00}
```

### 2.9 POST `/refund` — full/partial refund

Applies only to payments with status `succeeded`.

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| octo_shop_id | int | Yes | Shop ID |
| octo_secret | string | Yes | Secret key |
| shop_refund_id | string | Yes | Merchant-generated unique refund ID (typically UUID) |
| octo_payment_UUID | string | Yes | Original payment UUID |
| amount | decimal | Yes | Refund amount (rules in §6) |

Response: `error`, `errMessage` (null on success), `data.octo_payment_UUID`, `data.refund_id` (OCTO UUID), `data.refund_time` (`YYYY-MM-DD HH:MM:SS`), `data.status` (succeeded / failed / pending).

```json
// request
{"octo_shop_id": "{{merchant_id}}", "shop_refund_id": "{{$randomUUID}}", "octo_secret": "{{merchant_secret}}",
 "octo_payment_UUID": "{{octo_payment_UUID}}", "amount": 1000.00}
// response
{"error": 0, "errMessage": null, "data": {"octo_payment_UUID": "6b6b4477-ab8b-49dc-97eb-638b15b9b3e9",
 "refund_id": "9ddd6a6c-e8c7-4859-9943-70c5bf7b4405", "refund_time": "2024-12-18 16:59:39", "status": "succeeded"}}
```
Errors: `{"error": 2, "errMessage": "Wrong secret", "data": null}`, `{"error": 22, "errMessage": "Wrong amount to refund.", "data": null}`

### 2.10 POST `/bind_card` — initiate card tokenization

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| octo_shop_id | Integer | Yes | Shop ID |
| octo_secret | String | Yes | Secret key |
| shop_transaction_id | String | Yes | Merchant transaction ID |
| pan | String | Yes | Card number |
| exp | String | Yes | Expiry, YYMM |
| phone | String | Yes | Client phone linked to card |
| cardHolderName | String | Yes | Name as on card |
| cvc2 | String | No | CVV2 |
| method | String | Yes | humo / uzcard / bank_card |
| return_url | String | Yes | Post-payment redirect |
| notify_url | String | No | Payment status notifications |
| bind_notify_url | String | No | Card-binding result callback target |

Response: `error`, `errMessage`, `data.shop_transaction_id`, `data.octo_payment_UUID`, `data.status` (created/succeeded), `data.octo_pay_url`, `data.refunded_sum`, `data.total_sum`.

```json
// success
{"error": 0, "data": {"shop_transaction_id": "123431321323334132333",
 "octo_payment_UUID": "06000144-db56-47b6-9eba-021ad4ff246b", "status": "created",
 "octo_pay_url": "https://pay-dev.octo.uz/uzcard/sms/06000144-db56-47b6-9eba-021ad4ff246b",
 "refunded_sum": 0, "total_sum": 1000}}
// failure
{"error": 20, "errMessage": "Active or pending token already exists", "data": null}
```

### 2.11 POST `/bind_card/check_sms_key` — verify OTP (tokenization flow)

Request:

| Field | Type | Req | Description |
|---|---|---|---|
| octo_shop_id | Integer | Yes | Shop ID |
| octo_secret | String | Yes | Secret key |
| smsKey | String | Yes | OTP code |
| paymentUUID | String | Yes | `octo_payment_UUID` from bind_card (note: name differs from payment flow's `paymentId`) |
| verifyId | Integer | Yes | From verificationInfo |

Response: `error`, `data.shop_transaction_id`, `data.octo_payment_UUID`, `data.status` (succeeded), `data.octo_pay_url`, `data.processor_key`, `data.processing_reference`, `data.transfer_sum`, `data.refunded_sum`, `data.total_sum`, `data.payed_time` (`YYYY-MM-DD HH:mm:ss`), `data.first6`, `data.last4`.

```json
// request
{"octo_shop_id": "{{merchant_id}}", "octo_secret": "{{merchant_secret}}", "smsKey": "61135",
 "paymentUUID": "{{bind_octo_payment_UUID}}", "verifyId": "{{bind_verifyId}}"}
// response
{"error": 0, "data": {"shop_transaction_id": "123431321323334132333",
 "octo_payment_UUID": "06000144-db56-47b6-9eba-021ad4ff246b", "status": "succeeded",
 "octo_pay_url": "https://pay-dev.octo.uz/status/06000144-db56-47b6-9eba-021ad4ff246b",
 "processor_key": "023205044087", "processing_reference": "1735210612392_71229",
 "transfer_sum": 980.0000, "refunded_sum": 1000.00, "total_sum": 1000.00,
 "payed_time": "2024-12-26 15:56:52", "first6": "860050", "last4": "2744"}}
```

### 2.12 POST `/block_card_token` — block (revoke) a token

Request: `octo_shop_id` (Integer, Yes), `octo_secret` (String, Yes), `card_token` (String, Yes).
Response: `error`, `errMessage` (null on success), **top-level** `status` (e.g. "blocked" — not nested under `data`, unlike other endpoints).

```json
// request
{"octo_shop_id": 242, "octo_secret": "1d45df74-bb95-47cf-a616-8d6dcee2e10d", "card_token": "sdf9g87sd6f9g876sdf9g876sdf98g"}
// response
{"error": 0, "errMessage": null, "status": "blocked"}
```

### 2.13 POST `/fiscal-data` — retrieve fiscal (OFD) receipt data

Request: `octo_shop_id` (Integer, Yes), `octo_secret` (String, Yes), `payment_uuid` (String, Yes — note snake_case differs from `octo_payment_UUID` elsewhere).

Response: `error`, `errMessage`, `data.phone`, `data.code` (Integer), `data.message` (e.g. "accepted"), `data.terminalID`, `data.receiptId` (Integer), `data.dateTime` (`YYYYMMDDHHMMSS`), `data.fiscalSign`, `data.qrCodeURL` (format `https://ofd.soliq.uz/epi?t=<terminalID>&r=<receiptId>&c=<dateTime>&s=<fiscalSign>`).

```json
// request
{"octo_shop_id": 10000, "octo_secret": "2d45df74-bb95-47cf-a616-8d6dcee2e10d", "payment_uuid": "1145df74-bb95-47cf-a616-8d6dcee2e222"}
// response
{"error": 0, "errMessage": "", "data": {"phone": "998781290011", "code": 0, "message": "accepted",
 "terminalID": "EZ000000000102", "receiptId": 2121, "dateTime": "20220929013159", "fiscalSign": "420808230750",
 "qrCodeURL": "https://ofd.soliq.uz/epi?t=EZ000000000102&r=2121&c=20220929013159&s=420808230750"}}
```
Fiscal rules: merchants must pre-register spic/package_code combinations in the OCTO database (via banking manager); unregistered combos cause a 403 error. Merchants selling a single product/service type are exempt from sending `basket`. Legal entities use `inn`; individual entrepreneurs use `pinfl`.

---

## 3) Payment Flows

### 3.1 Via OCTO site (hosted page; no PCI DSS required)

**One-stage** (`auto_capture=true`, default):
1. Customer checks out → merchant server calls POST `/prepare_payment`.
2. Merchant redirects customer to `data.octo_pay_url` (pay2.octo.uz).
3. Customer selects method and enters card data on the OCTO page; processing center sends OTP (Humo/Uzcard SMS, or Visa/MC OTP/3DS handled by the card network's processing center). Uzcard: 3 wrong OTP entries cancel the transaction.
4. Funds debited immediately; OCTO notifies merchant at `notify_url`; customer redirected to `return_url`.

**Two-stage** (`auto_capture=false`):
1–3. Same as above, but after OTP the funds are **held** (status `waiting_for_capture`).
4. Merchant finalizes via either (a) POST `/set_accept` with `accept_status=capture|cancel` + `final_amount`, or (b) replying to OCTO's capture-confirmation callback (§4.2). Confirmed amount may equal or be less than the held amount; partial capture auto-refunds the difference.
5. Timing: per the two-stage pages, unconfirmed holds auto-cancel after **30 minutes** (but see contradiction in §11 with cancel.html's 7/30-day limits).

### 3.2 Via partner site (host-to-host; PCI DSS required)

**One-stage** (`auto_capture=true`):
1. POST `/prepare_payment` → `octo_payment_UUID` (status created).
2. Customer enters card data on the **partner's** page.
3. POST `/pay/{octo_payment_UUID}` with pan/exp/method/cvc2/cardHolderName/email → response with `data.id` (paymentId) and `redirectUrl`.
4. Humo/Uzcard: GET `/verificationInfo/{octo_payment_UUID}` → verifyId, masked phone, secondsLeft; processing center sends OTP SMS; customer enters OTP on partner page; POST `/check_sms_key` {smsKey, paymentId, verifyId} → debit executed, status `succeeded`, response includes fee/transferSum/fiscalDetails. OTP resend via POST `/check_pan`.
   Visa/MC: `redirectUrl` is the card network's OTP/3DS form; customer confirms with the processing center directly — partner does NOT call check_sms_key.
5. OCTO notifies `notify_url`; customer redirected to `return_url`.

**Two-stage** (`auto_capture=false`): same steps 1–4 but check_sms_key results in a **hold**; then capture/cancel via `/set_accept` or the capture-confirmation callback, as in §3.1. Partial capture supported; difference auto-refunded.

---

## 4) Notifications / Callbacks

### 4.1 Status-change notification (OCTO → merchant `notify_url`)

Sent (HTTP method not explicitly documented; POST implied) to the URL given in `notify_url` of prepare_payment; the URL must also be specified in the shop's Personal Account. Only payments created via the API receive notifications.

Payload:

| Field | Type | Req | Description |
|---|---|---|---|
| shop_transaction_id | String | Yes | Merchant transaction ID |
| octo_payment_UUID | String | Yes | OCTO payment UUID |
| status | String | Yes | Payment status (succeeded, canceled, …) |
| signature | String | Yes | Verified via sha1(unique_key, uuid, status) — see §9 |
| hash_key | String | Yes | Same verification formula |
| total_sum | Decimal | No | Total amount |
| transfer_sum | Decimal | No | Amount credited after commission |
| refunded_sum | Decimal | No | Refunded amount |
| card_country | String | No | Issuer country (e.g. UZ) |
| maskedPan | String | No | e.g. `427831** **** 3011` |
| rrn | String | No | Processing-system transaction ID |
| riskLevel | Integer | No | 0–5 |
| payed_time | String | No | `YYYY-MM-DD HH:MM:SS` |
| card_type | String | No | e.g. internationalVisa |
| currency | String | Yes | UZS, USD |
| card_vendor | String | Yes | Mastercard, Uzcard, Humo, UnionPay (example also shows Visa) |
| is_physical_card | Boolean | No | true = physical, false = virtual |

Example payload:
```json
{"shop_transaction_id": "7339d5be-871b-45d8-ab07-dbbd51364c2f",
 "octo_payment_UUID": "4556a13e-f763-4b91-9387-92395fd51ccf", "status": "succeeded",
 "signature": "64F35398F22FE63FE780583F8BEEDE170094CE5D", "hash_key": "e27d3f79-3189-44e9-8a66-566a141025df",
 "total_sum": 1, "transfer_sum": 0.97, "refunded_sum": 0, "card_country": "UZ",
 "maskedPan": "427831** **** 3011", "rrn": "436456776123", "riskLevel": 0,
 "payed_time": "2024-12-25 15:25:14", "card_type": "internationalVisa", "currency": "UZS", "card_vendor": "Visa"}
```
**Required merchant response: not documented** (no HTTP code/body, retry, or timeout behavior is specified on the notifications page). Recommendation from docs: re-verify status via the authenticated status-check call (§2.2) before acting on a notification.

### 4.2 Capture-confirmation callback (two-stage; OCTO → merchant `notify_url`)

When a transaction is `waiting_for_capture`, OCTO POSTs to `notify_url` and the merchant's HTTP **response body** decides the outcome. OCTO keeps re-sending until it receives a capture/cancel response (or a waiting_user_action status) — handlers must be idempotent. The payload includes the merchant's `octo_secret` for authentication (OCTO does not store secrets in plain text and does not sign notifications with them).

Inbound payload: `octo_secret` (String), `octo_payment_UUID` (String), `accept_status` (capture|cancel), `final_amount` (Decimal, optional).
Required merchant response body: `accept_status` (capture|cancel, required), `final_amount` (Decimal, optional — enables partial capture).

```json
// OCTO -> merchant
{"octo_secret": "***", "octo_payment_UUID": "0800a75f-1f50-4da8-9225-ae43028cbad1", "accept_status": "capture", "final_amount": 437278.66}
// merchant reply
{"accept_status": "capture", "final_amount": 1000.00}
```

### 4.3 Tokenization callback (OCTO → partner `bind_notify_url`)

POST with the final binding result, including the card token.

Payload: `shop_transaction_id`, `pan`, `exp` (YYMM), `cardHolderName`, `card_token`, `status` (active|failed) — all required.
Required partner response: **HTTP 200** with `{"status": "success", "message": "..."}`. On non-200 (e.g. 400+ with `{"status": "error", ...}`), OCTO retries up to **3 times**; after 3 failures the token is invalidated/canceled.

```json
{"shop_transaction_id": "d87f4hd8d76f4h58d", "pan": "4276380012341025", "exp": "2006",
 "cardHolderName": "BOB MARLEY", "card_token": "sdf9g87sd6f9g876sdf9g876sdf98g", "status": "active"}
```

---

## 5) Tokenization Flow

A token replaces real card data (number, expiry, CVV) for payments. A small test charge (e.g. 1000) is taken during binding and automatically refunded (see transfer_sum/refunded_sum in §2.11 example).

**Humo/Uzcard (`method=uzcard|humo`):**
1. POST `/bind_card` → `octo_payment_UUID`, status `created`.
2. GET `/verificationInfo/{octo_payment_UUID}` → `verifyId`, masked phone, `secondsLeft`.
3. Processor sends OTP SMS to the client; client gives OTP to partner.
4. POST `/bind_card/check_sms_key` {octo_shop_id, octo_secret, smsKey, paymentUUID, verifyId} → status `succeeded`.
5. OCTO refunds the test charge, then POSTs the token to `bind_notify_url` (§4.3); partner must reply HTTP 200.

**Visa/MasterCard (`method=bank_card`):** bind_card triggers verification + a test transaction; client completes OTP/3DS on the card network's hosted form (`octo_pay_url`) — partner does NOT call verificationInfo/check_sms_key; test charge refunded; token delivered via the §4.3 callback.

**Using the token:** POST `/pay/{octo_payment_UUID}` with `card_token` (§2.4), then OTP flow as usual.
**Revoking:** POST `/block_card_token` (§2.12).
**Token statuses:** active (usable), blocked, init (authorization in progress), failed.
No token lifetime/expiry policy is documented.

---

## 6) Refund / Cancel Flows

**Refund** (completed payments only — original status must be `succeeded`): POST `/refund` (§2.9).
- Partial refunds supported; one-time and cumulative refunds must not exceed the original transaction amount.
- Minimum refund: 1 USD (or UZS equivalent). Maximum: 10 million sum per transaction; no limit on the number of transactions.
- Refund result statuses: succeeded / failed / pending.

**Cancel** (hold-type / two-stage transactions only):
- Manual: POST `/set_accept` with `accept_status: "cancel"`; partial cancellation via `final_amount` (the final amount to keep/settle).
- Automatic expiry of unconfirmed holds (per cancel.html): Humo/Uzcard up to **30 days** (extendable via Personal Account); Visa/MasterCard up to **7 days** (not extendable). (Two-stage pages instead state a 30-minute auto-cancel — see §11.)
- Refunds and hold-cancellations are distinct operations.

---

## 7) Status Enums

**Transaction status** (canonical list from statuses.html — exactly 5 values; failed/expired/refunded explicitly absent there):

| Status | Meaning |
|---|---|
| created | Payment created |
| wait_user_action | Waiting for user action (entering OTP code) |
| waiting_for_capture | Authorized/held; awaiting merchant confirmation (two-stage) |
| succeeded | Payment completed successfully |
| canceled | Payment canceled |

(Other pages additionally mention `failed` and `pending` in set_accept/flow context, and spell the OTP state `waiting_user_action` — see §11.)

**Refund status:** succeeded / failed / pending.
**Token status:** active / blocked / init / failed.
**accept_status:** capture / cancel.
**Payment method:** bank_card (Visa/MC) / uzcard / humo.
**currency:** UZS, USD, RUB documented (non-exhaustive, "etc."); notification page lists UZS, USD.
**language:** en / uz / ru.
**nds:** 0 (no VAT) / 1 (VAT included).
**cardInputType:** merchant_site / octo_page.
**transType:** SMS (only documented value).
**card_vendor (callbacks):** Mastercard, Uzcard, Humo, UnionPay (+Visa in example).
**riskLevel:** 0–5.
**fiscalDetails.status:** success / failure.

---

## 8) Error Codes

Aggregated from all pages (no single complete table was in scope; `/en/error-codes.html` exists in the site map but was not extracted):

| Code | Meaning | Source |
|---|---|---|
| 0 | No errors / success | all pages |
| 1 | Data format error (tokenization); also seen as generic error with "wrong secret" on fiscal-data | tokenization, fiscal-data |
| 2 | Authorization error / "Wrong secret" | all pages |
| 4 | Internal service error | tokenization |
| 5 | Token not found | tokenization |
| 6 | Token not in active status | tokenization |
| 17 | Maximum number of SMS resend attempts | otp-resend |
| 20 | Active or pending token already exists | tokenization |
| 22 | Wrong amount to refund | refunds |
| HTTP 403 | Basket references fiscal data (spic/package_code) not pre-registered in OCTO | fiscal-data |

General failure contract: non-zero `error`, `errMessage` populated (`errorMessage` deprecated duplicate), `data: null`, optional `apiMessageForDevelopers`.

---

## 9) Signature / Hash Algorithms

- **API requests:** none. No signing/HMAC anywhere — auth is `octo_shop_id` + `octo_secret` in the JSON body.
- **Status notifications (§4.1):** merchant verifies `signature` and `hash_key` by computing **`sha1(unique_key, uuid, status)`** where `unique_key` is provided by the OCTO technical team, `uuid` is the payment identifier (e.g. octo_payment_UUID), and `status` is the payment status (succeeded, canceled, etc.). The notation implies concatenation of the three values, but exact order/separator is not spelled out (see §11). Example signature is uppercase hex: `64F35398F22FE63FE780583F8BEEDE170094CE5D`.
- **Capture-confirmation callbacks (§4.2):** authenticated by OCTO echoing the merchant's `octo_secret` in the payload; merchant compares it. OCTO states it does not store merchant secrets in plain text and does not use them to sign notifications, and recommends re-verifying status via an authenticated status request before acting.

---

## 10) Test Environment / Cards

- **Test mode:** pass `"test": true` in `prepare_payment` (and the `test`/`isTest` flags echo in responses). If omitted, a real transaction is created.
- **No sandbox API base URL and no test card numbers are published** on any extracted page. The PANs appearing in examples (`8600313260861293` exp 2602 uzcard; `4276380012341025` in the tokenization callback) are illustration only.
- Dev payment-page hosts leak through doc examples: `pay-dev.octo.uz` (bind_card), `dev-pay.octo.uz` (set_accept, check_sms_key) vs production `pay2.octo.uz` — implying a dev environment exists but it is undocumented.

---

## 11) Open Questions / Contradictions Between Pages

1. **`exp` format:** payment-confirm-pay says "YYYY format (year/month)" (internally inconsistent wording); examples ("2602", "2601", "2006") and bind_card/check_pan say **YYMM**; the partner-web two-stage page says **MMYY**. Best reading: 4-digit **YYMM** (example 2602 = year 26, month 02) — the more detailed pages and all examples support YYMM.
2. **Hold auto-cancel timing:** cancel.html says unconfirmed holds expire after up to 30 days (Humo/Uzcard, extendable) / 7 days (Visa/MC, fixed); both two-stage pages say unconfirmed amounts auto-cancel after **30 minutes**. Unresolved — possibly 30 min is the capture-confirmation window and 7/30 days the processor hold limit, but the docs don't reconcile them.
3. **Status enum mismatch:** statuses.html (canonical) lists exactly 5 statuses incl. `wait_user_action` and has no `failed`/`pending`; two-stage pages use `waiting_user_action` (different spelling) and mention `failed` and `pending`. Refund responses use `pending`/`failed` as refund (not transaction) statuses.
4. **set_accept `final_amount`:** required per payment-via-web/two-stage (more detailed) for capture; cancel.html marks it optional ("if partial cancellation is required"). Treat as required for capture, optional for cancel.
5. **set_accept response:** cancel.html documents no response at all; two-stage pages document a full response — prefer the two-stage documentation.
6. **Notification acknowledgment:** the notifications page does not document the HTTP method (POST implied), Content-Type, expected merchant response code/body, or retry/timeout behavior for status notifications (the tokenization callback, by contrast, explicitly requires HTTP 200 and retries 3x; the capture callback retries indefinitely).
7. **sha1 formula ambiguity:** `sha1(unique_key, uuid, status)` — concatenation order/separator unspecified; `unique_key` must be requested from the OCTO technical team and how `signature` differs from `hash_key` (the example hash_key looks like a UUID, not a SHA1) is unexplained.
8. **`/pay`, `/verificationInfo`, `/check_sms_key`, `/check_pan` auth:** no credentials documented; the "Wrong secret" (error 2) failure examples imply server-side validation tied to the secret used at prepare_payment, but the mechanism is unstated.
9. **Field-name inconsistencies (verbatim API, keep as-is in clients):** misspelled `peyedTime`; `paymentId` (payment check_sms_key) vs `paymentUUID` (bind_card check_sms_key); `payment_uuid` (fiscal-data) vs `octo_payment_UUID` (elsewhere); `expDate` (check_pan) vs `exp` (pay/bind_card); block_card_token returns `status` at top level while everything else nests under `data`.
10. **Type vs example mismatches:** `verifyId`/`paymentId` typed int but sent as strings in examples; `octo_shop_id` typed Integer but string placeholder in some examples; pay response has `riskLevel` in the table but not the example, and `fee`/`refundedSum`/`basket`/`test` in the example but not the table.
11. **Legacy response duplication:** prepare_payment success duplicates all `data.*` fields at top level; docs state this will be removed — read from `data.*`.
12. **`verificationInfo` expiry signaling:** OTP expiry returns `error=0` with `secondsLeft=0`, not an error code — clients must check `secondsLeft`.
13. **error code 2 wording:** "Wrong secret" (payments/refunds) vs "Authorization error" (tokenization list) — same code, presumed same meaning.
14. **error code 1:** "Data format error" in the tokenization list, but fiscal-data shows `error=1` with errMessage "wrong secret" — inconsistent.
15. **Unfetched pages:** `/en/error-codes.html` (full error table, exists in the site hash map but not in the sidebar) and the `*/methods/*.html` pages (prepare-payment, pay, check-sms-key, set-accept, callback, verification-info) were discovered but not extracted; they may add or correct details. statuses.html's full list and any additional statuses (e.g. failed/expired) should be re-checked against error-codes/methods pages.
16. **check_sms vs check_sms_key:** tokenization flow prose mentions `/bind_card/check_sms`, but the documented endpoint is `/bind_card/check_sms_key` — use the latter.
17. **Refund limits currency mixing:** minimum stated in USD ("1 USD or equivalent in UZS"), maximum in sum ("10 million sum per transaction"); the `amount` field's currency is not explicitly stated (presumably the payment currency).
18. **card_vendor enum:** parameter table lists Mastercard/Uzcard/Humo/UnionPay but the example shows "Visa" — table is incomplete.
19. **Dual-purpose notify_url:** the same merchant URL receives both status notifications (§4.1) and two-stage capture-confirmation callbacks (§4.2) with different payload shapes and different expected responses; merchants must discriminate by payload fields (e.g. presence of `accept_status`).

---

## 12) Processor Error Codes (from /en/error-codes.html)

### Humo decline codes
| Code | Message |
|---|---|
| 100 | Decline: General, no comments |
| 101 | Decline: Expired card |
| 102 | Decline: Suspected fraud |
| 103 | Decline: Card acceptor contact acquirer |
| 104 | Decline: Restricted card |
| 105 | Decline: Card acceptor call acquirer security department |
| 106 | Decline: Allowable PIN tries exceeded |
| 107 | Decline: Refer to card issuer |
| 108 | Decline: Refer to card issuer special conditions |
| 109 | Decline: Invalid merchant |
| 110 | Decline: Invalid amount |
| 111 | Decline: Invalid card number |
| 112 | Decline: PIN data required |
| 113 | Decline: Unacceptable fee |
| 114 | Decline: No account of type requested |
| 115 | Decline: Requested function not supported |
| 116 | Decline: Not sufficient funds |
| 117 | Decline: Incorrect PIN |
| 118 | Decline: No card record |
| 119 | Decline: Transaction not permitted to cardholder |
| 120 | Decline: Transaction not permitted to terminal |
| 121 | Decline: Exceeds withdrawal amount limit |
| 122 | Decline: Security violation |
| 123 | Decline: Exceeds withdrawal frequency limit |
| 124 | Decline: Violation of law |
| 125 | Decline: Card not effective |
| 126 | Decline: Invalid PIN block |
| 127 | Decline: PIN length error |
| 128 | Decline: PIN key sync error |
| 129 | Decline: Suspected counterfeit card |
| 130 | Decline: By cardholder wish |

### Uzcard error codes
| Code | Message |
|---|---|
| 9 | Wrong pan |
| 10 | Wrong card expired date |
| 11 | Uzcard unavailable |
| 12 | Uzcard card not found / Card expired |
| 702 | Unired card not allowed |
| 15 | Card is blocked |
| 500 | Verification record not found |
