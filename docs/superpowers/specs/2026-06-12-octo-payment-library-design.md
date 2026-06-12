# OCTO Payment Library — Design Spec

Date: 2026-06-12
Status: approved by user (brainstorming Q&A)
API reference: `docs/api/octo-api-spec.md` (merged from 18 pages of https://help.octo.uz/en, fetched 2026-06-12)

## 1. Goal

Maven library for the OCTO payment system (Uzbekistan) that handles all integration internals — HTTP, credentials, JSON quirks, OTP chains, callbacks, signatures — so a developer supplies only business data (order ID, amount, description, customer info) and business logic (what to do when a payment succeeds). Same developer-experience philosophy as the author's `click-integration-spring-boot-starter`.

Deliverables: the library (two modules), beginner-friendly `README.md`, `MEDIUM_POST.md`, Javadoc on all public API.

## 2. Confirmed decisions

| Decision | Value |
|---|---|
| Form | Multi-module Maven: `octo-core` (plain Java) + `octo-spring-boot-starter` |
| Java | 21 minimum |
| groupId | `io.github.davlatov284` |
| Packages | `io.github.davlatov284.octo.*` |
| License | MIT |
| Publishing | Maven Central — GPG sign, `central-publishing-maven-plugin`, sources + javadoc jars (config copied from `~/IdeaProjects/clickIntegration/pom.xml`; config only, not code) |
| Architecture | Layered facade: `OctoClient` + domain APIs (`payments()`, `cards()`, `fiscal()`); high-level one-liners AND full endpoint coverage |
| Version | 0.1.0 initial |

## 3. Module structure

```
octo/                                  io.github.davlatov284:octo-parent (pom)
├── octo-core/                         io.github.davlatov284:octo-core
│   deps: com.fasterxml.jackson.core:jackson-databind, org.slf4j:slf4j-api
│   HTTP: java.net.http.HttpClient (JDK built-in). Zero Spring/framework deps.
└── octo-spring-boot-starter/          io.github.davlatov284:octo-spring-boot-starter
    deps: octo-core, spring-boot-autoconfigure, spring-boot-configuration-processor (optional),
          spring-web + spring-webmvc (for the webhook controller),
          spring-boot-starter-test (test)
```

Parent pom: Spring Boot BOM via `spring-boot-dependencies` import (NOT `spring-boot-starter-parent` as parent — a published multi-module library should own its parent), `maven-compiler-plugin` release 21, publishing plugins in a `release` profile so plain `mvn install` needs no GPG key.

## 4. octo-core

### 4.1 Package layout

```
io.github.davlatov284.octo
├── OctoClient                  entry point; builder: shopId, secret, testMode,
│                               baseUrl (default https://secure.octo.uz),
│                               connectTimeout/requestTimeout, language default,
│                               defaultReturnUrl, defaultNotifyUrl, notificationKey
├── payment/                    PaymentsApi + payment DTOs
├── card/                       CardsApi + card/tokenization DTOs
├── fiscal/                     FiscalApi + fiscal DTOs
├── webhook/                    NotificationParser, SignatureVerifier, callback DTOs,
│                               OctoWebhookProcessor (framework-agnostic dispatch),
│                               OctoPaymentHandler (the business-logic interface)
├── exception/                  OctoException (base, unchecked)
│                               ├── OctoApiException        error != 0 from API
│                               ├── OctoNetworkException    IO / timeout
│                               └── OctoValidationException pre-flight client-side
├── model/                      shared enums + value types
└── internal/                   OctoHttpTransport, JSON mapper config, envelope handling
                                (package-private intent; not part of public API)
```

### 4.2 PaymentsApi (maps to spec §2.1, 2.2, 2.8, 2.9)

| Method | Endpoint | Notes |
|---|---|---|
| `Payment create(CreatePaymentRequest)` | POST /prepare_payment | one-stage default |
| `PaymentStatusInfo status(String shopTransactionId)` | POST /prepare_payment (3-field status variant) | no dedicated endpoint exists |
| `CaptureResult capture(String uuid, BigDecimal finalAmount)` | POST /set_accept accept_status=capture | partial capture auto-refunds difference |
| `CaptureResult cancel(String uuid)` / `cancel(String uuid, BigDecimal finalAmount)` | POST /set_accept accept_status=cancel | optional partial |
| `RefundResult refund(String uuid, BigDecimal amount)` / `refund(String uuid, BigDecimal amount, String shopRefundId)` | POST /refund | shopRefundId auto-UUID when absent |

`CreatePaymentRequest.builder()`: `shopTransactionId` (optional → auto-UUID), `amount(BigDecimal, Currency)`, `description` (required), `twoStage()` / `autoCapture(boolean)`, `user(userId, phone, email)`, `basket(List<BasketItem>)`, `paymentMethods(PaymentMethod...)`, `returnUrl`, `notifyUrl`, `language`, `ttlMinutes`, `test(Boolean)` (overrides client default).

Library auto-fills: `octo_shop_id`, `octo_secret`, `init_time` (now, `yyyy-MM-dd HH:mm:ss`, Asia/Tashkent), `test` from client config, `notify_url`/`return_url`/`language` from client defaults when unset.

`Payment` (response): `uuid()`, `payUrl()`, `status()` (enum), `shopTransactionId()`, `totalSum()`, `refundedSum()`. Parses `data.*` only; ignores deprecated top-level duplicates.

### 4.3 CardsApi (spec §2.3–2.7, 2.10–2.12) — host-to-host (PCI DSS) + tokenization

| Method | Endpoint |
|---|---|
| `PaymentConfirmation payWithCard(String uuid, CardDetails)` | POST /pay/{uuid} |
| `PaymentConfirmation payWithToken(String uuid, String cardToken, PaymentMethod, String email)` | POST /pay/{uuid} (token body) |
| `OtpInfo verificationInfo(String uuid)` | GET /verificationInfo/{uuid} |
| `PaymentConfirmation confirmOtp(long paymentId, long verifyId, String smsKey)` | POST /check_sms_key |
| `OtpInfo resendOtp(String pan, String expiry, long paymentId)` | POST /check_pan |
| `CardBinding bind(BindCardRequest)` | POST /bind_card |
| `CardBinding confirmBindOtp(String paymentUuid, long verifyId, String smsKey)` | POST /bind_card/check_sms_key |
| `void blockToken(String cardToken)` | POST /block_card_token |

`CardDetails`: pan, expiry (`CardExpiry.of(yy, mm)` — serializes YYMM, resolves doc format contradiction), cvc2 (optional), cardHolderName, method, email. `OtpInfo` exposes `secondsLeft()` and `isExpired()` (spec quirk: expiry returns error=0 with secondsLeft=0). API name differences (`paymentId` vs `paymentUUID`, `exp` vs `expDate`) hidden behind these signatures. Visa/MC flows that skip OTP (3DS on `redirectUrl`) documented in Javadoc + README.

### 4.4 FiscalApi (spec §2.13)

`FiscalData receipt(String paymentUuid)` → POST /fiscal-data. Exposes `qrCodeUrl()`, terminal/receipt/fiscalSign fields.

### 4.5 webhook package (framework-agnostic; starter wraps it)

- `NotificationParser.parse(String json)` → sealed interface `OctoCallback` permits:
  - `CaptureCallback` — marker: `accept_status` + `octo_secret` present
  - `TokenCallback` — marker: `card_token` present
  - `StatusNotification` — marker: `status` + `signature` present
- `SignatureVerifier.verify(StatusNotification, String notificationKey)` — sha1 over `unique_key + uuid + status` concatenation, compared case-insensitively to `signature`. Doc leaves exact concatenation underspecified (spec §11.7): implement plain concatenation in that order; verification is OPT-IN (only when notificationKey configured) and failure behavior configurable (reject vs log-warn), defaulting to reject when key is set.
- `OctoWebhookProcessor` — give it raw body + an `OctoPaymentHandler`; it parses, authenticates (echoed secret for CaptureCallback; signature for StatusNotification when key set), optionally re-verifies status via `status()` API (doc-recommended; on by default, off via config), dispatches to handler, and returns `WebhookResponse(statusCode, jsonBody)` for the caller to write. Usable from any framework (servlet, JAX-RS, Ktor…).
- `OctoPaymentHandler` — all methods default:
  - `void onPaymentSucceeded(PaymentEvent)`
  - `void onPaymentCanceled(PaymentEvent)`
  - `void onStatusChanged(PaymentEvent)` (any status; called in addition to specific hooks)
  - `CaptureDecision onCaptureRequired(CaptureEvent)` — default `CaptureDecision.capture()`; MUST be idempotent (OCTO re-sends until answered) — documented prominently
  - `void onCardBound(CardBoundEvent)` / `void onCardBindFailed(CardBoundEvent)`
- `CaptureDecision.capture()` / `.capture(BigDecimal finalAmount)` / `.cancel()`.
- Responses per callback type: CaptureCallback → 200 + `{"accept_status": ..., "final_amount": ...}` from the handler's `CaptureDecision`; TokenCallback → 200 + `{"status": "success"}`; StatusNotification → 200 empty body (merchant response undocumented by OCTO — plain 200 is the safe acknowledgment).
- Handler exceptions: processor catches, logs, returns 500 (OCTO will retry capture callbacks; token callbacks retry 3×).

### 4.6 Error handling

- `OctoApiException`: `errorCode()` int, `error()` → `OctoError` enum (`WRONG_SECRET(2)`, `DATA_FORMAT(1)`, `INTERNAL(4)`, `TOKEN_NOT_FOUND(5)`, `TOKEN_NOT_ACTIVE(6)`, `SMS_RESEND_LIMIT(17)`, `TOKEN_EXISTS(20)`, `WRONG_REFUND_AMOUNT(22)`, `UNKNOWN(-1)`), `errMessage()`, `apiMessageForDevelopers()`. Prefers `errMessage`, falls back to deprecated `errorMessage`.
- `model/DeclineReason` enum: Humo 100–130 + Uzcard 9/10/11/12/15/500/702 processor decline tables (spec §12) with vendor + human description. Utility lookup `DeclineReason.fromCode(CardVendor, int)` — OCTO surfaces these codes inside `errMessage`/processing fields, so this is a developer-facing decoder, not auto-wired into exceptions.
- `OctoNetworkException`: wraps IO/timeout. NO automatic retry on any mutation (double-charge risk) — documented; status() is safe to retry manually.
- `OctoValidationException`: thrown before HTTP for missing required fields, bad expiry format, negative amounts.
- HTTP != 2xx with non-JSON body → `OctoApiException` with `UNKNOWN` and raw body in message (covers the 403 fiscal pre-registration case).

### 4.7 model package

`PaymentStatus`: CREATED, WAIT_USER_ACTION, WAITING_FOR_CAPTURE, SUCCEEDED, CANCELED, FAILED, PENDING, + UNKNOWN(raw) catch-all (statuses.html lists only the first five; `failed`/`pending` appear in set_accept/two-stage docs so they get real constants; spelling variants `waiting_user_action`/`cancelled` normalized; unknown strings map to UNKNOWN preserving raw value, never throws).
`RefundStatus`: SUCCEEDED, FAILED, PENDING, UNKNOWN. `TokenStatus`: ACTIVE, BLOCKED, INIT, FAILED, UNKNOWN.
`PaymentMethod`: BANK_CARD, UZCARD, HUMO. `Currency`: UZS, USD, RUB + `of(String)` passthrough for others. `Language`: EN, UZ, RU.
`BasketItem.builder()`: positionDesc, count, price, spic, packageCode, nds (enum `Vat.NONE/INCLUDED`), inn XOR pinfl (validated).

### 4.8 internal package

`OctoHttpTransport`: java.net.http, JSON in/out, credential injection, envelope unwrap (`error != 0` → OctoApiException), reads `data.*`. Single shared `ObjectMapper` configured: FAIL_ON_UNKNOWN_PROPERTIES off, snake_case where API uses it (per-DTO `@JsonProperty` — API mixes snake_case and camelCase; explicit annotations everywhere, no global naming strategy).

## 5. octo-spring-boot-starter

### 5.1 Properties (`octo.*`, validated at startup — missing shop-id/secret fails fast)

```yaml
octo:
  shop-id: 123                  # required
  secret: ${OCTO_SECRET}        # required
  test: false
  base-url: https://secure.octo.uz
  language: uz
  return-url: https://shop.uz/payment/return
  notify-url: https://shop.uz/api/octo/callback    # auto-filled into create requests
  notification-key:             # unique_key from OCTO team; enables sha1 verification
  verify-status-on-notification: true               # re-check via API before dispatch
  auto-capture: true
  webhook:
    enabled: true
    path: /api/octo/callback
  http:
    connect-timeout: 10s
    request-timeout: 30s
```

### 5.2 Beans

- `OctoAutoConfiguration` (`AutoConfiguration.imports` registration): `OctoClient` (`@ConditionalOnMissingBean`), `OctoWebhookProcessor`, `OctoWebhookController` (`@ConditionalOnProperty octo.webhook.enabled`, `@ConditionalOnWebApplication`).
- `OctoWebhookController`: single POST endpoint at `octo.webhook.path`; reads raw body, delegates to `OctoWebhookProcessor`, writes its `WebhookResponse`. No `OctoPaymentHandler` bean → log WARN at startup, endpoint answers 501.
- Developer writes ONE `@Component implements OctoPaymentHandler`.

## 6. Testing

- **octo-core**: JUnit 5 + WireMock. Contract test per endpoint: exact outbound JSON (credentials injected, init_time format, YYMM expiry), envelope unwrap, error→exception mapping, legacy top-level duplicate tolerance, UNKNOWN enum fallbacks. `SignatureVerifier` + `NotificationParser` unit tests (all 3 payload shapes + ambiguous bodies). `OctoWebhookProcessor` dispatch + idempotence-of-response tests.
- **starter**: `ApplicationContextRunner` autoconfig tests (property binding, conditional beans, fail-fast validation), MockMvc webhook tests: 3 callback types, wrong echoed secret → 403, bad signature → 403, no handler → 501, handler throws → 500.
- CI-friendly: no network, everything against WireMock.

## 7. Documentation deliverables

Languages (user decision 2026-06-12): README bilingual — `README.md` English + `README.uz.md` Uzbek (same content, cross-linked at top); Medium post Uzbek; Javadoc English.

1. `README.md` (root, English) + `README.uz.md` (Uzbek mirror) — Click-README style, beginner-friendly: what OCTO is, both flows diagrammed in words, install (Central coordinates), application.yml table, recipes (hosted one-stage, two-stage capture, refund, status, tokenization, host-to-host with OTP), webhook handler example, error table, FAQ. Language switcher links at top of both files.
2. Javadoc (English) — every public type/method; flow walkthroughs on `PaymentsApi`/`CardsApi` class docs.
3. `MEDIUM_POST.md` (Uzbek) — publishable: hook (O'zbekistonda to'lov integratsiyasi muammolari), what OCTO is, before/after code comparison, walkthrough of a real integration, what the library handles invisibly (table), link to GitHub/Central. Code snippets and identifiers stay English.
4. `docs/api/octo-api-spec.md` (English) — already written (research artifact, kept in repo for maintainers).

## 8. API quirks the library absorbs (from spec §11)

| Quirk | Library behavior |
|---|---|
| Status check = 3-field prepare_payment | separate `status()` method |
| Legacy top-level response duplicates | read `data.*` only |
| `errorMessage` deprecated | prefer `errMessage`, fall back |
| exp format contradictions (YYMM vs MMYY) | `CardExpiry.of(yy, mm)` value type → YYMM (matches all doc examples) |
| `paymentId` vs `paymentUUID` vs `payment_uuid` | hidden behind clean signatures, `@JsonProperty` per DTO |
| OTP expiry = error 0 + secondsLeft 0 | `OtpInfo.isExpired()` |
| `peyedTime` misspelling | mapped to `paidTime()` |
| status spelling variants / undocumented statuses | UNKNOWN(raw) fallback, never throws |
| 3 callback shapes on one URL | sealed-interface parser + auto-discrimination |
| capture callback re-sent until answered | idempotency documented on the hook |
| token callback needs 200 within 3 tries | processor always answers correct shape |
| block_card_token returns top-level `status` | DTO matches |
| sha1 formula underspecified | opt-in verification, configurable failure mode |

## 9. Out of scope (v0.1.0)

- Async/reactive API variants (sync only; java.net.http makes async addable later without breaking)
- Spring WebFlux webhook support (servlet only)
- Retry/idempotency middleware
- Sandbox auto-switching (no sandbox API host is documented; `test: true` flag is the documented mechanism)
- Kotlin DSL

## 10. Open risks

- sha1 signature formula unverified against a real notification (docs ambiguous) — mitigated: opt-in + configurable failure mode + README note to confirm with OCTO support.
- No published test cards/sandbox host — README directs users to OCTO support for test credentials; `test: true` used in examples.
- Two-stage hold expiry contradiction (30 min vs 7/30 days) — README states both readings, recommends confirming capture promptly.
