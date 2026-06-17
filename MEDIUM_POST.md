# OCTO to'lov tizimini Java/Spring Boot loyihangizga 10 daqiqada ulang

O'zbekistonda to'lov integratsiyasini bir marta yozgan har bir backend dasturchi buni biladi: eng qiyini "To'lash" tugmasi emas. Eng qiyini — o'sha tugma ortidagi o'nlab kichik tafsilotlar.

## Muammo

Tasavvur qiling: yangi loyihada to'lov kerak. Provayderning hujjatlarini ochasiz va sizni "yalang'och" API kutib oladi. JSON so'rovlarini qo'lda yig'asiz, har bir so'rovga `shop_id` va maxfiy kalitni (secret) qo'lda joylashtirasiz, `init_time`ni Toshkent vaqtida formatlaysiz, tranzaksiya uchun UUID generatsiya qilasiz.

Keyin javob keladi — va u konvertga (envelope) o'ralgan: `{"error": 0, "data": {...}}`. Demak, har bir javobni ochib, `error` kodini tekshirib, kerakli maydonni ichidan sug'urib olishingiz kerak. Maydonlar nomlari ham bir xil emas: ba'zilari `snake_case`, ba'zilari `camelCase`, bittasi esa to'g'ridan-to'g'ri xato yozilgan — `peyedTime`. Karta amal qilish muddati `YYMM` formatida, payment UUID maydoni esa katta harf bilan — `octo_payment_UUID`.

Bu hali boshlanishi. Endi natijani qabul qilish kerak. OCTO sizning webhook'ingizga **uchta turli xil** payload yuboradi: oddiy status xabarnomasi, ikki bosqichli to'lov uchun capture so'rovi va karta tokeni natijasi. Uchalasi ham boshqacha shaklda, boshqacha autentifikatsiya bilan va boshqacha javob talab qiladi. Status xabarnomasi `sha1` imzo bilan keladi — uni tekshirish kerak. Capture so'rovi sizning secret'ingizni qaytaradi — uni solishtirish kerak. Token callback esa umuman autentifikatsiya qilinmagan — uni o'zingiz himoyalashingiz shart.

Uzcard va Humo kartalari uchun OTP zanjiri bor: kod yuborish, qayta yuborish, urinishlarni sanash. Visa/MasterCard uchun 3‑D Secure yo'naltirishi. Va bularning hammasini har bir yangi loyihada qaytadan yozasiz.

Bu maqola shu og'riqni yo'qotadigan kutubxona haqida.

## OCTO nima?

[OCTO](https://octo.uz) — O'zbekistondagi to'lov provayderi. U mahalliy kartalarni (**Uzcard**, **Humo**) va xalqaro kartalarni (**Visa**, **MasterCard**) qabul qiladi. Pul olishning ikki yo'li bor:

- **Hostlangan to'lov sahifasi (tavsiya etiladi).** Siz to'lov yaratasiz, OCTO sizga URL beradi, siz mijozni o'sha yerga yo'naltirasiz. Mijoz karta ma'lumotlarini OCTO'ning sahifasida kiritadi — serveringiz hech qachon yalang'och karta raqamiga tegmaydi, demak sizga PCI DSS sertifikati kerak emas.
- **Host-to-host oqimi.** Karta raqamini o'z sahifangizda yig'ib, OCTO'ga o'zingiz yuborasiz. Bu PCI DSS sertifikatini va OTP/3‑D Secure zanjirini talab qiladi.

Bu kutubxona kim uchun? O'zbekistonda to'lov qabul qiladigan, Java 21 yoki Spring Boot 3 da yozadigan har qanday dasturchi uchun: do'konlar, SaaS, marketplace, obuna xizmatlari.

## Kutubxona nima qiladi?

Kutubxonaning butun falsafasi bitta jumlada: **OCTO API'sining "yalang'och" ko'rinishini bilishingiz shart emas.** Bog'liqlikni (dependency) qo'shasiz, ma'lumotlaringizni (credentials) bitta joyga yozasiz, bitta interfeysni amalga oshirasiz — qolgan hamma narsa ko'rinmas tarzda hal qilinadi.

Aniq nimalar hal qilinadi:

| OCTO'ning o'ziga xosligi | Kutubxona nima qiladi |
|---|---|
| Har so'rovga `shop_id` + maxfiy kalit (secret) | Bir marta sozlaysiz, har so'rovga avtomatik joylaydi |
| `init_time` Toshkent vaqtida | Avtomatik generatsiya qiladi |
| Tranzaksiya UUID'lari | Avtomatik mint qiladi (`build()` vaqtida — qulashga chidamli) |
| Javob konverti `{"error":0,"data":{...}}` | Avtomatik ochadi, `error` kodini tekshiradi |
| Aralash `snake_case` / `camelCase` maydonlar | Java POJO'larga moslaydi |
| `peyedTime` xato yozuvi | Kutubxona ichida hal qilingan |
| `YYMM` karta amal qilish muddati | `CardExpiry.of(26, 12)` |
| `octo_payment_UUID` (katta harf) | `payment.uuid()` |
| 3 xil webhook turi (status / capture / token) | Marker maydonlari bo'yicha avtomatik ajratadi |
| `sha1(unique_key + uuid + status)` imzo | Avtomatik tekshiradi, mos kelmasa `403` |
| Capture'da secret'ni qaytarish | Doimiy vaqtda (constant time) solishtiradi |
| Status xabarnomasini API orqali qayta tasdiqlash | Avtomatik qiladi (sozlanadi) |
| OTP zanjiri, 3‑D Secure yo'naltirishi | Tayyor metodlar bilan o'raydi |

Boshqacha aytganda: siz biznes mantig'ingizni yozasiz, kutubxona esa OCTO'ning barcha tafsilotlarini ko'tarib yuradi.

Bu tafsilotlarning har biri o'z-o'zicha kichik ko'rinadi, lekin ularning yig'indisi aynan integratsiyani uzoq va xatoga moyil qiladigan narsadir. `init_time`ni noto'g'ri vaqt mintaqasida yuborsangiz — to'lov rad etiladi. Konvertning `error` kodini tekshirishni unutsangiz — muvaffaqiyatsiz to'lovni muvaffaqiyatli deb hisoblaysiz. Token callback'ini autentifikatsiya qilmasangiz — xavfsizlik teshigi ochasiz. Kutubxona shu o'nlab "kichik" qarorlarni siz uchun, sinovdan o'tgan holda qabul qiladi. Va u ikki ko'rinishda keladi: `octo-core` — istalgan Java 21 ilovasi uchun freymvorkdan mustaqil klient, hamda `octo-spring-boot-starter` — Spring Boot 3 uchun avtomatik sozlash va tayyor webhook endpoint.

## Oldin / keyin

Eng yaxshi tushuntirish — kod. Mana, **"oldin"** — to'g'ridan-to'g'ri HTTP bilan to'lov yaratish:

```java
// Qo'lda: credentials'ni joylash, UUID generatsiya qilish, init_time'ni Toshkent vaqtida formatlash
String body = """
    {
      "octo_shop_id": 12345,
      "octo_secret": "%s",
      "shop_transaction_id": "%s",
      "auto_capture": true,
      "init_time": "%s",
      "total_sum": 50000,
      "currency": "UZS",
      "description": "Order #42",
      "notify_url": "https://shop.uz/api/octo/callback"
    }""".formatted(secret, UUID.randomUUID(), tashkentNow());

HttpResponse<String> resp = http.send(HttpRequest.newBuilder()
        .uri(URI.create("https://secure.octo.uz/prepare_payment"))
        .header("Content-Type", "application/json")
        .POST(HttpRequest.BodyPublishers.ofString(body))
        .build(), HttpResponse.BodyHandlers.ofString());

// Konvertni (envelope) qo'lda ochish va xatoni tekshirish
JsonNode root = mapper.readTree(resp.body());
if (root.get("error").asInt() != 0) {
    throw new RuntimeException(root.path("errMessage").asText());
}
JsonNode data = root.get("data");
String payUrl = data.get("octo_pay_url").asText();
String uuid = data.get("octo_payment_UUID").asText();   // diqqat: UUID katta harf bilan
```

Va mana **"keyin"** — xuddi shu natija, kutubxona bilan:

```java
Payment payment = octo.payments().create(CreatePaymentRequest.builder()
        .shopTransactionId(orderId)
        .amount(new BigDecimal("50000"), Currency.UZS)
        .description("Order #42")
        .build());

String payUrl = payment.payUrl();
String uuid = payment.uuid();
```

Konvert yo'q, qo'lda JSON yo'q, `init_time` yo'q, xato yozuvlarni eslab qolish yo'q. Va eng muhimi — bu kodda xato qilish ancha qiyin.

## To'liq integratsiya

Endi Spring Boot loyihasiga to'liq ulashni ko'rib chiqamiz. Beshta qadam.

### 1. Bog'liqlikni (dependency) qo'shing

```xml
<dependency>
    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

Starter avtomatik sozlangan `OctoClient`, `OctoWebhookProcessor` va webhook controllerini olib keladi. Java 21 yoki undan yangirog'i talab qilinadi.

### 2. `application.yml` da ma'lumotlarni (credentials) sozlang

OCTO merchant kabinetida ro'yxatdan o'tganingizda **shop ID** va **maxfiy kalit** olasiz:

```yaml
octo:
  shop-id: 12345
  secret: ${OCTO_SECRET}          # maxfiy kalitni manba nazoratidan (source control) tashqarida saqlang
  test: true                       # ishlab chiqish vaqtida test tranzaksiyalarini yarating
  notify-url: https://shop.uz/api/octo/callback   # OCTO webhook'larni qayerga yuboradi
  return-url: https://shop.uz/payment/done         # mijoz to'lovdan keyin qayerga tushadi
```

`notify-url` majburiy — OCTO buni talab qiladi. Starter `/api/octo/callback` manzilida webhook endpoint'ini avtomatik ro'yxatdan o'tkazadi; `notify-url`ni shunga yo'naltiring.

### 3. To'lov yarating

```java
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

### 4. Natijani qabul qiling — bitta interfeysni amalga oshiring

`OctoPaymentHandler`ni amalga oshiradigan **bitta** `@Component` yarating. Starter uni avtomatik topadi va har bir webhook'ni unga yo'naltiradi. Barcha metodlar standart qiymatga ega, shu sababli faqat kerakligini qayta yozing (override):

```java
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
}
```

Diqqat qiling: **controller yo'q, imzo kodi yo'q, JSON parsing yo'q.** Kutubxona uchta webhook turini o'zi ajratadi, har birini autentifikatsiya qiladi va OCTO kutadigan aniq javobni qaytaradi. Sizning ishingiz — `markPaid` ni idempotent qilish. OCTO callback'larni qayta yuborganligi sababli, allaqachon to'langan buyurtmani yana to'langan deb belgilash zararsiz bo'lishi shart. `shop_transaction_id` bilan himoyalaning.

### 5. Test rejimida sinang

`octo.test: true` o'rnatilganda har bir to'lov test tranzaksiyasi sifatida yaratiladi. Unit testlar uchun klientni lokal mock serverga yo'naltiring — host shunchaki sozlanadigan parametr (`baseUrl` yoki Spring uchun `octo.base-url`) bo'lgani uchun, uni [WireMock](https://wiremock.org) ga qaratib qo'yish kifoya:

```java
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
```

Tamom. Bu beshta qadam — to'liq ishlaydigan integratsiya.

Bir narsani alohida ta'kidlash kerak: kutubxona o'zgartiruvchi (mutating) chaqiruvni — `create`, `capture`, `refund` — o'z-o'zidan **hech qachon** qayta bajarmaydi, chunki to'lovni ko'r-ko'rona qayta yuborish mijozdan ikki marta pul yechishi mumkin. Tarmoq xatosi (`OctoNetworkException`) yuz berganda qarorni siz qabul qilasiz. Buning uchun xavfsiz shablon mavjud: `shop_transaction_id` `build()` vaqtida o'rnatilgani sababli, uni yuborishdan **oldin** o'qib qo'yishingiz va keyin OCTO'dan aslida nima sodir bo'lganini `status()` orqali so'rashingiz mumkin. Har bir xatolik esa tekshirilmaydigan (unchecked) `OctoException` ostida turlarga ajratilgan — `OctoValidationException` (sizning so'rovingizdagi xato, qayta urinmang), `OctoApiException` (OCTO nolga teng bo'lmagan kod qaytardi) va `OctoNetworkException` (vaqtinchalik tarmoq muammosi).

## Ikki bosqichli to'lovlar va tokenizatsiya

Kutubxona oddiy to'lovdan ko'proq narsani qoplaydi. Ikkita kuchli stsenariyni ko'rib chiqamiz.

### Ikki bosqichli to'lov: ushlab turish (hold) → yechib olish (capture)

Ba'zan mijoz to'lagandan keyingina buyurtmani tasdiqlay olasiz — masalan, omborda mahsulot borligini tekshirishingiz kerak. Buning uchun `twoStage()` ishlatiladi: pul avval **ushlab turiladi (hold)**, keyin esa siz uni **yechib olasiz (capture)** yoki **bekor qilasiz (cancel)**.

```java
Payment held = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("200000"), Currency.UZS)
        .description("Order #77")
        .twoStage()
        .build());
redirectCustomerTo(held.payUrl());
```

Mijoz to'lagach, OCTO sizdan capture qarorini `onCaptureRequired` callback orqali so'raydi:

```java
@Override
public CaptureDecision onCaptureRequired(CaptureEvent event) {
    return inventory.hasStock(event.paymentUuid())
            ? CaptureDecision.capture()    // pulni ol
            : CaptureDecision.cancel();    // ushlab turishni (hold) bo'shat
}
```

### Tokenizatsiya: kartani saqlash → keyinroq to'lash

Mijozga kartani bir marta saqlashga ruxsat berib, keyin ma'lumotlarni qayta kiritmasdan undan pul yechishingiz mumkin. Bog'lashni (binding) boshlaysiz, OCTO kichik test to'lovini olib darhol qaytaradi, token esa `onCardBound` ga asinxron yetkaziladi.

Mana bu yerda **xavfsizlik nuqtasi** bor, e'tibordan chetda qoldirmang:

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
```

Token callback OCTO tomonidan imzolanmaydi va autentifikatsiya qilinmaydi — demak webhook URL'ingizga yeta oladigan har kim soxta token yuborishi mumkin. Shuning uchun `shopTransactionId`ni o'zingiz boshlagan bog'lashlar ro'yxatiga solishtirib tekshirish **shart**. Kutubxona o'z navbatida `TokenCallback.toString()` da PAN'ni niqoblaydi, shunda tasodifiy log satri to'liq karta raqamini sizdirib qo'ymaydi.

Saqlangan token bilan keyinroq to'lash juda oddiy:

```java
Payment p = octo.payments().create(CreatePaymentRequest.builder()
        .amount(new BigDecimal("75000"), Currency.UZS)
        .description("Repeat order")
        .build());

PaymentConfirmation conf = octo.cards().payWithToken(
        p.uuid(), savedCardToken, PaymentMethod.UZCARD, "client@mail.com");
```

## OCT To'lovlar — kartaga pul o'tkazish

Yuqoridagi hamma narsa mijozdan pul **oladi**. Ba'zan esa buning aksi kerak bo'ladi — pulni kartaga **chiqarish**. OCT To'lovlar aynan shuni qiladi: u qabul qiluvchining **Humo** yoki **Uzcard** kartasiga to'g'ridan-to'g'ri pul jo'natadi. Bu kreditli o'tkazma (payout) — to'lov qabul qilishning teskarisi: istalgan kartaga qaytarish (refund), cashback, marketplace sotuvchilari bilan hisob-kitob, yutuqlar yoki gig-ishchilarga haq to'lash. Sizga faqat qabul qiluvchining karta raqami (PAN) kerak — qabul qiluvchi hech qanday sahifaga kirmaydi va hech narsani tasdiqlamaydi.

Oqim uchta chaqiruvdan iborat va bu yerda webhook yo'q — natijani o'zingiz so'rab turasiz (polling): `init` ma'lumotlarni tekshiradi va `octoPayoutUUID` qaytaradi, `execute` pulni haqiqatan o'tkazadi, `status` esa yakuniy natija (`SUCCEEDED` yoki `FAILED`) kelguncha so'rab turiladi. To'lovlar alohida OCT API'sidan foydalanadi — uning o'z login/paroli va 30 daqiqalik JWT'si bor, lekin siz uni hech qachon ko'rmaysiz.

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

`init.octoPayoutUUID()` 30 daqiqa amal qiladi, shu sababli `execute` ni o'sha oraliqda chaqiring va keyingi `status` so'rovlari uchun UUID'ni saqlab qo'ying. Token, login va kerak bo'lganda qayta-login — barchasi kutubxona ichida avtomatik boshqariladi; siz hech qachon bearer sarlavhasiga (header) tegmaysiz. To'liq retsept — katta to'lovlar uchun `detailSenderData`, barcha status va xato kodlari — o'zbekcha README'ning [OCT To'lovlar bo'limida](https://github.com/davlatov284/octo-integration/blob/main/README.uz.md#oct-tolovlar-kartaga-pul-otkazish--b2c).

## Xulosa

To'lov integratsiyasi — bu konvertlarni ochish, UUID generatsiya qilish, imzolarni tekshirish va uchta webhook turini ajratish haqida bo'lmasligi kerak. Bu sizning biznes mantig'ingiz haqida bo'lishi kerak: buyurtma to'landimi, mahsulot bormi, qaytarish (refund) kerakmi.

Kutubxona aynan shuni ta'minlaydi. Siz bog'liqlikni qo'shasiz, ma'lumotlaringizni bitta joyga yozasiz, bitta interfeysni amalga oshirasiz — qolgan barchasi ko'rinmas tarzda hal qilinadi. OCTO'ning barcha o'ziga xosliklari (`peyedTime`, `YYMM`, `octo_payment_UUID`, init_time, javob konverti, imzolar, uchta callback turi) kutubxona ichida qoladi.

Va eng yaxshisi — bularni har bir yangi loyihada qaytadan yozishingiz shart emas.

### Havolalar

- **GitHub:** [github.com/davlatov284/octo-integration](https://github.com/davlatov284/octo-integration)
- **Maven Central:**

```xml
<!-- Spring Boot -->
<dependency>
    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>

<!-- yoki oddiy Java -->
<dependency>
    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-core</artifactId>
    <version>0.1.0</version>
</dependency>
```

- **To'liq hujjat (o'zbekcha):** repodagi [README.uz.md](https://github.com/davlatov284/octo-integration/blob/main/README.uz.md) — bu yerda barcha retseptlar bor: qaytarish (refund), fiskal cheklar (QR kod), host-to-host OTP zanjiri, kartaga pul o'tkazish (OCT to'lovlar), xatoliklarni qayta ishlash va FAQ.

Savol yoki taklif bo'lsa — repodagi Issues bo'limida yozing. Loyihangizga muvaffaqiyat!
