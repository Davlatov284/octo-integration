[🇬🇧 English](README.md) | [🇺🇿 O'zbekcha](README.uz.md)

# OCTO Integration for Java & Spring Boot

A ready-to-use Java library for integrating the [OCTO](https://octo.uz) payment system into your application.

You **do not** need to understand the raw OCTO API. Add the dependency, put your credentials in one place, implement one interface, and write your business logic. The library handles all the HTTP communication, credential injection, the OCTO response envelope, the three different webhook shapes, signature checks, status re-verification, and the dozens of small API quirks (mixed snake_case/camelCase fields, the `peyedTime` misspelling, YYMM card expiry, UUID minting, init_time in Tashkent time) for you.

It comes in two flavours:

- **`octo-core`** — a framework-agnostic client for any Java 21 application.
- **`octo-spring-boot-starter`** — auto-configuration plus a ready-made webhook endpoint for Spring Boot 3.

---

## What is OCTO?

[OCTO](https://octo.uz) is a payment provider in Uzbekistan. It accepts local cards (**Uzcard**, **Humo**) and international cards (**Visa**, **MasterCard**). There are two ways to take money with it:

**1. Hosted payment page (recommended).** You create a payment, OCTO gives you a URL, and you redirect the customer there. The customer types their card data on **OCTO's** page, so your server never touches a raw card number — **you do not need PCI DSS certification**.

```
1. Customer clicks "Pay" in your app.
2. Your server calls octo.payments().create(...) → gets a pay URL + a payment UUID.
3. You redirect the customer to that URL.
4. The customer pays on OCTO's secure page.
5. OCTO calls your webhook ("notify_url") to tell you "succeeded" or "canceled".
6. Your server marks the order paid (or not).
```

**2. Host-to-host (partner-site) flow.** You collect the card number on your own page and send it to OCTO yourself. This requires **PCI DSS certification** and the OTP/3-D Secure chain (see the recipe below). Most merchants should use the hosted page instead.

OCTO also supports two timing models, set per payment:

- **One-stage** (`auto_capture = true`, the default) — the money is debited immediately.
- **Two-stage** (`auto_capture = false`) — the money is *held* first (status `waiting_for_capture`), and you later **capture** it (take it) or **cancel** it (release it). Useful when you can only confirm an order after the customer pays — e.g. you need to check stock.

---

## Modules

| Module | Use it when | Needs |
|---|---|---|
| `octo-core` | Any Java 21+ project (plain Java, Quarkus, Micronaut, Android backend, …). You wire the webhook into your own web layer. | Java 21, Jackson, slf4j |
| `octo-spring-boot-starter` | A Spring Boot 3 app. You get an auto-configured `OctoClient`, an `OctoWebhookProcessor`, and a webhook controller — just implement one interface. | Spring Boot 3.4+ |

The starter depends on the core, so a Spring Boot project only needs the starter.

---

## Installation

Both artifacts are published to Maven Central under the group `io.github.davlatov284`, version `0.1.0`.

### Maven

**Spring Boot project** — add the starter:

```xml
<dependency>
    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

**Plain Java project** — add the core only:

```xml
<dependency>
    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-core</artifactId>
    <version>0.1.0</version>
</dependency>
```

### Gradle

```groovy
// Spring Boot
implementation 'io.github.davlatov284:octo-spring-boot-starter:0.1.0'

// or plain Java
implementation 'io.github.davlatov284:octo-core:0.1.0'
```

Requires **Java 21** or newer.

---

## Quick start (Spring Boot)

### 1. Configure credentials in `application.yml`

When you register as an OCTO merchant you get a **shop ID** and a **secret key**. Put them in your config:

```yaml
octo:
  shop-id: 12345
  secret: ${OCTO_SECRET}          # keep the secret out of source control
  test: true                       # create test transactions while developing
  notify-url: https://shop.uz/api/octo/callback   # where OCTO sends webhooks
  return-url: https://shop.uz/payment/done         # where the customer lands after paying
```

`notify-url` is **required** to create a payment (OCTO mandates it) — set it here once and every payment reuses it. The starter also registers a webhook endpoint at `/api/octo/callback` for you; point your `notify-url` at it.

### 2. Create a payment in a service

```java
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.payment.CreatePaymentRequest;
import io.github.davlatov284.octo.payment.Payment;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;

@Service
public class CheckoutService {

    private final OctoClient octo;   // auto-configured bean

    public CheckoutService(OctoClient octo) {
        this.octo = octo;
    }

    public String startPayment(String orderId) {
        Payment payment = octo.payments().create(CreatePaymentRequest.builder()
                .shopTransactionId(orderId)            // your order id = the dedup/recovery key
                .amount(new BigDecimal("50000"), Currency.UZS)
                .description("Order #" + orderId)
                .build());

        // Persist payment.uuid() — you need it for capture, refund and fiscal lookups.
        return payment.payUrl();                       // redirect the customer here
    }
}
```

A controller then just redirects:

```java
@GetMapping("/pay/{orderId}")
public String pay(@PathVariable String orderId) {
    return "redirect:" + checkoutService.startPayment(orderId);
}
```

### 3. Receive the result — implement `OctoPaymentHandler`

Create **one** `@Component` that implements `OctoPaymentHandler`. The starter discovers it automatically and routes every webhook to it. All methods have defaults, so override only what you need:

```java
import io.github.davlatov284.octo.webhook.*;
import org.springframework.stereotype.Component;

@Component
public class MyOctoHandler implements OctoPaymentHandler {

    @Override
    public void onPaymentSucceeded(PaymentEvent event) {
        orders.markPaid(event.shopTransactionId());
        // Idempotent! OCTO may deliver this more than once.
    }

    @Override
    public void onPaymentCanceled(PaymentEvent event) {
        orders.markCanceled(event.shopTransactionId());
    }

    // Only needed if you use two-stage payments:
    @Override
    public CaptureDecision onCaptureRequired(CaptureEvent event) {
        return inventory.hasStock(event.paymentUuid())
                ? CaptureDecision.capture()    // take the money
                : CaptureDecision.cancel();    // release the hold
    }
}
```

That's it. No controller, no signature code, no JSON parsing.

---

## Quick start (plain Java)

Without Spring you build the client yourself and feed raw webhook bodies into the processor from whatever web framework you use.

```java
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.payment.CreatePaymentRequest;
import io.github.davlatov284.octo.payment.Payment;
import io.github.davlatov284.octo.webhook.*;
import java.math.BigDecimal;

OctoClient octo = OctoClient.builder()
        .shopId(12345L)
        .secret(System.getenv("OCTO_SECRET"))
        .testMode(true)
        .defaultNotifyUrl("https://shop.uz/octo/callback")
        .build();

// Create a payment
Payment payment = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("50000"), Currency.UZS)
        .description("Order #42")
        .build());
String redirectTo = payment.payUrl();

// Build one processor and reuse it for every incoming webhook
OctoWebhookProcessor processor = octo.webhookProcessor(new OctoPaymentHandler() {
    @Override
    public void onPaymentSucceeded(PaymentEvent event) {
        // mark order paid
    }
});

// In your HTTP handler (any framework): read the raw request body, then:
WebhookResponse response = processor.process(rawBody);
// Write response.status() and response.body() back to OCTO verbatim.
// e.g. with the JDK HttpServer:
byte[] body = response.body().getBytes(java.nio.charset.StandardCharsets.UTF_8);
exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
exchange.getResponseBody().write(body);
```

`OctoClient` is thread-safe — create one per shop and reuse it.

---

## Configuration reference

Every `octo.*` property the Spring Boot starter understands. Keys use Spring's relaxed binding, so `notification-key`, `notificationKey` and `NOTIFICATION_KEY` all work.

| Property | Type | Default | Description |
|---|---|---|---|
| `octo.shop-id` | Long | — (**required**) | Shop ID from the OCTO merchant cabinet (merchant.octo.uz). |
| `octo.secret` | String | — (**required**) | Secret key from the merchant cabinet. Keep it server-side only. |
| `octo.test` | boolean | `false` | Create every payment as a test transaction by default. |
| `octo.base-url` | String | `https://secure.octo.uz` | OCTO API host. Override for a sandbox or WireMock in tests. |
| `octo.language` | String | — | Default hosted-page language: `en`, `uz` or `ru`. |
| `octo.return-url` | String | — | Default `return_url` — where the customer lands after paying. |
| `octo.notify-url` | String | — | Default `notify_url` — the webhook URL OCTO calls. Required to create a payment (per request or here). |
| `octo.notification-key` | String | — | The `unique_key` from the OCTO technical team. Enables status-notification signature verification when set. |
| `octo.verify-status-on-notification` | boolean | `true` | Re-check the payment status via the API before dispatching a status notification (doc-recommended; see the security note below). |
| `octo.auto-capture` | boolean | `true` | Default `auto_capture` for created payments (`true` = one-stage immediate debit). |
| `octo.webhook.enabled` | boolean | `true` | Register the built-in webhook controller. Set `false` to wire `OctoWebhookProcessor` into your own controller. |
| `octo.webhook.path` | String | `/api/octo/callback` | Path of the built-in webhook endpoint. |
| `octo.http.connect-timeout` | Duration | `10s` | HTTP connect timeout. |
| `octo.http.request-timeout` | Duration | `30s` | HTTP request timeout. |

In plain Java the same options live on `OctoClient.builder()`: `shopId`, `secret`, `testMode`, `baseUrl`, `language(Language)`, `defaultReturnUrl`, `defaultNotifyUrl`, `notificationKey`, `defaultAutoCapture`, `verifyStatusOnNotification`, `connectTimeout(Duration)`, `requestTimeout(Duration)`.

---

## Recipes

All snippets assume you have an `OctoClient octo` (injected in Spring, or built by hand).

### One-stage payment (immediate debit)

```java
Payment payment = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("150000"), Currency.UZS)
        .description("Premium subscription")
        .build());
redirectCustomerTo(payment.payUrl());
```

The result arrives later as a status notification — handle it in `onPaymentSucceeded`.

### Two-stage payment: hold → capture / cancel

Create the payment with `twoStage()` (sets `auto_capture = false`). The customer pays, the funds are **held** (`waiting_for_capture`), and OCTO asks you for a decision via the `onCaptureRequired` callback.

```java
Payment held = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("200000"), Currency.UZS)
        .description("Order #77")
        .twoStage()
        .build());
redirectCustomerTo(held.payUrl());
```

You can either let the webhook drive the decision (recommended — see `onCaptureRequired`), or act on the held payment directly with the stored UUID:

```java
String uuid = held.uuid();

// Capture the full amount:
octo.payments().capture(uuid, new BigDecimal("200000"));

// Partial capture — capture less; OCTO auto-refunds the difference:
octo.payments().capture(uuid, new BigDecimal("120000"));

// Cancel entirely (release the hold):
octo.payments().cancel(uuid);

// Partial cancel — keep only part of the hold (the argument is the amount to KEEP):
octo.payments().cancel(uuid, new BigDecimal("80000"));
```

> **Note:** `capture(uuid, finalAmount)` requires a **positive** `finalAmount` — OCTO marks `final_amount` as required for capture, so the library rejects a null or non-positive value before any HTTP call.

In the webhook the same decision is expressed with `CaptureDecision`:

```java
@Override
public CaptureDecision onCaptureRequired(CaptureEvent event) {
    BigDecimal suggested = event.suggestedAmount();      // usually the held amount
    return CaptureDecision.capture(new BigDecimal("120000")); // or .capture() / .cancel()
}
```

### Check a payment's status

There is no dedicated status endpoint — the library re-uses `prepare_payment` with only your transaction id. This call is safe to retry.

```java
PaymentStatusInfo info = octo.payments().status(orderId);   // your shop_transaction_id
switch (info.status()) {
    case SUCCEEDED -> ...;
    case WAITING_FOR_CAPTURE -> ...;
    case CANCELED -> ...;
    default -> ...;     // CREATED, WAIT_USER_ACTION, UNKNOWN, ...
}
```

### Refund (full or partial)

```java
// Full or partial refund — a unique shop_refund_id is generated for you:
RefundResult r = octo.payments().refund(paymentUuid, new BigDecimal("50000"));

if (r.status() == RefundStatus.PENDING) {
    // poll later or wait for the notification
}
```

OCTO does **not** echo the refund id it was sent, so the library does it for you: `RefundResult.shopRefundId()` always returns the `shop_refund_id` the refund used.

> **Persist `shopRefundId`.** It is your idempotency key. If a refund call fails transiently (network error) you must **not** blindly retry — a minted-then-lost key can cause a double refund. Save it first, then use the 3-argument overload to retry with the *same* key:

```java
String refundId = UUID.randomUUID().toString();
saveRefundAttempt(orderId, refundId);            // persist BEFORE sending
RefundResult r = octo.payments().refund(paymentUuid, amount, refundId);  // idempotent retry-safe
```

### Fiscalization basket

For fiscal (OFD) receipts, attach a basket. Each `BasketItem` identifies the seller with **either** `inn` (legal entity, TIN) **or** `pinfl` (individual entrepreneur) — exactly one. The `spic`/`package-code` pair must be pre-registered with OCTO, otherwise OCTO rejects the payment with HTTP 403.

```java
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.Vat;

BasketItem item = BasketItem.builder()
        .positionDesc("Coffee 250g")
        .count(new BigDecimal("2"))
        .price(new BigDecimal("45000"))      // unit price, not the line total
        .spic("06701001001000001")
        .packageCode("1505957")
        .vat(Vat.INCLUDED)                    // INCLUDED = nds 1, NONE = nds 0
        .inn("301234567")                     // OR .pinfl("...") — exactly one
        .build();

Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("90000"), Currency.UZS)
        .description("Order with receipt")
        .addBasketItem(item)
        .build());
```

### Fiscal receipt QR code

After a payment succeeds, fetch its fiscal data — `qrCodeUrl()` points at the official `ofd.soliq.uz` receipt.

```java
FiscalData fiscal = octo.fiscal().receipt(paymentUuid);
String qr = fiscal.qrCodeUrl();         // show this QR to the customer
long receiptId = fiscal.receiptId();
```

### Tokenization (save a card → pay later)

Let a customer save a card once, then charge it later without re-entering details.

**Step 1 — start the binding.** OCTO takes a tiny test charge and refunds it automatically. (Collecting the raw PAN here means **PCI DSS applies** — see the host-to-host warning below.)

```java
import io.github.davlatov284.octo.card.*;
import io.github.davlatov284.octo.model.*;

CardBinding binding = octo.cards().bind(BindCardRequest.builder()
        .pan("8600...")
        .expiry(CardExpiry.of(26, 12))        // YYMM, here Dec 2026
        .phone("998901234567")
        .cardHolderName("JOHN DOE")
        .method(PaymentMethod.UZCARD)
        .returnUrl("https://shop.uz/cards/done")
        .bindNotifyUrl("https://shop.uz/api/octo/callback")
        .build());
```

> **cvc2 differs from a normal payment.** For `bind`, `cvc2` is sent **only if you provide it** (it's optional for tokenization). For a host-to-host `payWithCard`, `cvc2` is **always** sent (empty string when absent), because OCTO's payment examples always include the field.

**Step 2 — confirm.**
- *Visa / MasterCard:* redirect the customer to `binding.payUrl()` for 3-D Secure.
- *Uzcard / Humo:* run the OTP chain (the binding endpoint identifies the transaction by **UUID**, unlike payments which use a numeric id):

```java
OtpInfo otp = octo.cards().verificationInfo(binding.uuid());
// customer receives an SMS and types the code:
octo.cards().confirmBindOtp(binding.uuid(), otp.verifyId(), smsCode);
```

**Step 3 — receive the token on your webhook.** The token is delivered asynchronously to `onCardBound`:

```java
@Override
public void onCardBound(CardBoundEvent event) {
    // SECURITY: token callbacks are NOT authenticated by OCTO. Before trusting
    // the token, cross-check that YOU started this binding:
    if (!pendingBinds.contains(event.callback().shopTransactionId())) {
        return;   // unknown binding — ignore
    }
    cards.save(event.cardToken());
}

@Override
public void onCardBindFailed(CardBoundEvent event) {
    pendingBinds.remove(event.callback().shopTransactionId());
}
```

**Step 4 — charge the saved token later.** Create a normal payment, then pay it with the token:

```java
Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("75000"), Currency.UZS)
        .description("Repeat order")
        .build());

PaymentConfirmation conf = octo.cards().payWithToken(
        p.uuid(), savedCardToken, PaymentMethod.UZCARD, "client@mail.com");
```

### Host-to-host card payment (PCI DSS) with the OTP chain

> **WARNING — PCI DSS.** This flow sends the raw card number (PAN), expiry and CVC to OCTO from *your* server. Handling raw card data legally requires **PCI DSS certification**. If you are not certified, use the hosted page (`Payment.payUrl()`) instead — you then never see a PAN.

```java
// 1. Create the payment, get its UUID
Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("50000"), Currency.UZS)
        .description("Order #99")
        .build());

// 2. Send the card data
PaymentConfirmation conf = octo.cards().payWithCard(p.uuid(), CardDetails.builder()
        .pan("8600...")
        .expiry(CardExpiry.of(26, 2))
        .cvc2("123")
        .cardHolderName("JOHN DOE")
        .method(PaymentMethod.UZCARD)
        .email("client@mail.com")
        .build());

// 3a. Visa / MasterCard branch: redirect to 3-D Secure, then you are done.
if (conf.redirectUrl() != null) {
    redirectCustomerTo(conf.redirectUrl());
    return;
}

// 3b. Uzcard / Humo branch: OTP chain. The customer gets an SMS.
// conf.id() is a nullable Long — resolve it once before using it.
Long paymentId = conf.id();
if (paymentId == null) {
    throw new IllegalStateException("OCTO did not return a payment id");
}

OtpInfo otp = octo.cards().verificationInfo(p.uuid());
if (otp.isExpired()) {
    octo.cards().resendOtp("8600...", CardExpiry.of(26, 2), paymentId);  // resend the SMS
}

// 4. Confirm with the code the customer typed.
PaymentConfirmation done = octo.cards().confirmOtp(paymentId, otp.verifyId(), smsCode);
```

The customer has 3 OTP attempts; after that OCTO cancels the transaction.

### Block (revoke) a saved token

```java
octo.cards().blockToken(cardToken);   // throws OctoApiException if OCTO rejects it
```

---

## Webhook deep dive

OCTO posts **three different payload shapes** to your webhook URL(s). Status and capture callbacks arrive on `notify_url`; tokenization results arrive on `bind_notify_url`. This library points both at one endpoint by default, so a single processor handles all three. `OctoWebhookProcessor` (and the Spring controller built on it) auto-discriminates them by marker fields, authenticates each appropriately, calls the right handler method, and returns the exact response shape OCTO expects.

| Callback | Marker fields | Handler method(s) | Library responds |
|---|---|---|---|
| **Status notification** | `status` + `signature` | `onStatusChanged`, then `onPaymentSucceeded` / `onPaymentCanceled` | `200` (empty body) — or `403` if it cannot be authenticated |
| **Capture confirmation** (two-stage) | `accept_status` + `octo_secret` | `onCaptureRequired` → returns a `CaptureDecision` | `200 {"accept_status":...,"final_amount":...}` — or `403` if the echoed secret doesn't match |
| **Token (card bound)** | `card_token` | `onCardBound` / `onCardBindFailed` | `200 {"status":"success","message":"OK"}` (must be 200 — OCTO retries 3× then kills the token) |

### Idempotency — read this

OCTO **re-sends** callbacks: it repeats a capture-confirmation until it gets a decision, and may deliver the same status notification more than once. Your handler methods **must be idempotent** — marking an already-paid order paid again must be harmless. Guard with your `shop_transaction_id`.

### Signature verification setup

Status notifications can be signed. Ask the OCTO technical team for your `unique_key` and set it:

```yaml
octo:
  notification-key: ${OCTO_UNIQUE_KEY}   # plain Java: .notificationKey(...)
```

When set, the processor verifies each status notification's signature, computed as `sha1(unique_key + uuid + status)`, and answers `403` on a mismatch.

> **Confirm the formula with OCTO support.** The OCTO docs write the rule as `sha1(unique_key, uuid, status)` but never spell out the exact order or separators. This library uses plain concatenation in that order. **Verify it against a real signed notification with OCTO before enforcing it in production.**

### Security

- **Never disable `verify-status-on-notification` unless you have a `notificationKey`.** With both off, status notifications are completely **unauthenticated** — anyone who can reach your webhook URL could forge a `succeeded` payment. The processor logs a loud warning if you configure it that way. With re-verification on, the library re-fetches the real status from OCTO before telling your handler anything, and rejects an unauthenticatable notification with `403`.
- **Capture callbacks** are authenticated by OCTO echoing your `octo_secret`; the library compares it in constant time and answers `403` on mismatch.
- **Token callbacks are NOT authenticated by OCTO at all** — always cross-check `shopTransactionId` against a binding you started (see the tokenization recipe). The library also masks the PAN in `TokenCallback.toString()` so a stray log line can't leak a full card number.
- **Body-size limits and rate limiting are your web layer's responsibility.** The library parses whatever body you hand it; cap request sizes and throttle the endpoint in your web server / gateway.

---

## Error handling

Every error the library raises is an unchecked `OctoException`:

| Exception | When | Key methods |
|---|---|---|
| `OctoValidationException` | Client-side, **before** any HTTP call — missing/invalid field. | `getMessage()` |
| `OctoApiException` | OCTO answered with a non-zero `error` code. | `errorCode()`, `error()`, `errMessage()`, `apiMessageForDevelopers()` |
| `OctoNetworkException` | The API could not be reached (connect/read failure, timeout, 5xx/429). | `getCause()` |
| `OctoException` | Base type — catch this to handle all of the above. | — |

```java
try {
    octo.payments().create(request);
} catch (OctoValidationException e) {
    // a bug in your request — fix and don't retry
} catch (OctoApiException e) {
    if (e.error() == OctoError.WRONG_SECRET) { ... }
    log.warn("OCTO error {}: {}", e.errorCode(), e.errMessage());
} catch (OctoNetworkException e) {
    // transient — see the safe-retry pattern below
}
```

### Documented error codes (`OctoError`)

| Code | Enum | Meaning |
|---|---|---|
| 1 | `DATA_FORMAT` | Data format error |
| 2 | `WRONG_SECRET` | Authorization error / wrong secret |
| 4 | `INTERNAL` | Internal OCTO service error |
| 5 | `TOKEN_NOT_FOUND` | Card token not found |
| 6 | `TOKEN_NOT_ACTIVE` | Card token not in active status |
| 17 | `SMS_RESEND_LIMIT` | Maximum SMS resend attempts reached |
| 20 | `TOKEN_EXISTS` | An active/pending token already exists for this card |
| 22 | `WRONG_REFUND_AMOUNT` | Wrong amount to refund |
| *(any other)* | `UNKNOWN` | Undocumented code — the numeric value is still on `errorCode()` |

`OctoError.fromCode(int)` never throws; unknown codes map to `UNKNOWN`.

### Decoding card decline reasons (`DeclineReason`)

When a card is declined, OCTO surfaces a processor code. Decode it for humans:

```java
import io.github.davlatov284.octo.model.*;

DeclineReason.fromCode(CardVendor.HUMO, 116)
        .ifPresent(r -> log.info("Declined: {}", r.description()));
// → "Decline: Not sufficient funds"
```

`fromCode(vendor, code)` returns an `Optional` (empty for unknown codes); the full Humo (100–130) and Uzcard tables are bundled.

### No automatic retries

The library **never** retries a mutating call (create, capture, refund, pay) on its own — re-firing a payment could charge the customer twice. After an `OctoNetworkException` you decide. The safe pattern: your `shop_transaction_id` is set at `build()` time and readable **before** you send, so you can ask OCTO what really happened.

```java
CreatePaymentRequest req = CreatePaymentRequest.builder()
        .amount(amount, Currency.UZS)
        .description("Order")
        .build();
String txnId = req.shopTransactionId();   // known BEFORE sending

try {
    octo.payments().create(req);
} catch (OctoNetworkException e) {
    // Don't blindly retry. Ask OCTO whether the payment exists first.
    // Note: OCTO's response for a never-created shop_transaction_id is not
    // documented — it may be an UNKNOWN status or an OctoApiException.
    try {
        PaymentStatusInfo info = octo.payments().status(txnId);   // status() is safe to retry
        if (info.status() == PaymentStatus.UNKNOWN) {
            octo.payments().create(req);   // safe to re-send with the same txnId
        }
    } catch (OctoApiException notFound) {
        octo.payments().create(req);       // OCTO reported no such transaction
    }
}
```

---

## Testing your integration

- **Use test mode.** Set `octo.test: true` (Spring) or `.testMode(true)` (plain Java). Every payment is then created with `"test": true`. There is currently **no public OCTO sandbox URL** — test transactions go through the same host, flagged as test.
- **Mock the API in unit tests.** Because the host is just `octo.base-url` / `.baseUrl(...)`, point the client at a local mock server. The library's own tests use [WireMock](https://wiremock.org); you can do the same:

```java
import com.github.tomakehurst.wiremock.WireMockServer;
import static com.github.tomakehurst.wiremock.client.WireMock.*;

WireMockServer wm = new WireMockServer(options().dynamicPort());
wm.start();
wm.stubFor(post("/prepare_payment").willReturn(okJson("""
        {"error":0,"data":{"shop_transaction_id":"o1","octo_payment_UUID":"u1",
         "status":"created","octo_pay_url":"https://pay/u1"}}""")));

OctoClient octo = OctoClient.builder()
        .shopId(1L).secret("s")
        .baseUrl(wm.baseUrl())                 // ← point the client at WireMock
        .defaultNotifyUrl("https://shop/cb")
        .build();

Payment p = octo.payments().create(/* ... */);
// assert against p.payUrl(), p.status(), ...
```

In a Spring Boot test, set `octo.base-url` to the mock server's URL the same way.

---

## FAQ

**Do I need PCI DSS certification?**
Not for the hosted-page flow — the customer types the card on OCTO's page, so your server never sees a PAN. You only need PCI DSS for the **host-to-host** flow (`cards().payWithCard(...)` / `bind(...)` with a raw PAN). When in doubt, use `Payment.payUrl()`.

**There's no `failed` payment status — why?**
OCTO's canonical status list (`statuses.html`) has exactly five values: `created`, `wait_user_action`, `waiting_for_capture`, `succeeded`, `canceled`. Other OCTO pages mention `failed` and `pending` in two-stage/`set_accept` contexts, so the library includes `FAILED` and `PENDING` too. Anything it doesn't recognise maps to `PaymentStatus.UNKNOWN` (never an exception), and the raw API string is always available via `rawStatus()`. Don't switch only on the enum for critical branches — also log `rawStatus()`.

**How long does a two-stage hold last before it expires?**
The OCTO docs **contradict each other** here (some pages imply ~30 minutes, others mention 7 or 30 days). The library does not assume a value. **Confirm the real hold lifetime with OCTO support, and capture or cancel promptly** rather than relying on any documented number.

**Can I use my own webhook controller instead of the built-in one?**
Yes. Set `octo.webhook.enabled: false` to disable the built-in endpoint, then inject the auto-configured `OctoWebhookProcessor` into your own controller:

```java
@RestController
class MyWebhook {
    private final OctoWebhookProcessor processor;   // still auto-configured

    MyWebhook(OctoWebhookProcessor processor) { this.processor = processor; }

    @PostMapping("/my/octo")
    ResponseEntity<String> handle(@RequestBody String body) {
        WebhookResponse r = processor.process(body);
        return ResponseEntity.status(r.status()).body(r.body());
    }
}
```

The `OctoWebhookProcessor` bean is created automatically whenever you have an `OctoPaymentHandler` bean.

**Is `OctoClient` thread-safe?**
Yes. Build one instance per shop and reuse it across threads.

---

## License

Released under the [MIT License](LICENSE).
