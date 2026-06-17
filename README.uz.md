[🇬🇧 English](README.md) | [🇺🇿 O'zbekcha](README.uz.md)

# Java va Spring Boot uchun OCTO integratsiyasi

[OCTO](https://octo.uz) to'lov tizimini ilovangizga ulash uchun tayyor Java kutubxonasi.

Sizga OCTO API'sining "yalang'och" ko'rinishini tushunish **shart emas**. Bog'liqlikni (dependency) qo'shasiz, ma'lumotlaringizni (credentials) bitta joyga yozasiz, bitta interfeysni amalga oshirasiz va biznes mantig'ingizni yozasiz. Qolgan hamma narsani kutubxona o'zi bajaradi: barcha HTTP aloqasi, ma'lumotlarni (credentials) joylashtirish, OCTO javob konverti (response envelope), uchta turli webhook (xabarnoma) shakli, imzo tekshiruvlari, status qayta tasdiqlash va o'nlab kichik API o'ziga xosliklari (aralash snake_case/camelCase maydonlar, `peyedTime` xato yozuvi, YYMM karta amal qilish muddati, UUID generatsiyasi, Toshkent vaqtidagi init_time) — bularning barchasi siz uchun hal qilingan.

U ikki ko'rinishda keladi:

- **`octo-core`** — istalgan Java 21 ilovasi uchun freymvorkdan mustaqil (framework-agnostic) klient.
- **`octo-spring-boot-starter`** — Spring Boot 3 uchun avtomatik sozlash (auto-configuration) hamda tayyor webhook endpoint.

---

## OCTO nima?

[OCTO](https://octo.uz) — O'zbekistondagi to'lov provayderi. U mahalliy kartalarni (**Uzcard**, **Humo**) va xalqaro kartalarni (**Visa**, **MasterCard**) qabul qiladi. U orqali pul olishning ikki yo'li bor:

**1. Hostlangan to'lov sahifasi (tavsiya etiladi).** Siz to'lov yaratasiz, OCTO sizga URL beradi va siz mijozni o'sha yerga yo'naltirasiz. Mijoz karta ma'lumotlarini **OCTO'ning** sahifasida kiritadi, shu sababli serveringiz hech qachon yalang'och karta raqamiga tegmaydi — **sizga PCI DSS sertifikati kerak emas**.

```
1. Mijoz ilovangizda "To'lash" tugmasini bosadi.
2. Serveringiz octo.payments().create(...) ni chaqiradi → pay URL + to'lov UUID'ini oladi.
3. Siz mijozni o'sha URL'ga yo'naltirasiz.
4. Mijoz OCTO'ning xavfsiz sahifasida to'lov qiladi.
5. OCTO sizning webhook'ingizni ("notify_url") chaqirib, "succeeded" yoki "canceled" deb xabar beradi.
6. Serveringiz buyurtmani to'langan (yoki to'lanmagan) deb belgilaydi.
```

**2. Host-to-host (partner-sayt) oqimi.** Siz karta raqamini o'z sahifangizda yig'asiz va uni OCTO'ga o'zingiz yuborasiz. Bu **PCI DSS sertifikatini** va OTP/3-D Secure zanjirini talab qiladi (quyidagi retseptga qarang). Ko'pchilik merchantlar (do'konlar) buning o'rniga hostlangan sahifadan foydalanishlari kerak.

OCTO shuningdek har bir to'lov uchun belgilanadigan ikki vaqt modelini qo'llab-quvvatlaydi:

- **Bir bosqichli** (`auto_capture = true`, standart qiymat) — pul darhol yechib olinadi.
- **Ikki bosqichli** (`auto_capture = false`) — pul avval *ushlab turiladi (hold)* (status `waiting_for_capture`), keyin esa siz uni **yechib olasiz (capture)** (olasiz) yoki **bekor qilasiz (cancel)** (qaytarib yuborasiz). Bu mijoz to'lagandan keyingina buyurtmani tasdiqlay oladigan holatlarda foydali — masalan, omborda mahsulot borligini tekshirishingiz kerak bo'lganda.

---

## Modullar

| Modul | Qachon ishlatiladi | Talablar |
|---|---|---|
| `octo-core` | Istalgan Java 21+ loyihasi (oddiy Java, Quarkus, Micronaut, Android backend, …). Webhook'ni o'zingizning web qatlamingizga ulaysiz. | Java 21, Jackson, slf4j |
| `octo-spring-boot-starter` | Spring Boot 3 ilovasi. Siz avtomatik sozlangan `OctoClient`, `OctoWebhookProcessor` va webhook controllerini olasiz — faqat bitta interfeysni amalga oshiring. | Spring Boot 3.4+ |

Starter core'ga bog'liq, shu sababli Spring Boot loyihasiga faqat starter kerak bo'ladi.

---

## O'rnatish

Ikkala artefakt ham `io.github.davlatov284` guruhi ostida, `0.1.0` versiyasi bilan Maven Central'ga nashr etilgan.

### Maven

**Spring Boot loyihasi** — starter'ni qo'shing:

```xml
<dependency>
    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

**Oddiy Java loyihasi** — faqat core'ni qo'shing:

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

// yoki oddiy Java
implementation 'io.github.davlatov284:octo-core:0.1.0'
```

**Java 21** yoki undan yangirog'i talab qilinadi.

---

## Tezkor boshlash (Spring Boot)

### 1. `application.yml` faylida ma'lumotlarni (credentials) sozlang

OCTO merchant (do'kon) sifatida ro'yxatdan o'tganingizda **shop ID** va **maxfiy kalit** olasiz. Ularni konfiguratsiyangizga joylang:

```yaml
octo:
  shop-id: 12345
  secret: ${OCTO_SECRET}          # maxfiy kalitni manba nazoratidan (source control) tashqarida saqlang
  test: true                       # ishlab chiqish vaqtida test tranzaksiyalarini yarating
  notify-url: https://shop.uz/api/octo/callback   # OCTO webhook'larni qayerga yuboradi
  return-url: https://shop.uz/payment/done         # mijoz to'lovdan keyin qayerga tushadi
```

To'lov yaratish uchun `notify-url` **majburiy** (OCTO buni talab qiladi) — uni shu yerda bir marta belgilang va har bir to'lov uni qayta ishlatadi. Starter shuningdek siz uchun `/api/octo/callback` manzilida webhook endpoint'ini ro'yxatdan o'tkazadi; `notify-url`ni shunga yo'naltiring.

### 2. Servisda to'lov yarating

```java
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.payment.CreatePaymentRequest;
import io.github.davlatov284.octo.payment.Payment;
import org.springframework.stereotype.Service;
import java.math.BigDecimal;

@Service
public class CheckoutService {

    private final OctoClient octo;   // avtomatik sozlangan bean

    public CheckoutService(OctoClient octo) {
        this.octo = octo;
    }

    public String startPayment(String orderId) {
        Payment payment = octo.payments().create(CreatePaymentRequest.builder()
                .shopTransactionId(orderId)            // sizning buyurtma id'ingiz = dedup/tiklash kaliti
                .amount(new BigDecimal("50000"), Currency.UZS)
                .description("Order #" + orderId)
                .build());

        // payment.uuid() ni saqlab qo'ying — u capture, qaytarish (refund) va fiskal qidiruvlar uchun kerak.
        return payment.payUrl();                       // mijozni shu yerga yo'naltiring
    }
}
```

Controller esa shunchaki yo'naltiradi:

```java
@GetMapping("/pay/{orderId}")
public String pay(@PathVariable String orderId) {
    return "redirect:" + checkoutService.startPayment(orderId);
}
```

### 3. Natijani qabul qiling — `OctoPaymentHandler`ni amalga oshiring

`OctoPaymentHandler`ni amalga oshiradigan **bitta** `@Component` yarating. Starter uni avtomatik topadi va har bir webhook'ni unga yo'naltiradi. Barcha metodlar standart (default) qiymatga ega, shu sababli faqat kerakligini qayta yozing (override):

```java
import io.github.davlatov284.octo.webhook.*;
import org.springframework.stereotype.Component;

@Component
public class MyOctoHandler implements OctoPaymentHandler {

    @Override
    public void onPaymentSucceeded(PaymentEvent event) {
        orders.markPaid(event.shopTransactionId());
        // Idempotent bo'lsin! OCTO buni bir necha marta yetkazib berishi mumkin.
    }

    @Override
    public void onPaymentCanceled(PaymentEvent event) {
        orders.markCanceled(event.shopTransactionId());
    }

    // Faqat ikki bosqichli to'lovlardan foydalansangiz kerak:
    @Override
    public CaptureDecision onCaptureRequired(CaptureEvent event) {
        return inventory.hasStock(event.paymentUuid())
                ? CaptureDecision.capture()    // pulni ol
                : CaptureDecision.cancel();    // ushlab turishni (hold) bo'shat
    }
}
```

Tamom. Controller yo'q, imzo kodi yo'q, JSON parsing yo'q.

---

## Tezkor boshlash (oddiy Java)

Springsiz klientni o'zingiz qurasiz va o'zingiz foydalanadigan istalgan web freymvorkdan yalang'och webhook tanalarini (body) protsessorga uzatasiz.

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

// To'lov yaratish
Payment payment = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("50000"), Currency.UZS)
        .description("Order #42")
        .build());
String redirectTo = payment.payUrl();

// Bitta protsessor quring va uni har bir kelayotgan webhook uchun qayta ishlating
OctoWebhookProcessor processor = octo.webhookProcessor(new OctoPaymentHandler() {
    @Override
    public void onPaymentSucceeded(PaymentEvent event) {
        // buyurtmani to'langan deb belgilash
    }
});

// HTTP ishlovchingizda (istalgan freymvork): yalang'och so'rov tanasini (body) o'qing, keyin:
WebhookResponse response = processor.process(rawBody);
// response.status() va response.body() ni OCTO'ga aynan o'zgartirmasdan qaytaring.
// masalan, JDK HttpServer bilan:
byte[] body = response.body().getBytes(java.nio.charset.StandardCharsets.UTF_8);
exchange.sendResponseHeaders(response.status(), body.length == 0 ? -1 : body.length);
exchange.getResponseBody().write(body);
```

`OctoClient` thread-safe (oqimlarga xavfsiz) — har bir do'kon uchun bittasini yarating va uni qayta ishlating.

---

## Konfiguratsiya ma'lumotnomasi

Spring Boot starter tushunadigan har bir `octo.*` xususiyati (property). Kalitlar Spring'ning moslashuvchan bog'lashidan (relaxed binding) foydalanadi, shu sababli `notification-key`, `notificationKey` va `NOTIFICATION_KEY` — hammasi ishlaydi.

| Xususiyat | Tur | Standart | Tavsif |
|---|---|---|---|
| `octo.shop-id` | Long | — (**majburiy**) | OCTO merchant kabinetidagi (merchant.octo.uz) Shop ID. |
| `octo.secret` | String | — (**majburiy**) | Merchant kabinetidagi maxfiy kalit. Uni faqat server tomonida saqlang. |
| `octo.test` | boolean | `false` | Standart bo'yicha har bir to'lovni test tranzaksiyasi sifatida yarating. |
| `octo.base-url` | String | `https://secure.octo.uz` | OCTO API host'i. Sandbox yoki testlardagi WireMock uchun o'zgartiring. |
| `octo.language` | String | — | Hostlangan sahifaning standart tili: `en`, `uz` yoki `ru`. |
| `octo.return-url` | String | — | Standart `return_url` — mijoz to'lovdan keyin qayerga tushadi. |
| `octo.notify-url` | String | — | Standart `notify_url` — OCTO chaqiradigan webhook URL'i. To'lov yaratish uchun majburiy (so'rovda yoki shu yerda). |
| `octo.notification-key` | String | — | OCTO texnik jamoasidan olingan `unique_key`. O'rnatilganda status-xabarnoma imzosini tekshirishni yoqadi. |
| `octo.verify-status-on-notification` | boolean | `true` | Status xabarnomasini yuborishdan oldin to'lov statusini API orqali qayta tekshirish (hujjatda tavsiya etilgan; quyidagi xavfsizlik eslatmasiga qarang). |
| `octo.auto-capture` | boolean | `true` | Yaratiladigan to'lovlar uchun standart `auto_capture` (`true` = bir bosqichli darhol yechib olish). |
| `octo.webhook.enabled` | boolean | `true` | O'rnatilgan (built-in) webhook controllerini ro'yxatdan o'tkazish. `OctoWebhookProcessor`ni o'z controlleringizga ulash uchun `false` qiling. |
| `octo.webhook.path` | String | `/api/octo/callback` | O'rnatilgan webhook endpoint'ining yo'li (path). |
| `octo.http.connect-timeout` | Duration | `10s` | HTTP ulanish kutish vaqti (connect timeout). |
| `octo.http.request-timeout` | Duration | `30s` | HTTP so'rov kutish vaqti (request timeout). |

Oddiy Java'da shu sozlamalar `OctoClient.builder()` da mavjud: `shopId`, `secret`, `testMode`, `baseUrl`, `language(Language)`, `defaultReturnUrl`, `defaultNotifyUrl`, `notificationKey`, `defaultAutoCapture`, `verifyStatusOnNotification`, `connectTimeout(Duration)`, `requestTimeout(Duration)`.

---

## Retseptlar

Barcha kod parchalari sizda `OctoClient octo` borligini (Spring'da inject qilingan yoki qo'lda qurilgan) taxmin qiladi.

### Bir bosqichli to'lov (darhol yechib olish)

```java
Payment payment = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("150000"), Currency.UZS)
        .description("Premium subscription")
        .build());
redirectCustomerTo(payment.payUrl());
```

Natija keyinroq status xabarnomasi sifatida keladi — uni `onPaymentSucceeded` da qayta ishlang.

### Ikki bosqichli to'lov: ushlab turish (hold) → yechib olish (capture) / bekor qilish (cancel)

To'lovni `twoStage()` bilan yarating (`auto_capture = false` ni o'rnatadi). Mijoz to'laydi, mablag'lar **ushlab turiladi (hold)** (`waiting_for_capture`), va OCTO sizdan `onCaptureRequired` callback orqali qaror so'raydi.

```java
Payment held = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("200000"), Currency.UZS)
        .description("Order #77")
        .twoStage()
        .build());
redirectCustomerTo(held.payUrl());
```

Siz qarorni webhook orqali boshqarishingiz (tavsiya etiladi — `onCaptureRequired` ga qarang), yoki saqlangan UUID bilan ushlab turilgan (hold) to'lovga to'g'ridan-to'g'ri ta'sir qilishingiz mumkin:

```java
String uuid = held.uuid();

// To'liq summani yechib oling (capture):
octo.payments().capture(uuid, new BigDecimal("200000"));

// Qisman yechib olish (capture) — kamroq yeching; OCTO farqni avtomatik qaytaradi (refund):
octo.payments().capture(uuid, new BigDecimal("120000"));

// To'liq bekor qilish (ushlab turishni (hold) bo'shatish):
octo.payments().cancel(uuid);

// Qisman bekor qilish — ushlab turishning (hold) faqat bir qismini saqlash (argument SAQLANADIGAN summa):
octo.payments().cancel(uuid, new BigDecimal("80000"));
```

> **Eslatma:** `capture(uuid, finalAmount)` **musbat** `finalAmount` ni talab qiladi — OCTO `final_amount`ni capture uchun majburiy deb belgilaydi, shu sababli kutubxona null yoki nomusbat qiymatni har qanday HTTP chaqiruvidan oldin rad etadi.

Webhook'da xuddi shu qaror `CaptureDecision` orqali ifodalanadi:

```java
@Override
public CaptureDecision onCaptureRequired(CaptureEvent event) {
    BigDecimal suggested = event.suggestedAmount();      // odatda ushlab turilgan (hold) summa
    return CaptureDecision.capture(new BigDecimal("120000")); // yoki .capture() / .cancel()
}
```

### To'lov statusini tekshirish

Maxsus status endpoint'i yo'q — kutubxona faqat tranzaksiya id'ingiz bilan `prepare_payment`ni qayta ishlatadi. Bu chaqiruvni qayta yuborish (retry) xavfsiz.

```java
PaymentStatusInfo info = octo.payments().status(orderId);   // sizning shop_transaction_id
switch (info.status()) {
    case SUCCEEDED -> ...;
    case WAITING_FOR_CAPTURE -> ...;
    case CANCELED -> ...;
    default -> ...;     // CREATED, WAIT_USER_ACTION, UNKNOWN, ...
}
```

### Qaytarish (refund) (to'liq yoki qisman)

```java
// To'liq yoki qisman qaytarish (refund) — siz uchun noyob shop_refund_id generatsiya qilinadi:
RefundResult r = octo.payments().refund(paymentUuid, new BigDecimal("50000"));

if (r.status() == RefundStatus.PENDING) {
    // keyinroq so'rov yuboring yoki xabarnomani kuting
}
```

OCTO o'ziga yuborilgan qaytarish (refund) id'ini **qaytarib bermaydi**, shu sababli kutubxona buni siz uchun bajaradi: `RefundResult.shopRefundId()` har doim qaytarish (refund) ishlatgan `shop_refund_id` ni qaytaradi.

> **`shopRefundId` ni saqlang.** Bu sizning idempotentlik kalitingiz. Agar qaytarish (refund) chaqiruvi vaqtinchalik xatolik bilan tugasa (tarmoq xatosi), siz **ko'r-ko'rona qayta urinmasligingiz** kerak — generatsiya qilingan-keyin-yo'qolgan kalit ikki marta qaytarishga (refund) olib kelishi mumkin. Avval uni saqlang, keyin *xuddi shu* kalit bilan qayta urinish uchun 3 argumentli overload'dan foydalaning:

```java
String refundId = UUID.randomUUID().toString();
saveRefundAttempt(orderId, refundId);            // yuborishdan OLDIN saqlang
RefundResult r = octo.payments().refund(paymentUuid, amount, refundId);  // idempotent, qayta urinishga xavfsiz
```

### Fiskalizatsiya savati (basket)

Fiskal (OFD) cheklar uchun savat (basket) biriktiring. Har bir `BasketItem` sotuvchini **yo** `inn` (yuridik shaxs, STIR) **yoki** `pinfl` (yakka tadbirkor) bilan aniqlaydi — aniq bittasi. `spic`/`package-code` jufti OCTO'da oldindan ro'yxatdan o'tgan bo'lishi kerak, aks holda OCTO to'lovni HTTP 403 bilan rad etadi.

```java
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.Vat;

BasketItem item = BasketItem.builder()
        .positionDesc("Coffee 250g")
        .count(new BigDecimal("2"))
        .price(new BigDecimal("45000"))      // dona narxi, satr jami emas
        .spic("06701001001000001")
        .packageCode("1505957")
        .vat(Vat.INCLUDED)                    // INCLUDED = nds 1, NONE = nds 0
        .inn("301234567")                     // YOKI .pinfl("...") — aniq bittasi
        .build();

Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("90000"), Currency.UZS)
        .description("Order with receipt")
        .addBasketItem(item)
        .build());
```

### Fiskal chek QR kodi

To'lov muvaffaqiyatli o'tgandan so'ng uning fiskal ma'lumotlarini oling — `qrCodeUrl()` rasmiy `ofd.soliq.uz` chekiga ishora qiladi.

```java
FiscalData fiscal = octo.fiscal().receipt(paymentUuid);
String qr = fiscal.qrCodeUrl();         // ushbu QR'ni mijozga ko'rsating
long receiptId = fiscal.receiptId();
```

### Tokenizatsiya (kartani saqlash → keyinroq to'lash)

Mijozga kartani bir marta saqlashga ruxsat bering, keyin ma'lumotlarni qayta kiritmasdan undan pul yeching.

**1-qadam — bog'lashni (binding) boshlang.** OCTO kichik test to'lovini oladi va uni avtomatik qaytaradi (refund). (Bu yerda yalang'och PAN'ni yig'ish **PCI DSS qo'llanilishini** anglatadi — quyidagi host-to-host ogohlantirishiga qarang.)

```java
import io.github.davlatov284.octo.card.*;
import io.github.davlatov284.octo.model.*;

CardBinding binding = octo.cards().bind(BindCardRequest.builder()
        .pan("8600...")
        .expiry(CardExpiry.of(26, 12))        // YYMM, bu yerda 2026-yil Dekabr
        .phone("998901234567")
        .cardHolderName("JOHN DOE")
        .method(PaymentMethod.UZCARD)
        .returnUrl("https://shop.uz/cards/done")
        .bindNotifyUrl("https://shop.uz/api/octo/callback")
        .build());
```

> **cvc2 oddiy to'lovdan farq qiladi.** `bind` uchun `cvc2` **faqat siz uni bersangiz** yuboriladi (u tokenizatsiya uchun ixtiyoriy). Host-to-host `payWithCard` uchun `cvc2` **har doim** yuboriladi (bo'lmasa bo'sh satr), chunki OCTO'ning to'lov misollari har doim ushbu maydonni o'z ichiga oladi.

**2-qadam — tasdiqlang.**
- *Visa / MasterCard:* mijozni 3-D Secure uchun `binding.payUrl()` ga yo'naltiring.
- *Uzcard / Humo:* OTP zanjirini ishga tushiring (bog'lash (binding) endpoint'i tranzaksiyani **UUID** orqali aniqlaydi, raqamli id'dan foydalanadigan to'lovlardan farqli o'laroq):

```java
OtpInfo otp = octo.cards().verificationInfo(binding.uuid());
// mijoz SMS oladi va kodni kiritadi:
octo.cards().confirmBindOtp(binding.uuid(), otp.verifyId(), smsCode);
```

**3-qadam — tokenni webhook'ingizda qabul qiling.** Token `onCardBound` ga asinxron tarzda yetkaziladi:

```java
@Override
public void onCardBound(CardBoundEvent event) {
    // XAVFSIZLIK: token callback'lari OCTO tomonidan AUTENTIFIKATSIYA QILINMAGAN. Tokenga
    // ishonishdan oldin, bu bog'lashni (binding) AYNAN SIZ boshlaganligingizni qayta tekshiring:
    if (!pendingBinds.contains(event.callback().shopTransactionId())) {
        return;   // noma'lum bog'lash (binding) — e'tiborsiz qoldiring
    }
    cards.save(event.cardToken());
}

@Override
public void onCardBindFailed(CardBoundEvent event) {
    pendingBinds.remove(event.callback().shopTransactionId());
}
```

**4-qadam — saqlangan tokendan keyinroq pul yeching.** Oddiy to'lov yarating, keyin uni token bilan to'lang:

```java
Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("75000"), Currency.UZS)
        .description("Repeat order")
        .build());

PaymentConfirmation conf = octo.cards().payWithToken(
        p.uuid(), savedCardToken, PaymentMethod.UZCARD, "client@mail.com");
```

### Host-to-host karta to'lovi (PCI DSS) OTP zanjiri bilan

> **OGOHLANTIRISH — PCI DSS.** Bu oqim yalang'och karta raqamini (PAN), amal qilish muddatini va CVC'ni *sizning* serveringizdan OCTO'ga yuboradi. Yalang'och karta ma'lumotlarini qonuniy ishlash uchun **PCI DSS sertifikati** talab qilinadi. Agar sertifikatlangan bo'lmasangiz, buning o'rniga hostlangan sahifadan (`Payment.payUrl()`) foydalaning — shunda siz hech qachon PAN'ni ko'rmaysiz.

```java
// 1. To'lovni yarating, uning UUID'ini oling
Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("50000"), Currency.UZS)
        .description("Order #99")
        .build());

// 2. Karta ma'lumotlarini yuboring
PaymentConfirmation conf = octo.cards().payWithCard(p.uuid(), CardDetails.builder()
        .pan("8600...")
        .expiry(CardExpiry.of(26, 2))
        .cvc2("123")
        .cardHolderName("JOHN DOE")
        .method(PaymentMethod.UZCARD)
        .email("client@mail.com")
        .build());

// 3a. Visa / MasterCard tarmog'i: 3-D Secure'ga yo'naltiring, keyin tugadi.
if (conf.redirectUrl() != null) {
    redirectCustomerTo(conf.redirectUrl());
    return;
}

// 3b. Uzcard / Humo tarmog'i: OTP zanjiri. Mijoz SMS oladi.
// conf.id() — null bo'lishi mumkin Long; ishlatishdan oldin uni bir marta aniqlang.
Long paymentId = conf.id();
if (paymentId == null) {
    throw new IllegalStateException("OCTO did not return a payment id");
}

OtpInfo otp = octo.cards().verificationInfo(p.uuid());
if (otp.isExpired()) {
    octo.cards().resendOtp("8600...", CardExpiry.of(26, 2), paymentId);  // SMS'ni qayta yuborish
}

// 4. Mijoz kiritgan kod bilan tasdiqlang.
PaymentConfirmation done = octo.cards().confirmOtp(paymentId, otp.verifyId(), smsCode);
```

Mijozda 3 ta OTP urinishi bor; shundan keyin OCTO tranzaksiyani bekor qiladi.

### Saqlangan tokenni bloklash (qaytarib olish)

```java
octo.cards().blockToken(cardToken);   // agar OCTO rad etsa OctoApiException tashlaydi
```

---

## Webhook'ni chuqur o'rganish

OCTO sizning webhook URL(lar)ingizga **uchta turli payload shaklini** yuboradi. Status va capture callback'lari `notify_url` ga keladi; tokenizatsiya natijalari `bind_notify_url` ga keladi. Bu kutubxona standart bo'yicha ikkalasini ham bitta endpoint'ga yo'naltiradi, shu sababli bitta protsessor uchchalasini ham qayta ishlaydi. `OctoWebhookProcessor` (va unga asoslangan Spring controller) ularni marker maydonlari bo'yicha avtomatik ajratadi, har birini mos ravishda autentifikatsiya qiladi, to'g'ri handler metodini chaqiradi va OCTO kutadigan aynan javob shaklini qaytaradi.

| Callback | Marker maydonlari | Handler metod(lar)i | Kutubxona javobi |
|---|---|---|---|
| **Status xabarnomasi** | `status` + `signature` | `onStatusChanged`, keyin `onPaymentSucceeded` / `onPaymentCanceled` | `200` (bo'sh tana) — yoki autentifikatsiya qilolmasa `403` |
| **Capture tasdiqlash** (ikki bosqichli) | `accept_status` + `octo_secret` | `onCaptureRequired` → `CaptureDecision` qaytaradi | `200 {"accept_status":...,"final_amount":...}` — yoki qaytarilgan secret mos kelmasa `403` |
| **Token (karta bog'landi)** | `card_token` | `onCardBound` / `onCardBindFailed` | `200 {"status":"success","message":"OK"}` (200 bo'lishi shart — OCTO 3 marta qayta uradi, keyin tokenni o'chiradi) |

### Idempotentlik — buni o'qing

OCTO callback'larni **qayta yuboradi**: u qaror olmaguncha capture-tasdiqlashini takrorlaydi va xuddi shu status xabarnomasini bir necha marta yetkazib berishi mumkin. Sizning handler metodlaringiz **idempotent bo'lishi shart** — allaqachon to'langan buyurtmani yana to'langan deb belgilash zararsiz bo'lishi kerak. `shop_transaction_id` ingiz bilan himoyalaning.

### Imzo tekshiruvini sozlash

Status xabarnomalari imzolanishi mumkin. OCTO texnik jamoasidan `unique_key` ingizni so'rang va uni o'rnating:

```yaml
octo:
  notification-key: ${OCTO_UNIQUE_KEY}   # oddiy Java: .notificationKey(...)
```

O'rnatilganda protsessor har bir status xabarnomasining imzosini tekshiradi, u `sha1(unique_key + uuid + status)` sifatida hisoblanadi va mos kelmaganda `403` bilan javob beradi.

> **Formulani OCTO bilan tasdiqlang.** OCTO hujjatlari qoidani `sha1(unique_key, uuid, status)` deb yozadi, ammo aniq tartibni yoki ajratuvchilarni hech qachon aniq ko'rsatmaydi. Bu kutubxona shu tartibda oddiy birlashtirishdan (concatenation) foydalanadi. **Uni ishlab chiqarishda (production) majburiy qilishdan oldin OCTO bilan haqiqiy imzolangan xabarnomaga nisbatan tekshiring.**

### Xavfsizlik

- **`notificationKey` bo'lmasa hech qachon `verify-status-on-notification` ni o'chirmang.** Ikkalasi ham o'chirilgan bo'lsa, status xabarnomalari to'liq **autentifikatsiya qilinmagan** bo'ladi — webhook URL'ingizga yeta oladigan har qanday kishi `succeeded` to'lovni soxtalashtirishi mumkin. Agar buni shunday sozlasangiz, protsessor keskin ogohlantirish chiqaradi. Qayta tekshirish yoqilganda kutubxona handleringizga biror narsa aytishdan oldin OCTO'dan haqiqiy statusni qayta oladi va autentifikatsiya qilib bo'lmaydigan xabarnomani `403` bilan rad etadi.
- **Capture callback'lari** OCTO sizning `octo_secret` ingizni qaytarishi orqali autentifikatsiya qilinadi; kutubxona uni doimiy vaqtda (constant time) solishtiradi va mos kelmaganda `403` bilan javob beradi.
- **Token callback'lari OCTO tomonidan umuman AUTENTIFIKATSIYA QILINMAGAN** — har doim `shopTransactionId` ni siz boshlagan bog'lashga (binding) nisbatan qayta tekshiring (tokenizatsiya retseptiga qarang). Kutubxona shuningdek `TokenCallback.toString()` da PAN'ni niqoblaydi (mask), shunda tasodifiy log satri to'liq karta raqamini sizdirib qo'ymaydi.
- **Tana o'lchami cheklovlari va so'rovlar tezligini cheklash (rate limiting) sizning web qatlamingizning mas'uliyati.** Kutubxona siz unga uzatgan istalgan tanani parse qiladi; web serveringiz / shlyuzingizda (gateway) so'rov o'lchamlarini cheklang va endpoint'ni bo'g'ib turing (throttle).

---

## Xatoliklarni qayta ishlash

Kutubxona ko'taradigan har bir xatolik tekshirilmaydigan (unchecked) `OctoException` hisoblanadi:

| Istisno (Exception) | Qachon | Asosiy metodlar |
|---|---|---|
| `OctoValidationException` | Klient tomonida, har qanday HTTP chaqiruvidan **oldin** — yetishmayotgan/noto'g'ri maydon. | `getMessage()` |
| `OctoApiException` | OCTO nolga teng bo'lmagan `error` kodi bilan javob berdi. | `errorCode()`, `error()`, `errMessage()`, `apiMessageForDevelopers()` |
| `OctoNetworkException` | API'ga ulanib bo'lmadi (ulanish/o'qish xatosi, timeout, 5xx/429). | `getCause()` |
| `OctoException` | Asosiy tur — yuqoridagilarning barchasini qayta ishlash uchun shuni tuting (catch). | — |

```java
try {
    octo.payments().create(request);
} catch (OctoValidationException e) {
    // so'rovingizdagi xato — tuzating va qayta urinmang
} catch (OctoApiException e) {
    if (e.error() == OctoError.WRONG_SECRET) { ... }
    log.warn("OCTO error {}: {}", e.errorCode(), e.errMessage());
} catch (OctoNetworkException e) {
    // vaqtinchalik — quyidagi xavfsiz qayta urinish (safe-retry) shabloniga qarang
}
```

### Hujjatlashtirilgan xato kodlari (`OctoError`)

| Kod | Enum | Ma'nosi |
|---|---|---|
| 1 | `DATA_FORMAT` | Ma'lumot formati xatosi |
| 2 | `WRONG_SECRET` | Avtorizatsiya xatosi / noto'g'ri secret |
| 4 | `INTERNAL` | OCTO ichki servis xatosi |
| 5 | `TOKEN_NOT_FOUND` | Karta tokeni topilmadi |
| 6 | `TOKEN_NOT_ACTIVE` | Karta tokeni faol holatda emas |
| 17 | `SMS_RESEND_LIMIT` | SMS qayta yuborishning maksimal urinishlariga yetildi |
| 20 | `TOKEN_EXISTS` | Bu karta uchun faol/kutilayotgan token allaqachon mavjud |
| 22 | `WRONG_REFUND_AMOUNT` | Qaytarish (refund) summasi noto'g'ri |
| *(boshqa har qanday)* | `UNKNOWN` | Hujjatlashtirilmagan kod — raqamli qiymat hali ham `errorCode()` da bor |

`OctoError.fromCode(int)` hech qachon istisno tashlamaydi; noma'lum kodlar `UNKNOWN` ga moslanadi.

### Karta rad etish sabablarini dekodlash (`DeclineReason`)

Karta rad etilganda OCTO protsessor kodini chiqaradi. Uni odamlar uchun dekodlang:

```java
import io.github.davlatov284.octo.model.*;

DeclineReason.fromCode(CardVendor.HUMO, 116)
        .ifPresent(r -> log.info("Declined: {}", r.description()));
// → "Decline: Not sufficient funds"
```

`fromCode(vendor, code)` `Optional` qaytaradi (noma'lum kodlar uchun bo'sh); to'liq Humo (100–130) va Uzcard jadvallari ichiga joylangan (bundled).

### Avtomatik qayta urinishlar yo'q

Kutubxona o'zgartiruvchi (mutating) chaqiruvni (create, capture, refund, pay) o'z-o'zidan **hech qachon** qayta bajarmaydi — to'lovni qayta yuborish mijozdan ikki marta pul yechishi mumkin. `OctoNetworkException` dan keyin siz qaror qabul qilasiz. Xavfsiz shablon: `shop_transaction_id` ingiz `build()` vaqtida o'rnatiladi va yuborishingizdan **oldin** o'qilishi mumkin, shu sababli OCTO'dan aslida nima sodir bo'lganini so'rashingiz mumkin.

```java
CreatePaymentRequest req = CreatePaymentRequest.builder()
        .amount(amount, Currency.UZS)
        .description("Order")
        .build();
String txnId = req.shopTransactionId();   // yuborishdan OLDIN ma'lum

try {
    octo.payments().create(req);
} catch (OctoNetworkException e) {
    // Ko'r-ko'rona qayta urinmang. Avval OCTO'dan to'lov mavjudligini so'rang.
    // Eslatma: hech qachon yaratilmagan shop_transaction_id uchun OCTO'ning javobi
    // hujjatlashtirilmagan — bu UNKNOWN status yoki OctoApiException bo'lishi mumkin.
    try {
        PaymentStatusInfo info = octo.payments().status(txnId);   // status() ni qayta urinish xavfsiz
        if (info.status() == PaymentStatus.UNKNOWN) {
            octo.payments().create(req);   // xuddi shu txnId bilan qayta yuborish xavfsiz
        }
    } catch (OctoApiException notFound) {
        octo.payments().create(req);       // OCTO bunday tranzaksiya yo'q deb xabar berdi
    }
}
```

---

## Integratsiyangizni sinash

- **Test rejimidan foydalaning.** `octo.test: true` (Spring) yoki `.testMode(true)` (oddiy Java) ni o'rnating. Shunda har bir to'lov `"test": true` bilan yaratiladi. Hozircha **OCTO'ning umumiy ochiq sandbox URL'i yo'q** — test tranzaksiyalari xuddi shu host orqali, test deb belgilangan holda o'tadi.
- **Unit testlarda API'ni mock qiling.** Host shunchaki `octo.base-url` / `.baseUrl(...)` bo'lgani uchun, klientni lokal mock serverga yo'naltiring. Kutubxonaning o'z testlari [WireMock](https://wiremock.org) dan foydalanadi; siz ham shunday qilishingiz mumkin:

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
        .baseUrl(wm.baseUrl())                 // ← klientni WireMock'ga yo'naltiring
        .defaultNotifyUrl("https://shop/cb")
        .build();

Payment p = octo.payments().create(/* ... */);
// p.payUrl(), p.status(), ... ga nisbatan tekshiring (assert)
```

Spring Boot testida `octo.base-url` ni mock serverning URL'iga xuddi shu tarzda o'rnating.

---

## FAQ (Tez-tez so'raladigan savollar)

**Menga PCI DSS sertifikati kerakmi?**
Hostlangan-sahifa oqimi uchun emas — mijoz kartani OCTO'ning sahifasida kiritadi, shu sababli serveringiz hech qachon PAN'ni ko'rmaydi. Sizga PCI DSS faqat **host-to-host** oqimi uchun kerak (yalang'och PAN bilan `cards().payWithCard(...)` / `bind(...)`). Shubha bo'lsa, `Payment.payUrl()` dan foydalaning.

**Nega `failed` to'lov statusi yo'q?**
OCTO'ning kanonik status ro'yxatida (`statuses.html`) aniq beshta qiymat bor: `created`, `wait_user_action`, `waiting_for_capture`, `succeeded`, `canceled`. OCTO'ning boshqa sahifalari ikki bosqichli/`set_accept` kontekstlarida `failed` va `pending` ni eslatadi, shu sababli kutubxona `FAILED` va `PENDING` ni ham o'z ichiga oladi. U tanimaydigan har qanday narsa `PaymentStatus.UNKNOWN` ga moslanadi (hech qachon istisno emas), va yalang'och API satri har doim `rawStatus()` orqali mavjud. Muhim tarmoqlar (branch) uchun faqat enum'ga qarab tanlamang — `rawStatus()` ni ham log qiling.

**Ikki bosqichli ushlab turish (hold) muddati tugashidan oldin qancha davom etadi?**
OCTO hujjatlari bu yerda **bir-biriga zid keladi** (ba'zi sahifalar ~30 daqiqani nazarda tutadi, boshqalari 7 yoki 30 kunni eslatadi). Kutubxona hech qanday qiymatni taxmin qilmaydi. **Haqiqiy ushlab turish (hold) muddatini OCTO bilan tasdiqlang va har qanday hujjatlashtirilgan raqamga tayanmasdan, tezda yeching (capture) yoki bekor qiling.**

**O'rnatilgan controller o'rniga o'zimning webhook controllerimdan foydalansam bo'ladimi?**
Ha. O'rnatilgan endpoint'ni o'chirish uchun `octo.webhook.enabled: false` ni o'rnating, keyin avtomatik sozlangan `OctoWebhookProcessor`ni o'z controlleringizga inject qiling:

```java
@RestController
class MyWebhook {
    private final OctoWebhookProcessor processor;   // hali ham avtomatik sozlangan

    MyWebhook(OctoWebhookProcessor processor) { this.processor = processor; }

    @PostMapping("/my/octo")
    ResponseEntity<String> handle(@RequestBody String body) {
        WebhookResponse r = processor.process(body);
        return ResponseEntity.status(r.status()).body(r.body());
    }
}
```

`OctoWebhookProcessor` bean'i sizda `OctoPaymentHandler` bean'i bo'lganda avtomatik yaratiladi.

**`OctoClient` thread-safe (oqimlarga xavfsiz)mi?**
Ha. Har bir do'kon uchun bitta nusxa quring va uni oqimlar bo'ylab qayta ishlating.

---

## OCT To'lovlar (kartaga pul o'tkazish — B2C)

Yuqoridagilarning hammasi mijozdan pul **oladi**. **OCT** esa buning aksini qiladi: u qabul qiluvchining **Humo** yoki **Uzcard** kartasiga pul **jo'natadi**. Bu kreditli o'tkazma (to'lov / payout) amali — istalgan kartaga qaytarish (refund), cashback, marketplace sotuvchilari bilan hisob-kitob, yutuqlar, gig-ishchilarga to'lovlar. Sizga faqat qabul qiluvchining **karta raqami (PAN)** kerak; qabul qiluvchi hech qanday sahifaga kirmaydi va hech narsani tasdiqlamaydi.

To'lov ikki bosqichli, so'rab-turishga (polling) asoslangan oqim — bu yerda **webhook yo'q**:

```
1. octo.payouts().init(...)   → ma'lumotlarni tekshiradi, octoPayoutUUID qaytaradi (status CHECKED)
2. octo.payouts().execute(uuid) → pulni haqiqatan o'tkazadi (status PENDING)
3. octo.payouts().status(uuid)  → SUCCEEDED / FAILED bo'lguncha so'rab turing
```

To'lovlar **alohida** OCT API'sidan foydalanadi — uning o'z login/parol'i va qisqa muddatli JWT'si bor; kutubxona bu tokenni siz uchun oladi va yangilab turadi (quyiga qarang).

### 1. `application.yml` da to'lov ma'lumotlarini sozlash

OCTO sizga to'lov uchun **login** va **parol** beradi (do'kon maxfiy kalitidan farqli). `octo.payout` blokini qo'shing:

```yaml
octo:
  shop-id: 242
  secret: ${OCTO_SECRET}
  payout:
    login: ${OCTO_PAYOUT_LOGIN}
    password: ${OCTO_PAYOUT_PASSWORD}
    base-url: https://secure.octo.uz        # login / init / execute uchun host
    checkout-url: https://secure.octo.uz     # payout_info (status) uchun host
    token-refresh-margin: 60s
```

| Xususiyat | Tur | Standart | Tavsif |
|---|---|---|---|
| `octo.payout.login` | String | — (to'lovlar uchun majburiy) | OCT Payouts API login'i (JWT olish uchun ishlatiladi). |
| `octo.payout.password` | String | — (to'lovlar uchun majburiy) | OCT Payouts API paroli. Uni faqat server tomonida saqlang. |
| `octo.payout.base-url` | String | `https://secure.octo.uz` | `login`, `init` va `execute` uchun host. |
| `octo.payout.checkout-url` | String | `https://secure.octo.uz` | `payout_info` uchun host (`status(...)` chaqiruvi). |
| `octo.payout.token-refresh-margin` | Duration | `60s` | JWT'ni uning 30 daqiqalik amal qilish muddati tugashidan shuncha vaqt oldin yangilash. |

> **To'lov host'larini OCTO bilan tasdiqlang.** PDF spetsifikatsiyasi to'lov host'larini o'rin egallovchi (placeholder) sifatida qoldiradi, shu sababli `base-url`/`checkout-url` standart bo'yicha to'lovlar host'iga (`https://secure.octo.uz`) o'rnatiladi. Ishga tushirishdan oldin haqiqiy to'lov endpoint'larini OCTO bilan tekshiring va agar ular farq qilsa, shu ikki kalitni o'zgartiring (override).

Oddiy Java'da shu sozlamalar `OctoClient.builder()` da mavjud: `payoutLogin`, `payoutPassword`, `payoutBaseUrl`, `payoutCheckoutUrl`, `payoutTokenRefreshMargin(Duration)`. `octo.payouts()` dan foydalanish uchun faqat `payoutLogin`/`payoutPassword` majburiy.

### 2. To'lov jo'natish

```java
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.payout.*;
import java.math.BigDecimal;

PayoutInit init = octo.payouts().init(InitPayoutRequest.builder()
        .recipient(RecipientData.builder()
                .lastName("ISAKOV").firstName("ISA")
                .pan("9860090101437334").expiry(CardExpiry.of(28, 8))   // YYMM, bu yerda 2028-yil avgust
                .pinfl("30906996070038").birthDate("22.03.2000")        // ixtiyoriy
                .build())
        .sender(SenderData.builder()
                .lastName("ISAKOV").firstName("ISA").pinfl("12345678912345")
                .build())
        .amount(new BigDecimal("1000"), Currency.UZS)
        .cardType(CardVendor.HUMO)                                       // HUMO yoki UZCARD
        .productId("deal_1212")
        .description("Payout for deal_1212")
        .build());

// init.octoPayoutUUID() 30 daqiqa amal qiladi — shu oraliqda execute qiling.
if (init.status() == PayoutStatus.CHECKED) {
    Payout payout = octo.payouts().execute(init.octoPayoutUUID());

    // Webhook yo'q — yakuniy natija kerak bo'lganda statusni so'rab turing:
    Payout latest = octo.payouts().status(init.octoPayoutUUID());
    if (latest.status() == PayoutStatus.SUCCEEDED) {
        // pul yetkazildi — latest.maskedPan(), latest.payoutTime() to'ldirilgan
    }
}
```

Keyinroq `execute` va `status` qila olishingiz uchun `init.octoPayoutUUID()` (va o'zingizning `init.shopTransactionId()` — uni qoldirsangiz avtomatik yaratiladi) ni saqlab qo'ying.

### 3. Token siz uchun boshqariladi

Siz `login`/`password` ni sozlaysiz; kutubxona birinchi chaqiruvda 30 daqiqalik JWT'ni oladi, uni keshlaydi va amal qilish muddati tugashidan `token-refresh-margin` oldin qayta login qiladi (va agar OCTO eskirgan tokenni `104` xatosi bilan rad etsa, yana avtomatik). Siz hech qachon bearer sarlavhasini (header) ko'rmaysiz. Diagnostika uchun xom token kerak bo'lsa, `octo.payouts().login()` bir martalik login bajaradi va `PayoutToken` qaytaradi.

### 4. Katta to'lovlar — `detailSenderData`

Ma'lum chegaradan yuqorida OCTO jo'natuvchining shaxsini tasdiqlovchi hujjatini talab qiladi. `.senderDocument(...)` orqali `SenderDocument` biriktiring; u mavjud bo'lsa, **har bir** maydon majburiy:

```java
InitPayoutRequest.builder()
        // ... recipient / sender / amount / cardType / productId / description ...
        .senderDocument(SenderDocument.builder()
                .nationality("UZB")                    // alpha-3 ISO 3166
                .docType(DocType.PASSPORT)             // PASSPORT, DRIV_LIC, INS_POL, ID_CARD
                .seriesNumber("AB1234567")
                .docExpires("04.10.2026")              // dd.MM.yyyy
                .birthDate("03.10.2000")               // dd.MM.yyyy
                .build())
        .build();
```

Chegara Uzcard uchun **36 BRV** va Humo uchun **50 BRV**. Chegaradan past bo'lsa hujjatni qoldiring; yuqori bo'lsa uni bering. Agar OCTO uni talab qilsa-yu, u yo'q bo'lsa, `init` `210` (`DETAIL_SENDER_DATA_REQUIRED`) xatosi bilan muvaffaqiyatsiz tugaydi.

> **BRV qiymati vaqt o'tishi bilan o'zgaradi** (u qonun bilan davriy ravishda qayta belgilanadi), shu sababli kutubxona uni qattiq kiritib (hard-code) qo'ymaydi va chegarani siz uchun hisoblamaydi. Joriy BRV'ni o'zingiz kuzatib boring va `detailSenderData` ni qachon jo'natishni o'zingiz hal qiling, yoki shunchaki `210` xatosiga javoban hujjatni biriktirib qayta urinib ko'ring.

### 5. To'lov statuslari (`PayoutStatus`)

`PayoutStatus.fromApi(...)` bag'rikeng — tanilmagan qiymat `UNKNOWN` ga o'tadi (hech qachon exception emas) va xom matn `rawStatus()` da qoladi.

| Status | Ma'nosi |
|---|---|
| `INIT` | Boshlangan, hali tekshirilmagan. |
| `CHECKED` | Tekshiruvdan o'tdi — `init` muvaffaqiyatli bo'ldi va to'lov `execute` ga tayyor. |
| `PENDING` | Ishlovga jo'natildi, protsessor javobini kutmoqda. |
| `SUCCEEDED` | To'lov yakunlandi — pul yetkazildi. |
| `FAILED` | To'lov bekor qilindi yoki rad etildi. |
| `UNRESOLVED` | Yakuniy natija vaqtincha aniqlanmagan. `status(...)` ni so'rab turishda davom eting; OCTO uni keyinroq yangilaydi. Agar bu davom etsa, `octoPayoutUUID` ni OCTO qo'llab-quvvatlash xizmatiga ayting. |
| `UNKNOWN` | Kutubxonaning bu versiyasi tanimaydigan status qiymati — `rawStatus()` ni tekshiring. |

### 6. Xatoliklarni qayta ishlash

To'lov API'sining rad etishlari hamma joyda ishlatiladigan o'sha `OctoApiException` sifatida namoyon bo'ladi. Raqamli `errorCode()` ni `PayoutError.fromCode(...)` yordamida tipizatsiyalangan to'lov enum'iga aylantiring:

```java
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.payout.PayoutError;

try {
    PayoutInit init = octo.payouts().init(request);
    // ...
} catch (OctoApiException e) {
    PayoutError code = PayoutError.fromCode(e.errorCode());   // tipizatsiyalangan kod; yangi kodlar uchun UNKNOWN
    if (code == PayoutError.DETAIL_SENDER_DATA_REQUIRED) {
        // .senderDocument(...) bilan qayta init qiling
    }
    // Limit-xizmati rad etishlari (601) uchun e.errDescription() tushunarli tafsilotni olib yuradi:
    log.warn("Payout rejected {} ({}): {}", e.errorCode(), code, e.errDescription());
}
```

Keng tarqalgan to'lov kodlari (`PayoutError.fromCode(int)` hech qachon exception tashlamaydi; ro'yxatda yo'q kodlar `UNKNOWN` ga o'tadi):

| Kod | Enum | Ma'nosi |
|---|---|---|
| 104 | `INVALID_MERCHANT_SECRET` | Autentifikatsiya/token rad etildi (kutubxona qayta login'dan keyin buni bir marta avtomatik qayta uradi). |
| 201 | `INVALID_AMOUNT` | Summa bu merchant/valyuta uchun yaroqsiz. |
| 203 | `INVALID_EXP` | Qabul qiluvchi kartasining amal qilish muddati yaroqsiz. |
| 210 | `DETAIL_SENDER_DATA_REQUIRED` | Summa BRV chegarasidan yuqori — `senderDocument` biriktiring. |
| 213 | `PAYOUT_NOT_FOUND` | Bu `octoPayoutUUID` uchun to'lov topilmadi. |
| 214 | `PAYOUT_TTL_EXPIRED` | `init` UUID'i 30 daqiqadan eski — qayta `init` qiling. |
| 601 | `LIMIT_VALIDATION_FAILED` | Limit xizmati uni rad etdi; sababni `errDescription()` dan o'qing. |
| 900 | `SYSTEM_ERROR` | OCT ichki xatosi — keyinroq qayta urinib ko'ring yoki OCTO bilan bog'laning. |

> Eslatma: `Payout.errorCode()` (`String`) — bu OCTO'ning qo'llab-quvvatlash xizmatiga aytiladigan *ichki* ishlov kodi — u `OctoApiException.errorCode()` (siz `PayoutError.fromCode` ga beradigan `int` konvert kodi) bilan **bir xil emas**.

### 7. Cheklovlar

- **Faqat PAN.** To'lovlar xom karta raqamiga yo'naltiriladi; token asosidagi to'lov yo'q. (Siz qabul qiluvchining PAN'ini olasiz, saqlangan karta tokenini emas.)
- **Faqat Humo / Uzcard.** `cardType` `CardVendor.HUMO` yoki `CardVendor.UZCARD` bo'lishi shart. `BANK_CARD` (Visa/MasterCard) har qanday HTTP chaqiruvidan oldin `build()` paytida rad etiladi.
- **30 daqiqalik init TTL.** `init` qaytargan `octoPayoutUUID` **30 daqiqa** amal qiladi; shu oraliqda `execute(...)` ni chaqiring, aks holda OCTO `214` (`PAYOUT_TTL_EXPIRED`) xatosini qaytaradi va siz qayta `init` qilishingiz kerak.

---

## Litsenziya

[MIT Litsenziyasi](LICENSE) ostida chiqarilgan.
