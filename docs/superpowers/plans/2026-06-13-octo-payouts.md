# OCT Payouts Module Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Add the OCTO OCT Payouts API (B2C credit-transfer to Humo/Uzcard cards) to the existing library as a new `io.github.davlatov284.octo.payout` package, exposed as `octo.payouts()`, with transparent auto-managed JWT auth.

**Architecture:** A new `payout` package in `octo-core` reuses the existing internal transport, JSON helpers, exception hierarchy, and model types. Payout auth (login/password/base URLs/refresh margin) lives in a NEW separate `PayoutConfig` record — the existing 12-component `OctoConfig` is left untouched to avoid breaking its many call sites. `PayoutsApi` holds a thread-safe cached JWT and fetches/refreshes it transparently. The Spring starter binds new `octo.payout.*` properties into the client builder. No webhook (payout status is polled).

**Tech Stack:** Java 21, Jackson, slf4j, JDK `java.net.http`, Spring Boot 3.4.x (starter only), JUnit 5 + AssertJ + WireMock 3 (`org.wiremock:wiremock-jetty12`), `ApplicationContextRunner` (starter tests). `java.time.Clock` for testable token expiry.

**Reference documents (read before starting):**
- Spec: `docs/superpowers/specs/2026-06-13-octo-payouts-design.md`
- API reference: `docs/api/octo-payouts-spec.md` (merged from `docs/api/oct-payouts-uzcard-humo.pdf`)
- Existing v0.1.0 patterns to mirror: `octo-core/.../payment/PaymentsApi.java`, `.../payment/CreatePaymentRequest.java`, `.../internal/OctoHttpTransport.java`, `.../OctoClient.java`.

## Global Constraints

- Java 21 (`maven.compiler.release=21`), package root `io.github.davlatov284.octo`, groupId `io.github.davlatov284`.
- Version: bump all modules `0.1.0` → `0.2.0` (Task 1). Additive/backward-compatible — no existing public payments API changes.
- No Lombok. Records where possible; hand-written builders for request DTOs (mirror `CreatePaymentRequest`).
- Every enum parsed from an API response has an `UNKNOWN` fallback and never throws on unknown values; the raw string is kept alongside.
- All request JSON built as Jackson `ObjectNode` with explicit field names (payouts uses **camelCase**: `octoShopId`, `octoSecret`, `shopTransactionId`, etc. — NOT the payments snake_case).
- Money/amount fields serialized via `OctoJson.write(...)` (plain BigDecimal, no scientific notation) — never `ObjectNode.toString()`.
- English Javadoc on every public type/method as written.
- Run all Maven commands from repo root `/home/kali/IdeaProjects/paymentLibraries/octo`. WireMock dependency is `org.wiremock:wiremock-jetty12` (Boot 3.4 pins Jetty 12).
- Tests use a Clock for time: `PayoutsApi` accepts an injectable `java.time.Clock` (package-private ctor) defaulting to `Clock.systemUTC()`.

---

## File Structure

```
pom.xml                                  version 0.1.0 → 0.2.0 (+ dependencyManagement octo-core pin)
octo-core/pom.xml                        inherits version (parent ref → 0.2.0)
octo-spring-boot-starter/pom.xml         inherits version (parent ref → 0.2.0)
octo-core/src/main/java/io/github/davlatov284/octo/
├── OctoClient.java                      MODIFY: + payout builder fields, payouts() accessor, PayoutConfig wiring
├── exception/OctoApiException.java      MODIFY: + errDescription field/accessor (additive 4-arg ctor)
├── internal/OctoHttpTransport.java      MODIFY: + postWithBearer/getWithBearer/postNoAuth; checkEnvelope reads errDescription
├── payout/
│   ├── PayoutConfig.java                record(login, password, baseUrl, checkoutUrl, tokenRefreshMargin)
│   ├── PayoutStatus.java                enum INIT/CHECKED/PENDING/SUCCEEDED/FAILED/UNRESOLVED/UNKNOWN + fromApi
│   ├── PayoutError.java                 enum (101..105,201..220,301,601,900,UNKNOWN) + code()/fromCode(int)
│   ├── DocType.java                     enum PASSPORT/DRIV_LIC/INS_POL/ID_CARD + apiValue()
│   ├── RecipientData.java               builder (recipient fields)
│   ├── SenderData.java                  builder (sender/director fields)
│   ├── SenderDocument.java              builder (ID-document block)
│   ├── InitPayoutRequest.java           builder (recipient/sender/document/amount/cardType/productId/description/language/shopTransactionId)
│   ├── PayoutInit.java                  record — /init response
│   ├── Payout.java                      record — /payout + /payout_info response
│   ├── PayoutToken.java                 record(accessToken, expiresAt) + redacting toString
│   └── PayoutsApi.java                  octo.payouts(): login / init / execute / status + token cache
└── (reuses internal/OctoJson, model/{Currency,CardVendor,CardExpiry,Language}, exception/{OctoNetworkException,OctoValidationException})

octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/
├── OctoProperties.java                  MODIFY: + nested Payout { login,password,baseUrl,checkoutUrl,tokenRefreshMargin }
└── OctoAutoConfiguration.java           MODIFY: wire octo.payout.* into builder when present

README.md / README.uz.md / MEDIUM_POST.md   MODIFY: new OCT Payouts section
```

Test files mirror main packages under `src/test/java`.

---

### Task 1: Version bump to 0.2.0

**Files:**
- Modify: `pom.xml` (parent `<version>` and the `octo-core` entry in `<dependencyManagement>`)
- Modify: `octo-core/pom.xml` (parent `<version>` ref)
- Modify: `octo-spring-boot-starter/pom.xml` (parent `<version>` ref)

**Interfaces:**
- Produces: all three modules at version `0.2.0`. Nothing code-level.

- [ ] **Step 1: Bump parent version + dependencyManagement pin**

In root `pom.xml`, change the project `<version>0.1.0</version>` (the one right after `<artifactId>octo-parent</artifactId>`) to `0.2.0`. Also in `<dependencyManagement>`, the `octo-core` dependency uses `<version>${project.version}</version>` already — confirm it does; if it hard-codes `0.1.0`, change to `0.2.0`. (Per current pom it is `${project.version}` — no change needed there.)

- [ ] **Step 2: Bump child parent-refs**

In `octo-core/pom.xml` and `octo-spring-boot-starter/pom.xml`, change the `<parent>`→`<version>0.1.0</version>` to `0.2.0`.

- [ ] **Step 3: Verify the reactor resolves**

Run: `mvn -q validate`
Expected: BUILD SUCCESS (exit 0).

- [ ] **Step 4: Commit**

```bash
git add pom.xml octo-core/pom.xml octo-spring-boot-starter/pom.xml
git commit -m "build: bump version to 0.2.0 for OCT Payouts module"
```

---

### Task 2: OctoApiException gains errDescription

**Files:**
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/exception/OctoApiException.java`
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/internal/OctoHttpTransport.java` (`checkEnvelope` only)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/exception/OctoApiExceptionTest.java` (existing — add cases)

**Interfaces:**
- Produces: `OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers)` (existing 3-arg, preserved) AND `OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers, String errDescription)` (new 4-arg). New accessor `String errDescription()` (null when absent).

- [ ] **Step 1: Add failing test cases**

Append these tests to the existing `OctoApiExceptionTest` class (keep all existing tests):

```java
    @Test
    void threeArgCtorLeavesErrDescriptionNull() {
        OctoApiException e = new OctoApiException(2, "Wrong secret", "hint");
        assertThat(e.errDescription()).isNull();
    }

    @Test
    void fourArgCtorExposesErrDescription() {
        OctoApiException e = new OctoApiException(601, "LIMIT_VALIDATION_FAILED", "", "Single limit: max 1 000 000");
        assertThat(e.errorCode()).isEqualTo(601);
        assertThat(e.errMessage()).isEqualTo("LIMIT_VALIDATION_FAILED");
        assertThat(e.apiMessageForDevelopers()).isEmpty();
        assertThat(e.errDescription()).isEqualTo("Single limit: max 1 000 000");
    }
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=OctoApiExceptionTest`
Expected: COMPILATION ERROR (`errDescription()` / 4-arg ctor not found)

- [ ] **Step 3: Implement**

Replace the body of `OctoApiException.java` with:

```java
package io.github.davlatov284.octo.exception;

/**
 * Thrown when the OCTO API answers with a non-zero {@code error} code.
 */
public final class OctoApiException extends OctoException {

    private final int errorCode;
    private final String errMessage;
    private final String apiMessageForDevelopers;
    private final String errDescription;

    public OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers) {
        this(errorCode, errMessage, apiMessageForDevelopers, null);
    }

    public OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers, String errDescription) {
        super("OCTO API error " + errorCode + (errMessage != null ? ": " + errMessage : ""));
        this.errorCode = errorCode;
        this.errMessage = errMessage;
        this.apiMessageForDevelopers = apiMessageForDevelopers;
        this.errDescription = errDescription;
    }

    /** Raw numeric error code from the API response. */
    public int errorCode() {
        return errorCode;
    }

    /** Typed error, {@link OctoError#UNKNOWN} for undocumented codes. */
    public OctoError error() {
        return OctoError.fromCode(errorCode);
    }

    /** Human-readable error text from the API ({@code errMessage}). May be null. */
    public String errMessage() {
        return errMessage;
    }

    /** Informational hint OCTO sends to integrators; may be empty or null. */
    public String apiMessageForDevelopers() {
        return apiMessageForDevelopers;
    }

    /**
     * Extra error detail, populated by the OCT Payouts API for Limit Service
     * (600-series) errors via the {@code errDescription} envelope field.
     * Null for the payment-acceptance API, which does not send it.
     */
    public String errDescription() {
        return errDescription;
    }
}
```

- [ ] **Step 4: Populate errDescription in the transport**

In `OctoHttpTransport.checkEnvelope`, change the throw inside the `octoEnvelope && errorNode.asInt() != 0` block from:

```java
            throw new OctoApiException(errorNode.asInt(), message, root.path("apiMessageForDevelopers").asText(""));
```
to:
```java
            throw new OctoApiException(errorNode.asInt(), message,
                    root.path("apiMessageForDevelopers").asText(""),
                    OctoJson.text(root, "errDescription"));
```
(`OctoJson.text` returns null when the field is absent — payments envelopes are unaffected.)

- [ ] **Step 5: Run tests to verify they pass**

Run: `mvn -q -pl octo-core test -Dtest=OctoApiExceptionTest`
Expected: PASS. Then `mvn -q -pl octo-core test -Dtest=OctoHttpTransportTest` — still PASS (no regression).

- [ ] **Step 6: Commit**

```bash
git add -A && git commit -m "feat(core): OctoApiException.errDescription for payout Limit Service errors"
```

---

### Task 3: Transport — Bearer-auth + no-auth methods

**Files:**
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/internal/OctoHttpTransport.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/internal/OctoBearerTransportTest.java`

**Interfaces:**
- Consumes: existing private `send(...)`, `checkEnvelope(...)`.
- Produces on `OctoHttpTransport`:
  - `JsonNode postWithBearer(String url, ObjectNode body, String bearerToken)` — POST `url` with `Authorization: Bearer`, NO credential injection, returns the envelope `data` node.
  - `JsonNode getWithBearer(String url, String bearerToken)` — GET with Bearer, returns `data`.
  - `JsonNode postNoAuth(String url, ObjectNode body)` — POST with no auth header (for `/lk/login`), returns `data`.
  - All take an ABSOLUTE url (payouts use a different host than `config.baseUrl()`).

- [ ] **Step 1: Write the failing test**

`OctoBearerTransportTest.java`:
```java
package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class OctoBearerTransportTest {

    private static OctoHttpTransport transport() {
        // baseUrl here is irrelevant — bearer/no-auth methods take absolute URLs
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, "https://unused.example", Language.UZ,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new OctoHttpTransport(cfg);
    }

    @Test
    void postWithBearerSetsAuthHeaderAndNoCredentials(WireMockRuntimeInfo wm) {
        stubFor(post("/api/payouts/init").willReturn(okJson("{\"error\":0,\"data\":{\"x\":1}}")));

        JsonNode data = transport().postWithBearer(wm.getHttpBaseUrl() + "/api/payouts/init",
                OctoJson.newObject().put("a", "b"), "tok-123");

        assertThat(data.path("x").asInt()).isEqualTo(1);
        verify(postRequestedFor(urlEqualTo("/api/payouts/init"))
                .withHeader("Authorization", equalTo("Bearer tok-123"))
                .withHeader("Content-Type", containing("application/json"))
                .withRequestBody(matchingJsonPath("$.a", equalTo("b")))
                .withRequestBody(notMatching("(?s).*octo_secret.*"))
                .withRequestBody(notMatching("(?s).*octoSecret.*")));
    }

    @Test
    void getWithBearerSetsAuthHeader(WireMockRuntimeInfo wm) {
        stubFor(get("/api/payouts/payout_info/abc")
                .willReturn(okJson("{\"error\":0,\"data\":{\"status\":\"SUCCEEDED\"}}")));

        JsonNode data = transport().getWithBearer(wm.getHttpBaseUrl() + "/api/payouts/payout_info/abc", "tok-9");

        assertThat(data.path("status").asText()).isEqualTo("SUCCEEDED");
        verify(getRequestedFor(urlEqualTo("/api/payouts/payout_info/abc"))
                .withHeader("Authorization", equalTo("Bearer tok-9")));
    }

    @Test
    void postNoAuthOmitsAuthHeader(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson("{\"error\":0,\"data\":{\"access_token\":\"t\"}}")));

        JsonNode data = transport().postNoAuth(wm.getHttpBaseUrl() + "/lk/login",
                OctoJson.newObject().put("login", "u").put("password", "p"));

        assertThat(data.path("access_token").asText()).isEqualTo("t");
        verify(postRequestedFor(urlEqualTo("/lk/login")).withoutHeader("Authorization"));
    }

    @Test
    void bearerErrorEnvelopeCarriesErrDescription(WireMockRuntimeInfo wm) {
        stubFor(post("/api/payouts/init").willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":601,\"errMessage\":\"LIMIT_VALIDATION_FAILED\",\"errDescription\":\"too big\",\"data\":null}")));

        assertThatThrownBy(() -> transport().postWithBearer(wm.getHttpBaseUrl() + "/api/payouts/init",
                OctoJson.newObject(), "tok"))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(601);
                    assertThat(e.errDescription()).isEqualTo("too big");
                });
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=OctoBearerTransportTest`
Expected: COMPILATION ERROR (methods don't exist)

- [ ] **Step 3: Implement — add three methods to `OctoHttpTransport`**

Insert after `getData(...)` (before `private HttpResponse<String> send`):

```java
    /** POST an absolute URL with {@code Authorization: Bearer}; no credential injection. Returns the {@code data} node. */
    public JsonNode postWithBearer(String url, ObjectNode body, String bearerToken) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(config.requestTimeout())
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + bearerToken)
                .POST(HttpRequest.BodyPublishers.ofString(OctoJson.write(body)))
                .build();
        return checkEnvelope(send(request), url).path("data");
    }

    /** GET an absolute URL with {@code Authorization: Bearer}. Returns the {@code data} node. */
    public JsonNode getWithBearer(String url, String bearerToken) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(config.requestTimeout())
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + bearerToken)
                .GET()
                .build();
        return checkEnvelope(send(request), url).path("data");
    }

    /** POST an absolute URL with no auth header (used for the payout login endpoint). Returns the {@code data} node. */
    public JsonNode postNoAuth(String url, ObjectNode body) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .timeout(config.requestTimeout())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(OctoJson.write(body)))
                .build();
        return checkEnvelope(send(request), url).path("data");
    }
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=OctoBearerTransportTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): transport Bearer-auth and no-auth methods for payouts"
```

---

### Task 4: Payout enums — PayoutStatus, PayoutError, DocType

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutStatus.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutError.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/DocType.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payout/PayoutEnumsTest.java`

**Interfaces:**
- Produces:
  - `PayoutStatus` enum: INIT, CHECKED, PENDING, SUCCEEDED, FAILED, UNRESOLVED, UNKNOWN; `static PayoutStatus fromApi(String)`.
  - `PayoutError` enum (constants below) with `int code()` and `static PayoutError fromCode(int)`.
  - `DocType` enum: PASSPORT, DRIV_LIC, INS_POL, ID_CARD; `String apiValue()`.

- [ ] **Step 1: Write the failing test**

`PayoutEnumsTest.java`:
```java
package io.github.davlatov284.octo.payout;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PayoutEnumsTest {

    @Test
    void payoutStatusMapsCanonicalValues() {
        assertThat(PayoutStatus.fromApi("INIT")).isEqualTo(PayoutStatus.INIT);
        assertThat(PayoutStatus.fromApi("CHECKED")).isEqualTo(PayoutStatus.CHECKED);
        assertThat(PayoutStatus.fromApi("PENDING")).isEqualTo(PayoutStatus.PENDING);
        assertThat(PayoutStatus.fromApi("SUCCEEDED")).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(PayoutStatus.fromApi("FAILED")).isEqualTo(PayoutStatus.FAILED);
        assertThat(PayoutStatus.fromApi("UNRESOLVED")).isEqualTo(PayoutStatus.UNRESOLVED);
    }

    @Test
    void payoutStatusIsLenientAndNeverThrows() {
        assertThat(PayoutStatus.fromApi("succeeded")).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(PayoutStatus.fromApi(" CHECKED ")).isEqualTo(PayoutStatus.CHECKED);
        assertThat(PayoutStatus.fromApi("UNKNOWN_FUTURE")).isEqualTo(PayoutStatus.UNKNOWN);
        assertThat(PayoutStatus.fromApi(null)).isEqualTo(PayoutStatus.UNKNOWN);
        assertThat(PayoutStatus.fromApi("")).isEqualTo(PayoutStatus.UNKNOWN);
    }

    @Test
    void payoutErrorMapsDocumentedCodes() {
        assertThat(PayoutError.fromCode(101)).isEqualTo(PayoutError.IP_NOT_ALLOWED);
        assertThat(PayoutError.fromCode(104)).isEqualTo(PayoutError.INVALID_MERCHANT_SECRET);
        assertThat(PayoutError.fromCode(201)).isEqualTo(PayoutError.INVALID_AMOUNT);
        assertThat(PayoutError.fromCode(210)).isEqualTo(PayoutError.DETAIL_SENDER_DATA_REQUIRED);
        assertThat(PayoutError.fromCode(213)).isEqualTo(PayoutError.PAYOUT_NOT_FOUND);
        assertThat(PayoutError.fromCode(301)).isEqualTo(PayoutError.EXTERNAL_VALIDATION_FAILED);
        assertThat(PayoutError.fromCode(601)).isEqualTo(PayoutError.LIMIT_VALIDATION_FAILED);
        assertThat(PayoutError.fromCode(900)).isEqualTo(PayoutError.SYSTEM_ERROR);
        assertThat(PayoutError.INVALID_MERCHANT_SECRET.code()).isEqualTo(104);
    }

    @Test
    void payoutErrorUnknownCodeFallsBack() {
        assertThat(PayoutError.fromCode(99999)).isEqualTo(PayoutError.UNKNOWN);
        assertThat(PayoutError.fromCode(0)).isEqualTo(PayoutError.UNKNOWN);
        assertThat(PayoutError.UNKNOWN.code()).isEqualTo(-1);
    }

    @Test
    void payoutErrorCoversAllDocumentedCodes() {
        int[] codes = {101,102,103,104,105,201,202,203,204,206,207,208,209,210,211,212,213,214,220,301,601,900};
        for (int c : codes) {
            assertThat(PayoutError.fromCode(c)).isNotEqualTo(PayoutError.UNKNOWN);
        }
    }

    @Test
    void docTypeApiValues() {
        assertThat(DocType.PASSPORT.apiValue()).isEqualTo("PASSPORT");
        assertThat(DocType.DRIV_LIC.apiValue()).isEqualTo("DRIV_LIC");
        assertThat(DocType.INS_POL.apiValue()).isEqualTo("INS_POL");
        assertThat(DocType.ID_CARD.apiValue()).isEqualTo("ID_CARD");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=PayoutEnumsTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`PayoutStatus.java`:
```java
package io.github.davlatov284.octo.payout;

import java.util.Locale;

/**
 * OCT Payout transaction status (payouts spec §4). Parsing is lenient and never
 * throws; unrecognized values map to {@link #UNKNOWN}, the raw string is kept on
 * the response object.
 */
public enum PayoutStatus {
    /** Initiated, not yet validated. */
    INIT,
    /** Validation passed (init success). */
    CHECKED,
    /** Sent to processing, awaiting response. */
    PENDING,
    /** Payout completed. */
    SUCCEEDED,
    /** Payout canceled/failed. */
    FAILED,
    /** Final result temporarily undetermined; OCTO will later update it. */
    UNRESOLVED,
    /** Any status value this library version does not know. */
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static PayoutStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toUpperCase(Locale.ROOT)) {
            case "INIT" -> INIT;
            case "CHECKED" -> CHECKED;
            case "PENDING" -> PENDING;
            case "SUCCEEDED" -> SUCCEEDED;
            case "FAILED" -> FAILED;
            case "UNRESOLVED" -> UNRESOLVED;
            default -> UNKNOWN;
        };
    }
}
```

`PayoutError.java`:
```java
package io.github.davlatov284.octo.payout;

/**
 * OCT Payout API error codes (payouts spec §5). Codes not listed map to
 * {@link #UNKNOWN}; the numeric code is always available via
 * {@code OctoApiException.errorCode()}.
 */
public enum PayoutError {
    // 100–199 authentication & access
    IP_NOT_ALLOWED(101),
    BAD_REQUEST(102),
    TOO_MANY_REQUESTS(103),
    INVALID_MERCHANT_SECRET(104),
    MERCHANT_PAYOUTS_DISABLED(105),
    // 200–299 data validation
    INVALID_AMOUNT(201),
    INVALID_CARD_DATA(202),
    INVALID_EXP(203),
    INVALID_UUID(204),
    INVALID_PAYOUT_STATUS(206),
    INVALID_PAYOUT_METHOD(207),
    INVALID_CURRENCY_FORMAT(208),
    INVALID_NATIONALITY_FORMAT(209),
    DETAIL_SENDER_DATA_REQUIRED(210),
    MERCHANT_CURRENCY_NOT_ALLOWED(211),
    UNSUPPORTED_CURRENCY(212),
    PAYOUT_NOT_FOUND(213),
    PAYOUT_TTL_EXPIRED(214),
    FIELD_VALIDATION_FAILED(220),
    // 300–399 external validation
    EXTERNAL_VALIDATION_FAILED(301),
    // 600–699 limit service
    LIMIT_VALIDATION_FAILED(601),
    // 900–999 system
    SYSTEM_ERROR(900),
    /** Any code not documented above. */
    UNKNOWN(-1);

    private final int code;

    PayoutError(int code) {
        this.code = code;
    }

    /** Numeric API error code, or -1 for {@link #UNKNOWN}. */
    public int code() {
        return code;
    }

    /** Maps a numeric API error code to the enum, falling back to {@link #UNKNOWN}. */
    public static PayoutError fromCode(int code) {
        for (PayoutError e : values()) {
            if (e != UNKNOWN && e.code == code) {
                return e;
            }
        }
        return UNKNOWN;
    }
}
```

`DocType.java`:
```java
package io.github.davlatov284.octo.payout;

/** Sender identity-document type for {@code detailSenderData.docType} (payouts spec §6). */
public enum DocType {
    /** Passport. */
    PASSPORT("PASSPORT"),
    /** Driver's licence. */
    DRIV_LIC("DRIV_LIC"),
    /** Insurance policy. */
    INS_POL("INS_POL"),
    /** ID card / national passport. */
    ID_CARD("ID_CARD");

    private final String apiValue;

    DocType(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Exact string the OCT Payouts API expects. */
    public String apiValue() {
        return apiValue;
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=PayoutEnumsTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(payout): PayoutStatus, PayoutError, DocType enums"
```

---

### Task 5: Recipient/Sender/Document DTOs + PayoutConfig

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/RecipientData.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/SenderData.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/SenderDocument.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutConfig.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payout/PayoutDtoTest.java`

**Interfaces:**
- Produces:
  - `RecipientData.builder()` → `.lastName/.firstName` (req), `.pan` (req), `.expiry(CardExpiry)` (req), `.pinfl/.birthDate/.userId/.phone/.email` (opt), `.build()`. Accessors: `lastName(), firstName(), pan(), expiry(), pinfl(), birthDate(), userId(), phone(), email()`.
  - `SenderData.builder()` → `.lastName/.firstName/.pinfl` (req), `.middleName` (opt). Accessors: `lastName(), firstName(), middleName(), pinfl()`.
  - `SenderDocument.builder()` → `.nationality/.docType(DocType)/.seriesNumber/.docExpires/.birthDate` (all req). Accessors: `nationality(), docType(), seriesNumber(), docExpires(), birthDate()`.
  - `PayoutConfig` record `(String login, String password, String baseUrl, String checkoutUrl, java.time.Duration tokenRefreshMargin)` with redacting `toString()`.
  - All builders throw `OctoValidationException` (prefix with the type name) on missing required fields.

- [ ] **Step 1: Write the failing test**

`PayoutDtoTest.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PayoutDtoTest {

    @Test
    void recipientBuildsWithRequiredAndOptional() {
        RecipientData r = RecipientData.builder()
                .lastName("ISAKOV").firstName("ISA")
                .pan("9860090101437334").expiry(CardExpiry.of(28, 8))
                .pinfl("30906996070038").birthDate("22.03.2000")
                .userId("Johnny Depp").phone("998901234567").email("client@mail.com")
                .build();
        assertThat(r.lastName()).isEqualTo("ISAKOV");
        assertThat(r.pan()).isEqualTo("9860090101437334");
        assertThat(r.expiry().toApiValue()).isEqualTo("2808");
        assertThat(r.pinfl()).isEqualTo("30906996070038");
        assertThat(r.phone()).isEqualTo("998901234567");
    }

    @Test
    void recipientRejectsMissingRequired() {
        assertThatThrownBy(() -> RecipientData.builder().firstName("ISA")
                .pan("986").expiry(CardExpiry.of(28, 8)).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("lastName");
        assertThatThrownBy(() -> RecipientData.builder().lastName("X").firstName("Y")
                .expiry(CardExpiry.of(28, 8)).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("pan");
        assertThatThrownBy(() -> RecipientData.builder().lastName("X").firstName("Y").pan("986").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("expiry");
    }

    @Test
    void senderBuildsAndValidates() {
        SenderData s = SenderData.builder()
                .lastName("ISAKOV").firstName("ISA").middleName("ISAKOVICH").pinfl("12345678912345").build();
        assertThat(s.middleName()).isEqualTo("ISAKOVICH");
        assertThat(s.pinfl()).isEqualTo("12345678912345");
        assertThatThrownBy(() -> SenderData.builder().lastName("X").firstName("Y").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("pinfl");
    }

    @Test
    void senderDocumentRequiresAllFields() {
        SenderDocument d = SenderDocument.builder()
                .nationality("UZB").docType(DocType.PASSPORT).seriesNumber("AB1234567")
                .docExpires("04.10.2026").birthDate("03.10.2000").build();
        assertThat(d.docType()).isEqualTo(DocType.PASSPORT);
        assertThat(d.nationality()).isEqualTo("UZB");
        assertThatThrownBy(() -> SenderDocument.builder()
                .nationality("UZB").docType(DocType.PASSPORT).seriesNumber("AB1").docExpires("04.10.2026").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("birthDate");
    }

    @Test
    void payoutConfigRedactsSecretsInToString() {
        // secret value avoids the substring "password" so doesNotContain is meaningful
        PayoutConfig c = new PayoutConfig("user", "s3cr3t", "https://secure.octo.uz",
                "https://secure.octo.uz", Duration.ofSeconds(60));
        assertThat(c.toString())
                .doesNotContain("s3cr3t")
                .contains("login=user")
                .contains("password=****");
        assertThat(c.password()).isEqualTo("s3cr3t"); // accessor still works
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=PayoutDtoTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`RecipientData.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;

/**
 * Payout recipient (the person receiving money on their Humo/Uzcard card).
 * Maps to the {@code userData} block of the init request.
 */
public final class RecipientData {

    private final String lastName;
    private final String firstName;
    private final String pan;
    private final CardExpiry expiry;
    private final String pinfl;
    private final String birthDate;
    private final String userId;
    private final String phone;
    private final String email;

    private RecipientData(Builder b) {
        this.lastName = b.lastName;
        this.firstName = b.firstName;
        this.pan = b.pan;
        this.expiry = b.expiry;
        this.pinfl = b.pinfl;
        this.birthDate = b.birthDate;
        this.userId = b.userId;
        this.phone = b.phone;
        this.email = b.email;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String lastName() {
        return lastName;
    }

    public String firstName() {
        return firstName;
    }

    /** Recipient card number (payouts are by PAN only). */
    public String pan() {
        return pan;
    }

    /** Recipient card expiry (serialized YYMM). */
    public CardExpiry expiry() {
        return expiry;
    }

    /** Recipient PINFL; optional. */
    public String pinfl() {
        return pinfl;
    }

    /** Recipient birth date {@code dd.MM.yyyy}; optional. */
    public String birthDate() {
        return birthDate;
    }

    /** Recipient id in the merchant DB; optional. */
    public String userId() {
        return userId;
    }

    public String phone() {
        return phone;
    }

    public String email() {
        return email;
    }

    public static final class Builder {
        private String lastName;
        private String firstName;
        private String pan;
        private CardExpiry expiry;
        private String pinfl;
        private String birthDate;
        private String userId;
        private String phone;
        private String email;

        public Builder lastName(String v) { this.lastName = v; return this; }
        public Builder firstName(String v) { this.firstName = v; return this; }
        public Builder pan(String v) { this.pan = v; return this; }
        public Builder expiry(CardExpiry v) { this.expiry = v; return this; }
        public Builder pinfl(String v) { this.pinfl = v; return this; }
        public Builder birthDate(String v) { this.birthDate = v; return this; }
        public Builder userId(String v) { this.userId = v; return this; }
        public Builder phone(String v) { this.phone = v; return this; }
        public Builder email(String v) { this.email = v; return this; }

        public RecipientData build() {
            require(lastName != null && !lastName.isBlank(), "lastName is required");
            require(firstName != null && !firstName.isBlank(), "firstName is required");
            require(pan != null && !pan.isBlank(), "pan is required");
            require(expiry != null, "expiry is required");
            return new RecipientData(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("RecipientData: " + message);
            }
        }
    }
}
```

`SenderData.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;

/**
 * Payout sender (the merchant's director). Maps to the {@code senderData} block.
 */
public final class SenderData {

    private final String lastName;
    private final String firstName;
    private final String middleName;
    private final String pinfl;

    private SenderData(Builder b) {
        this.lastName = b.lastName;
        this.firstName = b.firstName;
        this.middleName = b.middleName;
        this.pinfl = b.pinfl;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String lastName() {
        return lastName;
    }

    public String firstName() {
        return firstName;
    }

    /** Director middle name; optional. */
    public String middleName() {
        return middleName;
    }

    /** Sender PINFL. */
    public String pinfl() {
        return pinfl;
    }

    public static final class Builder {
        private String lastName;
        private String firstName;
        private String middleName;
        private String pinfl;

        public Builder lastName(String v) { this.lastName = v; return this; }
        public Builder firstName(String v) { this.firstName = v; return this; }
        public Builder middleName(String v) { this.middleName = v; return this; }
        public Builder pinfl(String v) { this.pinfl = v; return this; }

        public SenderData build() {
            require(lastName != null && !lastName.isBlank(), "lastName is required");
            require(firstName != null && !firstName.isBlank(), "firstName is required");
            require(pinfl != null && !pinfl.isBlank(), "pinfl is required");
            return new SenderData(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("SenderData: " + message);
            }
        }
    }
}
```

`SenderDocument.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;

/**
 * Sender identity document — the {@code detailSenderData} block. Required by OCTO
 * for payouts above the BRV threshold (36 BRV uzcard / 50 BRV humo); when supplied
 * every field is mandatory. The library does not compute the threshold — supply
 * this when needed, otherwise OCTO returns error 210.
 */
public final class SenderDocument {

    private final String nationality;
    private final DocType docType;
    private final String seriesNumber;
    private final String docExpires;
    private final String birthDate;

    private SenderDocument(Builder b) {
        this.nationality = b.nationality;
        this.docType = b.docType;
        this.seriesNumber = b.seriesNumber;
        this.docExpires = b.docExpires;
        this.birthDate = b.birthDate;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** alpha-3 ISO 3166 nationality code. */
    public String nationality() {
        return nationality;
    }

    public DocType docType() {
        return docType;
    }

    public String seriesNumber() {
        return seriesNumber;
    }

    /** Document expiry {@code dd.MM.yyyy}. */
    public String docExpires() {
        return docExpires;
    }

    /** Sender birth date {@code dd.MM.yyyy}. */
    public String birthDate() {
        return birthDate;
    }

    public static final class Builder {
        private String nationality;
        private DocType docType;
        private String seriesNumber;
        private String docExpires;
        private String birthDate;

        public Builder nationality(String v) { this.nationality = v; return this; }
        public Builder docType(DocType v) { this.docType = v; return this; }
        public Builder seriesNumber(String v) { this.seriesNumber = v; return this; }
        public Builder docExpires(String v) { this.docExpires = v; return this; }
        public Builder birthDate(String v) { this.birthDate = v; return this; }

        public SenderDocument build() {
            require(nationality != null && !nationality.isBlank(), "nationality is required");
            require(docType != null, "docType is required");
            require(seriesNumber != null && !seriesNumber.isBlank(), "seriesNumber is required");
            require(docExpires != null && !docExpires.isBlank(), "docExpires is required");
            require(birthDate != null && !birthDate.isBlank(), "birthDate is required");
            return new SenderDocument(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("SenderDocument: " + message);
            }
        }
    }
}
```

`PayoutConfig.java`:
```java
package io.github.davlatov284.octo.payout;

import java.time.Duration;

/**
 * Resolved OCT Payouts configuration. Null on an {@code OctoClient} that was not
 * given payout credentials; {@code octo.payouts()} then fails fast when used.
 * Internal shape — may change between minor versions.
 */
public record PayoutConfig(
        String login,
        String password,
        String baseUrl,
        String checkoutUrl,
        Duration tokenRefreshMargin) {

    /** Redacts the password — safe for logs. */
    @Override
    public String toString() {
        return "PayoutConfig[login=" + login
                + ", password=****"
                + ", baseUrl=" + baseUrl
                + ", checkoutUrl=" + checkoutUrl
                + ", tokenRefreshMargin=" + tokenRefreshMargin + "]";
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=PayoutDtoTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(payout): recipient/sender/document DTOs and PayoutConfig"
```

---

### Task 6: InitPayoutRequest + PayoutInit + Payout response records

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/InitPayoutRequest.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutInit.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/Payout.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payout/InitPayoutRequestTest.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payout/PayoutResponseTest.java`

**Interfaces:**
- Consumes: `RecipientData`, `SenderData`, `SenderDocument`, `DocType`, `PayoutStatus` (Tasks 4–5); `model/Currency`, `model/CardVendor`, `model/Language`, `model/CardExpiry`; `internal/OctoJson`.
- Produces:
  - `InitPayoutRequest.builder()` → `.recipient(RecipientData)` (req), `.sender(SenderData)` (req), `.senderDocument(SenderDocument)` (opt), `.amount(BigDecimal, Currency)` (req, positive), `.cardType(CardVendor)` (req, UZCARD/HUMO only), `.productId(String)` (req), `.description(String)` (req), `.language(Language)` (opt), `.shopTransactionId(String)` (opt → auto-UUID at build). Accessors for all. `cardTypeApiValue()` returns "uzcard"/"humo".
  - `PayoutInit fromJson(JsonNode data)` → record `(shopTransactionId, octoPayoutUUID, status PayoutStatus, rawStatus, totalAmount BigDecimal, currency, cardType)`.
  - `Payout fromJson(JsonNode data)` → record `(shopTransactionId, octoPayoutUUID, status PayoutStatus, rawStatus, totalAmount BigDecimal, currency, cardType, maskedPan, cardCountry, payoutTime, description, createTime, errorCode, processingReference)`.

- [ ] **Step 1: Write the failing tests**

`InitPayoutRequestTest.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class InitPayoutRequestTest {

    private static RecipientData recipient() {
        return RecipientData.builder().lastName("ISAKOV").firstName("ISA")
                .pan("9860090101437334").expiry(CardExpiry.of(28, 8)).build();
    }

    private static SenderData sender() {
        return SenderData.builder().lastName("ISAKOV").firstName("ISA").pinfl("12345678912345").build();
    }

    private static InitPayoutRequest.Builder valid() {
        return InitPayoutRequest.builder()
                .recipient(recipient()).sender(sender())
                .amount(new BigDecimal("1000"), Currency.UZS)
                .cardType(CardVendor.HUMO).productId("deal_1212").description("TEST_PAYOUT");
    }

    @Test
    void buildsWithRequiredFields() {
        InitPayoutRequest r = valid().build();
        assertThat(r.recipient().pan()).isEqualTo("9860090101437334");
        assertThat(r.sender().pinfl()).isEqualTo("12345678912345");
        assertThat(r.amount()).isEqualByComparingTo("1000");
        assertThat(r.currency()).isEqualTo(Currency.UZS);
        assertThat(r.cardTypeApiValue()).isEqualTo("humo");
        assertThat(r.productId()).isEqualTo("deal_1212");
        assertThat(r.senderDocument()).isNull();
    }

    @Test
    void autoGeneratesShopTransactionIdAtBuild() {
        InitPayoutRequest.Builder b = valid();
        assertThat(b.build().shopTransactionId())
                .matches("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
        // distinct per build (crash-safe key, mirrors payments)
        assertThat(b.build().shopTransactionId()).isNotEqualTo(b.build().shopTransactionId());
    }

    @Test
    void keepsExplicitShopTransactionId() {
        assertThat(valid().shopTransactionId("my-id").build().shopTransactionId()).isEqualTo("my-id");
    }

    @Test
    void cardTypeApiValueForUzcard() {
        assertThat(valid().cardType(CardVendor.UZCARD).build().cardTypeApiValue()).isEqualTo("uzcard");
    }

    @Test
    void rejectsMissingRequired() {
        assertThatThrownBy(() -> InitPayoutRequest.builder().sender(sender())
                .amount(new BigDecimal("10"), Currency.UZS).cardType(CardVendor.HUMO)
                .productId("p").description("d").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("recipient");
        assertThatThrownBy(() -> valid().productId(null).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("productId");
        assertThatThrownBy(() -> valid().description(" ").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("description");
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> valid().amount(BigDecimal.ZERO, Currency.UZS).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("amount");
        assertThatThrownBy(() -> valid().amount(new BigDecimal("-5"), Currency.UZS).build())
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void rejectsBankCardType() {
        // payouts support only HUMO/UZCARD; BANK_CARD (Visa/MC) is invalid
        assertThatThrownBy(() -> valid().cardType(CardVendor.BANK_CARD).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("cardType");
    }
}
```

NOTE: `CardVendor` currently has only `HUMO, UZCARD`. This test references `CardVendor.BANK_CARD`, which does not exist — so Step 3 adds a `BANK_CARD` constant to `CardVendor` (it is the natural third member and is referenced by the payments `PaymentMethod` already; adding it to `CardVendor` is harmless and lets payouts reject it explicitly). If you prefer not to touch `CardVendor`, delete the `rejectsBankCardType` test and instead have `cardType(CardVendor)` accept only the 2 existing values (no rejection path needed). Implementer: add `BANK_CARD` to `CardVendor` to keep the test.

`PayoutResponseTest.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.internal.OctoJson;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class PayoutResponseTest {

    @Test
    void payoutInitParsesDataNode() {
        PayoutInit p = PayoutInit.fromJson(OctoJson.read("""
                {"shopTransactionId":"c9211e0f-c6ba-4d97-b8be-fb230ef3985b",
                 "octoPayoutUUID":"e3f40dc3-4955-412a-853a-2ddd28d3201f",
                 "status":"CHECKED","totalAmount":1000.0,"currency":"UZS","cardType":"humo"}"""));
        assertThat(p.octoPayoutUUID()).isEqualTo("e3f40dc3-4955-412a-853a-2ddd28d3201f");
        assertThat(p.status()).isEqualTo(PayoutStatus.CHECKED);
        assertThat(p.rawStatus()).isEqualTo("CHECKED");
        assertThat(p.totalAmount()).isEqualByComparingTo("1000.0");
        assertThat(p.currency()).isEqualTo("UZS");
        assertThat(p.cardType()).isEqualTo("humo");
    }

    @Test
    void payoutParsesFullExecuteResponse() {
        Payout p = Payout.fromJson(OctoJson.read("""
                {"shopTransactionId":"1f78980c-806d-453e-98be-d9ae041d674c",
                 "octoPayoutUUID":"f7ca8d68-4bbb-417b-81fd-e46eb08a5e14","status":"SUCCEEDED",
                 "totalAmount":100,"cardCountry":"UZB","maskedPan":"860055******8700",
                 "payoutTime":"13.10.2025 11:39:53","currency":"UZS","cardType":"uzcard",
                 "processingReference":"002569874830"}"""));
        assertThat(p.status()).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(p.maskedPan()).isEqualTo("860055******8700");
        assertThat(p.cardCountry()).isEqualTo("UZB");
        assertThat(p.payoutTime()).isEqualTo("13.10.2025 11:39:53");
        assertThat(p.processingReference()).isEqualTo("002569874830");
        assertThat(p.totalAmount()).isEqualByComparingTo("100");
    }

    @Test
    void payoutParsesStatusInfoResponseWithCreateTimeAndErrorCode() {
        Payout p = Payout.fromJson(OctoJson.read("""
                {"shopTransactionId":"1588461d-01b7-41d9-0a5b-e38f0101c191",
                 "octoPayoutUUID":"8e919258-b9db-4a81-bd71-8e52baa94ef6","status":"FAILED",
                 "totalAmount":1000.00,"currency":"UZS","cardType":"humo","maskedPan":"986009******7334",
                 "cardCountry":"UZB","payoutTime":"25.03.2026 18:39:55","description":"Local test",
                 "createTime":"25.03.2026 18:29:55","errorCode":"901","processingReference":"002569874830"}"""));
        assertThat(p.status()).isEqualTo(PayoutStatus.FAILED);
        assertThat(p.createTime()).isEqualTo("25.03.2026 18:29:55");
        assertThat(p.errorCode()).isEqualTo("901");
        assertThat(p.description()).isEqualTo("Local test");
    }

    @Test
    void payoutToleratesMissingOptionalFieldsAndUnknownStatus() {
        Payout p = Payout.fromJson(OctoJson.read(
                "{\"octoPayoutUUID\":\"u\",\"status\":\"WEIRD\"}"));
        assertThat(p.status()).isEqualTo(PayoutStatus.UNKNOWN);
        assertThat(p.rawStatus()).isEqualTo("WEIRD");
        assertThat(p.maskedPan()).isNull();
        assertThat(p.payoutTime()).isNull();
        assertThat(p.totalAmount()).isNull();
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -pl octo-core test -Dtest='InitPayoutRequestTest,PayoutResponseTest'`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

First, add `BANK_CARD` to `CardVendor` (so payouts can reject it). Edit `model/CardVendor.java` to:
```java
package io.github.davlatov284.octo.model;

/** Card processor vendor. */
public enum CardVendor {
    HUMO,
    UZCARD,
    /** International schemes (Visa/MasterCard) — not supported for OCT payouts. */
    BANK_CARD
}
```

`InitPayoutRequest.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.model.Language;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Parameters for initiating an OCT payout ({@code POST /api/payouts/init}). Only
 * business data — shop credentials are added by {@link PayoutsApi} from client
 * config. Build it, read {@link #shopTransactionId()} before sending so a
 * transient failure can be reconciled, then pass to {@code octo.payouts().init(...)}.
 */
public final class InitPayoutRequest {

    private final String shopTransactionId;
    private final RecipientData recipient;
    private final SenderData sender;
    private final SenderDocument senderDocument;
    private final BigDecimal amount;
    private final Currency currency;
    private final CardVendor cardType;
    private final String productId;
    private final String description;
    private final Language language;

    private InitPayoutRequest(Builder b) {
        this.shopTransactionId = (b.shopTransactionId == null || b.shopTransactionId.isBlank())
                ? UUID.randomUUID().toString()
                : b.shopTransactionId;
        this.recipient = b.recipient;
        this.sender = b.sender;
        this.senderDocument = b.senderDocument;
        this.amount = b.amount;
        this.currency = b.currency;
        this.cardType = b.cardType;
        this.productId = b.productId;
        this.description = b.description;
        this.language = b.language;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Never null after build() — auto-generated UUID when not supplied. */
    public String shopTransactionId() {
        return shopTransactionId;
    }

    public RecipientData recipient() {
        return recipient;
    }

    public SenderData sender() {
        return sender;
    }

    /** Optional; present for payouts above the BRV threshold. */
    public SenderDocument senderDocument() {
        return senderDocument;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    public CardVendor cardType() {
        return cardType;
    }

    /** OCT API value for {@link #cardType()}: "uzcard" or "humo". */
    public String cardTypeApiValue() {
        return cardType == CardVendor.UZCARD ? "uzcard" : "humo";
    }

    public String productId() {
        return productId;
    }

    public String description() {
        return description;
    }

    /** Optional payment-form language. */
    public Language language() {
        return language;
    }

    public static final class Builder {
        private String shopTransactionId;
        private RecipientData recipient;
        private SenderData sender;
        private SenderDocument senderDocument;
        private BigDecimal amount;
        private Currency currency;
        private CardVendor cardType;
        private String productId;
        private String description;
        private Language language;

        /** Omit to auto-generate a UUID at {@code build()}. */
        public Builder shopTransactionId(String v) { this.shopTransactionId = v; return this; }
        public Builder recipient(RecipientData v) { this.recipient = v; return this; }
        public Builder sender(SenderData v) { this.sender = v; return this; }
        public Builder senderDocument(SenderDocument v) { this.senderDocument = v; return this; }

        public Builder amount(BigDecimal amount, Currency currency) {
            this.amount = amount;
            this.currency = currency;
            return this;
        }

        public Builder cardType(CardVendor v) { this.cardType = v; return this; }
        public Builder productId(String v) { this.productId = v; return this; }
        public Builder description(String v) { this.description = v; return this; }
        public Builder language(Language v) { this.language = v; return this; }

        public InitPayoutRequest build() {
            require(recipient != null, "recipient is required");
            require(sender != null, "sender is required");
            require(amount != null && currency != null, "amount(amount, currency) is required");
            require(amount.signum() > 0, "amount must be positive");
            require(cardType != null, "cardType is required");
            require(cardType == CardVendor.HUMO || cardType == CardVendor.UZCARD,
                    "cardType must be HUMO or UZCARD (OCT payouts do not support bank_card)");
            require(productId != null && !productId.isBlank(), "productId is required");
            require(description != null && !description.isBlank(), "description is required");
            return new InitPayoutRequest(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("InitPayoutRequest: " + message);
            }
        }
    }
}
```

`PayoutInit.java`:
```java
package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

import java.math.BigDecimal;

/**
 * Response of {@code POST /api/payouts/init}. On success {@link #status()} is
 * {@code CHECKED} and {@link #octoPayoutUUID()} is used for {@code execute(...)}.
 */
public record PayoutInit(
        String shopTransactionId,
        String octoPayoutUUID,
        PayoutStatus status,
        String rawStatus,
        BigDecimal totalAmount,
        String currency,
        String cardType) {

    /** Parses the {@code data} node of an init response. */
    public static PayoutInit fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new PayoutInit(
                OctoJson.text(data, "shopTransactionId"),
                OctoJson.text(data, "octoPayoutUUID"),
                PayoutStatus.fromApi(raw),
                raw,
                OctoJson.decimal(data, "totalAmount"),
                OctoJson.text(data, "currency"),
                OctoJson.text(data, "cardType"));
    }
}
```

`Payout.java`:
```java
package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

import java.math.BigDecimal;

/**
 * A payout transaction as returned by {@code /api/payouts/payout} and
 * {@code /api/payouts/payout_info/{uuid}}. {@link #payoutTime()},
 * {@link #createTime()} are raw strings ({@code dd.MM.yyyy HH:mm:ss}).
 * {@link #errorCode()} is OCTO's internal code to quote to support; it differs
 * from the envelope error code.
 */
public record Payout(
        String shopTransactionId,
        String octoPayoutUUID,
        PayoutStatus status,
        String rawStatus,
        BigDecimal totalAmount,
        String currency,
        String cardType,
        String maskedPan,
        String cardCountry,
        String payoutTime,
        String description,
        String createTime,
        String errorCode,
        String processingReference) {

    /** Parses the {@code data} node of a payout / payout_info response. */
    public static Payout fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new Payout(
                OctoJson.text(data, "shopTransactionId"),
                OctoJson.text(data, "octoPayoutUUID"),
                PayoutStatus.fromApi(raw),
                raw,
                OctoJson.decimal(data, "totalAmount"),
                OctoJson.text(data, "currency"),
                OctoJson.text(data, "cardType"),
                OctoJson.text(data, "maskedPan"),
                OctoJson.text(data, "cardCountry"),
                OctoJson.text(data, "payoutTime"),
                OctoJson.text(data, "description"),
                OctoJson.text(data, "createTime"),
                OctoJson.text(data, "errorCode"),
                OctoJson.text(data, "processingReference"));
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn -q -pl octo-core test -Dtest='InitPayoutRequestTest,PayoutResponseTest'`
Expected: PASS. Then `mvn -q -pl octo-core test -Dtest='StatusEnumsTest,DeclineReasonTest'` to confirm the `CardVendor.BANK_CARD` addition didn't break the decline-table tests (they iterate `CardVendor` values via `fromCode` filtering — adding a vendor with no codes is safe; verify green).

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(payout): InitPayoutRequest builder and PayoutInit/Payout response records"
```

---

### Task 7: PayoutToken + PayoutsApi (login + token cache) + OctoClient wiring

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutToken.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutsApi.java` (login + token cache only; init/execute/status in Task 8)
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/OctoClient.java` (builder fields, `payouts()` accessor, PayoutConfig build + PayoutsApi field)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payout/PayoutsApiTokenTest.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/OctoClientPayoutTest.java`

**Interfaces:**
- Consumes: `OctoHttpTransport.postNoAuth(String,ObjectNode)` (Task 3), `PayoutConfig` (Task 5), `OctoJson`, `OctoValidationException`.
- Produces:
  - `PayoutToken` record `(String accessToken, java.time.Instant expiresAt)` + redacting `toString`.
  - `PayoutsApi` public ctor `PayoutsApi(OctoHttpTransport transport, OctoConfig octoConfig, PayoutConfig payoutConfig)` and package-private `PayoutsApi(transport, octoConfig, payoutConfig, java.time.Clock clock)`. `payoutConfig` may be null (payments-only client).
  - `PayoutToken login()` — POST `{base}/lk/login`, returns fresh token.
  - Package-private `String currentBearer()` — returns a valid cached token string, fetching/refreshing as needed. (Used by Task 8.)
  - `OctoClient`: `.payoutLogin(String)`, `.payoutPassword(String)`, `.payoutBaseUrl(String)` (default `https://secure.octo.uz`), `.payoutCheckoutUrl(String)` (default `https://secure.octo.uz`), `.payoutTokenRefreshMargin(Duration)` (default 60s) builder methods; `PayoutsApi payouts()` accessor.

- [ ] **Step 1: Write the failing tests**

`PayoutsApiTokenTest.java`:
```java
package io.github.davlatov284.octo.payout;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PayoutsApiTokenTest {

    private static OctoConfig octoConfig() {
        return new OctoConfig(242L, "merchant_secret", false, "https://unused.example", Language.UZ,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    private static PayoutConfig payoutConfig(WireMockRuntimeInfo wm) {
        return new PayoutConfig("user", "pass", wm.getHttpBaseUrl(), wm.getHttpBaseUrl(), Duration.ofSeconds(60));
    }

    private static final String LOGIN_OK = """
            {"error":0,"errMessage":"","data":{"access_token":"TOKEN-1","expires_in":1800,
             "expires_at":"2025-07-23 18:41:05","token_type":"Bearer",
             "role":{"id":4,"name":"Ypabl","displayName":"Ypabl","actions":{},"admin":false}}}""";

    @Test
    void loginParsesTokenAndExpiry(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        Instant fixed = Instant.parse("2025-07-23T18:11:05Z");
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm),
                Clock.fixed(fixed, ZoneOffset.UTC));

        PayoutToken t = api.login();

        assertThat(t.accessToken()).isEqualTo("TOKEN-1");
        assertThat(t.expiresAt()).isEqualTo(fixed.plusSeconds(1800)); // computed from expires_in
        verify(postRequestedFor(urlEqualTo("/lk/login"))
                .withRequestBody(matchingJsonPath("$.login", equalTo("user")))
                .withRequestBody(matchingJsonPath("$.password", equalTo("pass")))
                .withoutHeader("Authorization"));
    }

    @Test
    void tokenIsCachedAcrossCalls(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm),
                Clock.systemUTC());

        String a = api.currentBearer();
        String b = api.currentBearer();

        assertThat(a).isEqualTo("TOKEN-1").isEqualTo(b);
        verify(1, postRequestedFor(urlEqualTo("/lk/login"))); // only one login for two uses
    }

    @Test
    void tokenRefreshesAfterExpiryMargin(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login")
                .willReturn(okJson(LOGIN_OK))
                .willSetStateTo("second"));
        // mutable clock to advance time past (expiresAt - margin)
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2025-07-23T18:11:05Z"));
        Clock movable = new Clock() {
            public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            public Clock withZone(java.time.ZoneId z) { return this; }
            public Instant instant() { return now.get(); }
        };
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), payoutConfig(wm), movable);

        api.currentBearer();                              // login #1, expiresAt = now+1800
        now.set(now.get().plusSeconds(1800));             // jump to expiry (within 60s margin)
        api.currentBearer();                              // must re-login

        verify(2, postRequestedFor(urlEqualTo("/lk/login")));
    }

    @Test
    void payoutsWithoutCredentialsFailFast() {
        PayoutsApi api = new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), null);
        assertThatThrownBy(api::login)
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("octo.payout.login");
    }

    @Test
    void payoutTokenRedactsAccessTokenInToString() {
        PayoutToken t = new PayoutToken("super-secret-token", Instant.parse("2025-07-23T18:41:05Z"));
        assertThat(t.toString()).doesNotContain("super-secret-token").contains("accessToken=****");
        assertThat(t.accessToken()).isEqualTo("super-secret-token");
    }
}
```

`OctoClientPayoutTest.java`:
```java
package io.github.davlatov284.octo.payout;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class OctoClientPayoutTest {

    @Test
    void payoutsAccessorIsSingletonAndBuildsWithoutPayoutCreds() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").build();
        assertThat(octo.payouts()).isSameAs(octo.payouts()); // present even without payout creds
    }

    @Test
    void payoutsWithoutCredsThrowsOnlyWhenUsed() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").build();
        assertThatThrownBy(() -> octo.payouts().login())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("octo.payout.login");
    }

    @Test
    void payoutBuilderFieldsAccepted() {
        assertThatCode(() -> OctoClient.builder().shopId(1).secret("s")
                .payoutLogin("u").payoutPassword("p")
                .payoutBaseUrl("https://pay.example").payoutCheckoutUrl("https://co.example")
                .payoutTokenRefreshMargin(Duration.ofSeconds(30))
                .build()).doesNotThrowAnyException();
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -pl octo-core test -Dtest='PayoutsApiTokenTest,OctoClientPayoutTest'`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement `PayoutToken.java`**

```java
package io.github.davlatov284.octo.payout;

import java.time.Instant;

/**
 * A cached OCT Payouts JWT. {@link #expiresAt()} is computed from the login
 * response's {@code expires_in}. {@code toString()} redacts the token.
 */
public record PayoutToken(String accessToken, Instant expiresAt) {

    @Override
    public String toString() {
        return "PayoutToken[accessToken=****, expiresAt=" + expiresAt + "]";
    }
}
```

- [ ] **Step 4: Implement `PayoutsApi.java` (token half)**

```java
package io.github.davlatov284.octo.payout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.internal.OctoJson;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

/**
 * OCT Payouts API ({@code octo.payouts()}): send money to a recipient's
 * Humo/Uzcard card. The 30-minute JWT is fetched and refreshed transparently —
 * supply {@code payoutLogin}/{@code payoutPassword} on the client and call
 * {@link #init}/{@link #execute}/{@link #status}.
 *
 * <p>Thread-safe; one instance per client (reachable via {@code octo.payouts()}).
 */
public final class PayoutsApi {

    private final OctoHttpTransport transport;
    private final OctoConfig octoConfig;
    private final PayoutConfig payoutConfig;
    private final Clock clock;
    private final Object tokenLock = new Object();
    private volatile PayoutToken token;

    /** Internal — obtain via {@code OctoClient.payouts()}. */
    public PayoutsApi(OctoHttpTransport transport, OctoConfig octoConfig, PayoutConfig payoutConfig) {
        this(transport, octoConfig, payoutConfig, Clock.systemUTC());
    }

    PayoutsApi(OctoHttpTransport transport, OctoConfig octoConfig, PayoutConfig payoutConfig, Clock clock) {
        this.transport = transport;
        this.octoConfig = octoConfig;
        this.payoutConfig = payoutConfig;
        this.clock = clock;
    }

    /**
     * Fetches a fresh auth token (POST {@code /lk/login}). Normally you do not
     * call this — the library manages the token automatically.
     *
     * @throws OctoValidationException if payout credentials were not configured
     */
    public PayoutToken login() {
        PayoutConfig cfg = requireConfig();
        ObjectNode body = OctoJson.newObject();
        body.put("login", cfg.login());
        body.put("password", cfg.password());
        JsonNode data = transport.postNoAuth(cfg.baseUrl() + "/lk/login", body);
        String accessToken = OctoJson.text(data, "access_token");
        Integer expiresIn = OctoJson.intValue(data, "expires_in");
        long seconds = expiresIn != null ? expiresIn : 1800L;
        return new PayoutToken(accessToken, clock.instant().plusSeconds(seconds));
    }

    /** Returns a valid bearer token string, fetching/refreshing as needed. */
    String currentBearer() {
        PayoutToken current = token;
        if (current != null && isFresh(current)) {
            return current.accessToken();
        }
        synchronized (tokenLock) {
            if (token != null && isFresh(token)) {
                return token.accessToken();
            }
            token = login();
            return token.accessToken();
        }
    }

    /** Forces the next call to re-login (used after an auth rejection). */
    void invalidateToken() {
        synchronized (tokenLock) {
            token = null;
        }
    }

    PayoutConfig payoutConfig() {
        return payoutConfig;
    }

    OctoConfig octoConfig() {
        return octoConfig;
    }

    OctoHttpTransport transport() {
        return transport;
    }

    private boolean isFresh(PayoutToken t) {
        Duration margin = payoutConfig.tokenRefreshMargin();
        return clock.instant().isBefore(t.expiresAt().minus(margin));
    }

    private PayoutConfig requireConfig() {
        if (payoutConfig == null
                || payoutConfig.login() == null || payoutConfig.login().isBlank()
                || payoutConfig.password() == null || payoutConfig.password().isBlank()) {
            throw new OctoValidationException(
                    "Payouts require octo.payout.login and octo.payout.password "
                            + "(OctoClient.builder().payoutLogin(...).payoutPassword(...))");
        }
        return payoutConfig;
    }
}
```

- [ ] **Step 5: Wire `OctoClient`**

Add the import and field:
```java
import io.github.davlatov284.octo.payout.PayoutConfig;
import io.github.davlatov284.octo.payout.PayoutsApi;
```
```java
    private final PayoutsApi payouts;
```
In the private `OctoClient(OctoConfig config)` constructor — but payouts also needs `PayoutConfig`, which is not on `OctoConfig`. Change the constructor to accept it:

Replace the constructor signature `private OctoClient(OctoConfig config)` with `private OctoClient(OctoConfig config, PayoutConfig payoutConfig)` and after `this.fiscal = ...` add:
```java
        this.payouts = new PayoutsApi(transport, config, payoutConfig);
```
Add accessor after `fiscal()`:
```java
    /** OCT Payouts (B2C credit transfer to Humo/Uzcard). Requires payoutLogin/payoutPassword to use. */
    public PayoutsApi payouts() {
        return payouts;
    }
```
Add Builder fields (with defaults) near the other builder fields:
```java
        private String payoutLogin;
        private String payoutPassword;
        private String payoutBaseUrl = "https://secure.octo.uz";
        private String payoutCheckoutUrl = "https://secure.octo.uz";
        private Duration payoutTokenRefreshMargin = Duration.ofSeconds(60);
```
Add Builder methods (near the other setters):
```java
        /** Payout login (OCT Payouts JWT). Required only to use {@code octo.payouts()}. */
        public Builder payoutLogin(String payoutLogin) {
            this.payoutLogin = payoutLogin;
            return this;
        }

        /** Payout password (OCT Payouts JWT). Required only to use {@code octo.payouts()}. */
        public Builder payoutPassword(String payoutPassword) {
            this.payoutPassword = payoutPassword;
            return this;
        }

        /** Base URL for login/init/payout (default {@code https://secure.octo.uz}). */
        public Builder payoutBaseUrl(String payoutBaseUrl) {
            this.payoutBaseUrl = payoutBaseUrl;
            return this;
        }

        /** Base URL for payout_info (default {@code https://secure.octo.uz}). */
        public Builder payoutCheckoutUrl(String payoutCheckoutUrl) {
            this.payoutCheckoutUrl = payoutCheckoutUrl;
            return this;
        }

        /** How early to refresh the payout token before its 30-minute expiry (default 60s). */
        public Builder payoutTokenRefreshMargin(Duration payoutTokenRefreshMargin) {
            this.payoutTokenRefreshMargin = payoutTokenRefreshMargin;
            return this;
        }
```
In `build()`, replace the final `return new OctoClient(new OctoConfig(...));` with:
```java
            String payoutBase = stripTrailingSlash(payoutBaseUrl);
            String payoutCheckout = stripTrailingSlash(payoutCheckoutUrl);
            PayoutConfig payoutConfig = new PayoutConfig(
                    payoutLogin, payoutPassword, payoutBase, payoutCheckout, payoutTokenRefreshMargin);
            return new OctoClient(new OctoConfig(shopId, secret, testMode, url, language,
                    defaultReturnUrl, defaultNotifyUrl, notificationKey, defaultAutoCapture,
                    verifyStatusOnNotification, connectTimeout, requestTimeout), payoutConfig);
```
And add a small private helper to the Builder (or reuse inline) — add at the end of the Builder class:
```java
        private static String stripTrailingSlash(String url) {
            if (url == null) {
                return null;
            }
            return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
        }
```
(The existing payments `url` strip logic stays as-is.)

- [ ] **Step 6: Run tests to verify they pass**

Run: `mvn -q -pl octo-core test -Dtest='PayoutsApiTokenTest,OctoClientPayoutTest,OctoClientTest'`
Expected: PASS (incl. the existing `OctoClientTest` — confirms the constructor-signature change didn't break it).

- [ ] **Step 7: Commit**

```bash
git add -A && git commit -m "feat(payout): PayoutsApi token management + OctoClient.payouts() wiring"
```

---

### Task 8: PayoutsApi — init / execute / status (+ auth-refresh retry)

**Files:**
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/payout/PayoutsApi.java` (add 3 public methods + private helpers)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payout/PayoutsApiFlowTest.java`

**Interfaces:**
- Consumes: `currentBearer()`, `invalidateToken()`, `transport()`, `octoConfig()`, `payoutConfig()` (Task 7); `OctoHttpTransport.postWithBearer/getWithBearer` (Task 3); `InitPayoutRequest`, `PayoutInit`, `Payout` (Task 6); `OctoApiException` (Task 2).
- Produces on `PayoutsApi`:
  - `PayoutInit init(InitPayoutRequest r)` → POST `{base}/api/payouts/init`.
  - `Payout execute(String octoPayoutUUID)` → POST `{base}/api/payouts/payout`.
  - `Payout status(String octoPayoutUUID)` → GET `{checkout}/api/payouts/payout_info/{uuid}`.

- [ ] **Step 1: Write the failing test**

`PayoutsApiFlowTest.java`:
```java
package io.github.davlatov284.octo.payout;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.CardVendor;
import io.github.davlatov284.octo.model.Currency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PayoutsApiFlowTest {

    private static final String UUID_ = "e3f40dc3-4955-412a-853a-2ddd28d3201f";
    private static final String LOGIN_OK =
            "{\"error\":0,\"data\":{\"access_token\":\"TOKEN-1\",\"expires_in\":1800}}";

    private static OctoConfig octoConfig() {
        return new OctoConfig(242L, "merchant_secret", false, "https://unused.example",
                io.github.davlatov284.octo.model.Language.UZ, null, null, null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    private static PayoutsApi api(WireMockRuntimeInfo wm) {
        PayoutConfig pc = new PayoutConfig("user", "pass", wm.getHttpBaseUrl(), wm.getHttpBaseUrl(),
                Duration.ofSeconds(60));
        return new PayoutsApi(new OctoHttpTransport(octoConfig()), octoConfig(), pc, Clock.systemUTC());
    }

    private static InitPayoutRequest initReq() {
        return InitPayoutRequest.builder()
                .shopTransactionId("c9211e0f-c6ba-4d97-b8be-fb230ef3985b")
                .recipient(RecipientData.builder().lastName("ISAKOV").firstName("ISA")
                        .pan("9860090101437334").expiry(CardExpiry.of(28, 8)).build())
                .sender(SenderData.builder().lastName("ISAKOV").firstName("ISA").pinfl("12345678912345").build())
                .amount(new BigDecimal("1000"), Currency.UZS)
                .cardType(CardVendor.HUMO).productId("deal_1212").description("TEST_PAYOUT").build();
    }

    @Test
    void initSendsCamelCaseCredentialsAndBody(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/init").willReturn(okJson("""
                {"error":0,"errMessage":"","data":{
                 "shopTransactionId":"c9211e0f-c6ba-4d97-b8be-fb230ef3985b","octoPayoutUUID":"%s",
                 "status":"CHECKED","totalAmount":1000.0,"currency":"UZS","cardType":"humo"}}""".formatted(UUID_))));

        PayoutInit p = api(wm).init(initReq());

        assertThat(p.octoPayoutUUID()).isEqualTo(UUID_);
        assertThat(p.status()).isEqualTo(PayoutStatus.CHECKED);
        verify(postRequestedFor(urlEqualTo("/api/payouts/init"))
                .withHeader("Authorization", equalTo("Bearer TOKEN-1"))
                .withRequestBody(matchingJsonPath("$.octoShopId", equalTo("242")))
                .withRequestBody(matchingJsonPath("$.octoSecret", equalTo("merchant_secret")))
                .withRequestBody(matchingJsonPath("$.shopTransactionId", equalTo("c9211e0f-c6ba-4d97-b8be-fb230ef3985b")))
                .withRequestBody(matchingJsonPath("$.userData.lastName", equalTo("ISAKOV")))
                .withRequestBody(matchingJsonPath("$.userData.pan", equalTo("9860090101437334")))
                .withRequestBody(matchingJsonPath("$.userData.exp", equalTo("2808")))
                .withRequestBody(matchingJsonPath("$.senderData.pinfl", equalTo("12345678912345")))
                .withRequestBody(matchingJsonPath("$.totalAmount", equalTo("1000")))
                .withRequestBody(matchingJsonPath("$.currency", equalTo("UZS")))
                .withRequestBody(matchingJsonPath("$.cardType", equalTo("humo")))
                .withRequestBody(matchingJsonPath("$.productId", equalTo("deal_1212")))
                .withRequestBody(matchingJsonPath("$.description", equalTo("TEST_PAYOUT")))
                .withRequestBody(notMatching("(?s).*detailSenderData.*"))); // absent when no senderDocument
    }

    @Test
    void initIncludesDetailSenderDataWhenPresent(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/init").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octoPayoutUUID\":\"" + UUID_ + "\",\"status\":\"CHECKED\"}}")));

        InitPayoutRequest r = InitPayoutRequest.builder()
                .recipient(RecipientData.builder().lastName("A").firstName("B")
                        .pan("9860090101437334").expiry(CardExpiry.of(28, 8)).build())
                .sender(SenderData.builder().lastName("A").firstName("B").pinfl("123").build())
                .senderDocument(SenderDocument.builder().nationality("UZB").docType(DocType.PASSPORT)
                        .seriesNumber("AB1234567").docExpires("04.10.2026").birthDate("03.10.2000").build())
                .amount(new BigDecimal("50000000"), Currency.UZS)
                .cardType(CardVendor.UZCARD).productId("p").description("d").build();

        api(wm).init(r);

        verify(postRequestedFor(urlEqualTo("/api/payouts/init"))
                .withRequestBody(matchingJsonPath("$.detailSenderData.nationality", equalTo("UZB")))
                .withRequestBody(matchingJsonPath("$.detailSenderData.docType", equalTo("PASSPORT")))
                .withRequestBody(matchingJsonPath("$.detailSenderData.seriesNumber", equalTo("AB1234567")))
                .withRequestBody(matchingJsonPath("$.cardType", equalTo("uzcard"))));
    }

    @Test
    void executeSendsUuidAndParsesResult(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/payout").willReturn(okJson("""
                {"error":0,"data":{"octoPayoutUUID":"%s","status":"SUCCEEDED","totalAmount":100,
                 "maskedPan":"860055******8700","payoutTime":"13.10.2025 11:39:53","currency":"UZS",
                 "cardType":"uzcard","processingReference":"002569874830"}}""".formatted(UUID_))));

        Payout p = api(wm).execute(UUID_);

        assertThat(p.status()).isEqualTo(PayoutStatus.SUCCEEDED);
        assertThat(p.maskedPan()).isEqualTo("860055******8700");
        assertThat(p.processingReference()).isEqualTo("002569874830");
        verify(postRequestedFor(urlEqualTo("/api/payouts/payout"))
                .withHeader("Authorization", equalTo("Bearer TOKEN-1"))
                .withRequestBody(matchingJsonPath("$.octoPayoutUUID", equalTo(UUID_))));
    }

    @Test
    void statusGetsByUuidOnCheckoutUrl(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(get("/api/payouts/payout_info/" + UUID_).willReturn(okJson("""
                {"error":0,"data":{"octoPayoutUUID":"%s","status":"PENDING","totalAmount":1000,
                 "currency":"UZS","cardType":"humo","createTime":"25.03.2026 18:29:55"}}""".formatted(UUID_))));

        Payout p = api(wm).status(UUID_);

        assertThat(p.status()).isEqualTo(PayoutStatus.PENDING);
        assertThat(p.createTime()).isEqualTo("25.03.2026 18:29:55");
        verify(getRequestedFor(urlEqualTo("/api/payouts/payout_info/" + UUID_))
                .withHeader("Authorization", equalTo("Bearer TOKEN-1")));
    }

    @Test
    void error210SurfacesAsApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        stubFor(post("/api/payouts/init").willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":210,\"errMessage\":\"DETAIL_SENDER_DATA_REQUIRED\",\"errDescription\":\"\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).init(initReq()))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(210);
                    assertThat(PayoutError.fromCode(e.errorCode())).isEqualTo(PayoutError.DETAIL_SENDER_DATA_REQUIRED);
                });
    }

    @Test
    void invalid104TriggersSingleReloginRetry(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        // first execute → 104 (token rejected); after re-login the retry succeeds
        stubFor(post("/api/payouts/payout").inScenario("auth")
                .whenScenarioStateIs("Started")
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":104,\"errMessage\":\"INVALID_MERCHANT_SECRET\",\"data\":null}"))
                .willSetStateTo("retried"));
        stubFor(post("/api/payouts/payout").inScenario("auth")
                .whenScenarioStateIs("retried")
                .willReturn(okJson("{\"error\":0,\"data\":{\"octoPayoutUUID\":\"" + UUID_ + "\",\"status\":\"SUCCEEDED\"}}")));

        Payout p = api(wm).execute(UUID_);

        assertThat(p.status()).isEqualTo(PayoutStatus.SUCCEEDED);
        verify(2, postRequestedFor(urlEqualTo("/lk/login")));      // initial + one refresh
        verify(2, postRequestedFor(urlEqualTo("/api/payouts/payout")));
    }

    @Test
    void guardsRejectBlankUuid(WireMockRuntimeInfo wm) {
        stubFor(post("/lk/login").willReturn(okJson(LOGIN_OK)));
        assertThatThrownBy(() -> api(wm).execute(" "))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> api(wm).status(""))
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=PayoutsApiFlowTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement — add to `PayoutsApi`**

Add ONE import at the top (everything else is already imported by Task 7 or is same-package):
```java
import io.github.davlatov284.octo.exception.OctoApiException;
```
(NOTE: `PayoutInit`, `Payout`, `InitPayoutRequest`, `RecipientData`, `SenderData`, `SenderDocument`, `DocType`, `PayoutError` are all in the SAME package — no import. `r.language().apiValue()` calls a method on the returned object, so `Language` is NOT referenced by name — no import. `ObjectNode`/`JsonNode`/`OctoJson`/`OctoConfig`/`OctoHttpTransport`/`OctoValidationException` were already imported in Task 7.)

Add these methods (after `login()`, before `currentBearer()`):

```java
    /**
     * Initiates a payout (POST {@code /api/payouts/init}); validates and returns
     * an {@code octoPayoutUUID} with status {@code CHECKED}. Shop credentials are
     * injected from the client config.
     *
     * @throws OctoApiException if OCTO rejects the payout (see {@link PayoutError})
     * @throws OctoValidationException if payout credentials are not configured
     */
    public PayoutInit init(InitPayoutRequest r) {
        ObjectNode body = OctoJson.newObject();
        body.put("octoShopId", octoConfig.shopId());
        body.put("octoSecret", octoConfig.secret());
        body.put("shopTransactionId", r.shopTransactionId());

        ObjectNode user = body.putObject("userData");
        RecipientData rcp = r.recipient();
        user.put("lastName", rcp.lastName());
        user.put("firstName", rcp.firstName());
        user.put("pan", rcp.pan());
        user.put("exp", rcp.expiry().toApiValue());
        putIfPresent(user, "userId", rcp.userId());
        putIfPresent(user, "phone", rcp.phone());
        putIfPresent(user, "email", rcp.email());
        putIfPresent(user, "recipientPinfl", rcp.pinfl());
        putIfPresent(user, "recipientBirthDate", rcp.birthDate());

        ObjectNode snd = body.putObject("senderData");
        SenderData s = r.sender();
        snd.put("lastName", s.lastName());
        snd.put("firstName", s.firstName());
        putIfPresent(snd, "middleName", s.middleName());
        snd.put("pinfl", s.pinfl());

        SenderDocument doc = r.senderDocument();
        if (doc != null) {
            ObjectNode d = body.putObject("detailSenderData");
            d.put("nationality", doc.nationality());
            d.put("docType", doc.docType().apiValue());
            d.put("seriesNumber", doc.seriesNumber());
            d.put("docExpires", doc.docExpires());
            d.put("birthDate", doc.birthDate());
        }

        body.put("totalAmount", r.amount());
        body.put("currency", r.currency().code());
        body.put("cardType", r.cardTypeApiValue());
        body.put("productId", r.productId());
        body.put("description", r.description());
        if (r.language() != null) {
            body.put("language", r.language().apiValue());
        }

        JsonNode data = postAuthedWithRetry(payoutBaseUrl() + "/api/payouts/init", body);
        return PayoutInit.fromJson(data);
    }

    /**
     * Executes a previously-initiated payout (POST {@code /api/payouts/payout}).
     * The {@code octoPayoutUUID} from {@link #init} lives 30 minutes.
     */
    public Payout execute(String octoPayoutUUID) {
        requireNonBlank(octoPayoutUUID, "octoPayoutUUID");
        ObjectNode body = OctoJson.newObject();
        body.put("octoPayoutUUID", octoPayoutUUID);
        JsonNode data = postAuthedWithRetry(payoutBaseUrl() + "/api/payouts/payout", body);
        return Payout.fromJson(data);
    }

    /** Checks payout status (GET {@code /api/payouts/payout_info/{uuid}}). Safe to poll. */
    public Payout status(String octoPayoutUUID) {
        requireNonBlank(octoPayoutUUID, "octoPayoutUUID");
        String url = payoutCheckoutUrl() + "/api/payouts/payout_info/" + octoPayoutUUID;
        JsonNode data = getAuthedWithRetry(url);
        return Payout.fromJson(data);
    }
```

Add the private helpers (after `requireConfig()`):

```java
    private JsonNode postAuthedWithRetry(String url, ObjectNode body) {
        requireConfig();
        try {
            return transport.postWithBearer(url, body, currentBearer());
        } catch (OctoApiException e) {
            if (isAuthError(e)) {
                invalidateToken();
                return transport.postWithBearer(url, body, currentBearer());
            }
            throw e;
        }
    }

    private JsonNode getAuthedWithRetry(String url) {
        requireConfig();
        try {
            return transport.getWithBearer(url, currentBearer());
        } catch (OctoApiException e) {
            if (isAuthError(e)) {
                invalidateToken();
                return transport.getWithBearer(url, currentBearer());
            }
            throw e;
        }
    }

    private static boolean isAuthError(OctoApiException e) {
        // 104 INVALID_MERCHANT_SECRET signals a rejected/expired token
        return e.errorCode() == PayoutError.INVALID_MERCHANT_SECRET.code();
    }

    private String payoutBaseUrl() {
        return requireConfig().baseUrl();
    }

    private String payoutCheckoutUrl() {
        return requireConfig().checkoutUrl();
    }

    private static void putIfPresent(ObjectNode node, String field, String value) {
        if (value != null && !value.isBlank()) {
            node.put(field, value);
        }
    }

    private static void requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new OctoValidationException(name + " must not be blank");
        }
    }
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=PayoutsApiFlowTest`
Expected: PASS. Then full module: `mvn -q -pl octo-core test` — ALL green.

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(payout): PayoutsApi init/execute/status with auth-refresh retry"
```

---

### Task 9: Starter — octo.payout.* properties + auto-config wiring

**Files:**
- Modify: `octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/OctoProperties.java` (add nested `Payout`)
- Modify: `octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/OctoAutoConfiguration.java` (wire payout fields)
- Test: `octo-spring-boot-starter/src/test/java/io/github/davlatov284/octo/spring/OctoPayoutAutoConfigurationTest.java`

**Interfaces:**
- Consumes: `OctoClient.Builder.payoutLogin/payoutPassword/payoutBaseUrl/payoutCheckoutUrl/payoutTokenRefreshMargin` (Task 7).
- Produces: `octo.payout.login`, `octo.payout.password`, `octo.payout.base-url` (default `https://secure.octo.uz`), `octo.payout.checkout-url` (default `https://secure.octo.uz`), `octo.payout.token-refresh-margin` (Duration, default 60s) bound onto the client.

- [ ] **Step 1: Write the failing test**

`OctoPayoutAutoConfigurationTest.java`:
```java
package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OctoPayoutAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OctoAutoConfiguration.class));

    @Test
    void payoutsUsableWhenCredentialsConfigured() {
        runner.withPropertyValues(
                        "octo.shop-id=242",
                        "octo.secret=s3cret",
                        "octo.payout.login=user",
                        "octo.payout.password=pass",
                        "octo.payout.base-url=https://pay.example",
                        "octo.payout.checkout-url=https://co.example",
                        "octo.payout.token-refresh-margin=30s")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OctoClient.class);
                    OctoClient octo = ctx.getBean(OctoClient.class);
                    // payouts() present; calling login() would hit the network, so just assert the accessor exists
                    assertThat(octo.payouts()).isNotNull();
                });
    }

    @Test
    void payoutsAbsentCredentialsStillStartsContext() {
        runner.withPropertyValues("octo.shop-id=242", "octo.secret=s3cret")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OctoClient.class);
                    OctoClient octo = ctx.getBean(OctoClient.class);
                    assertThatThrownBy(() -> octo.payouts().login())
                            .isInstanceOf(OctoValidationException.class)
                            .hasMessageContaining("octo.payout.login");
                });
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-spring-boot-starter test -Dtest=OctoPayoutAutoConfigurationTest`
Expected: FAIL — properties not bound (payout creds ignored → no compile error, but the first test's intent is the binding wiring; it will pass trivially only once wiring exists. To make it a real RED, it fails at the property-binding/build step only if a typo; acceptable: run and confirm GREEN after Step 3. If you want a hard RED first, temporarily assert `octo.payout.base-url` is honoured via a follow-up in Task 10's full build.)

NOTE for the implementer: the binding has no directly observable getter on `OctoClient` (payout config is internal), so this test mainly guards that (a) the context starts with payout props present and (b) the no-creds path still throws on use. Treat Step 2 as "run, observe it compiles/needs wiring", Step 4 as the green gate.

- [ ] **Step 3: Implement — add nested `Payout` to `OctoProperties`**

Add a field + getter on `OctoProperties` (alongside `webhook`/`http`):
```java
    private final Payout payout = new Payout();
```
```java
    public Payout getPayout() {
        return payout;
    }
```
Add the nested class (next to `Webhook`/`Http`):
```java
    public static class Payout {

        /** OCT Payouts login (JWT). Required only to use octo.payouts(). */
        private String login;

        /** OCT Payouts password (JWT). Required only to use octo.payouts(). */
        private String password;

        /** Base URL for login/init/payout. */
        private String baseUrl = "https://secure.octo.uz";

        /** Base URL for payout_info. */
        private String checkoutUrl = "https://secure.octo.uz";

        /** Refresh the token this early before its 30-minute expiry. */
        private java.time.Duration tokenRefreshMargin = java.time.Duration.ofSeconds(60);

        public String getLogin() {
            return login;
        }

        public void setLogin(String login) {
            this.login = login;
        }

        public String getPassword() {
            return password;
        }

        public void setPassword(String password) {
            this.password = password;
        }

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getCheckoutUrl() {
            return checkoutUrl;
        }

        public void setCheckoutUrl(String checkoutUrl) {
            this.checkoutUrl = checkoutUrl;
        }

        public java.time.Duration getTokenRefreshMargin() {
            return tokenRefreshMargin;
        }

        public void setTokenRefreshMargin(java.time.Duration tokenRefreshMargin) {
            this.tokenRefreshMargin = tokenRefreshMargin;
        }
    }
```

- [ ] **Step 4: Wire into `OctoAutoConfiguration.octoClient(...)`**

Before `return b.build();`, add:
```java
        OctoProperties.Payout pay = p.getPayout();
        if (pay.getLogin() != null) {
            b.payoutLogin(pay.getLogin());
        }
        if (pay.getPassword() != null) {
            b.payoutPassword(pay.getPassword());
        }
        if (pay.getBaseUrl() != null) {
            b.payoutBaseUrl(pay.getBaseUrl());
        }
        if (pay.getCheckoutUrl() != null) {
            b.payoutCheckoutUrl(pay.getCheckoutUrl());
        }
        if (pay.getTokenRefreshMargin() != null) {
            b.payoutTokenRefreshMargin(pay.getTokenRefreshMargin());
        }
```

- [ ] **Step 5: Run test to verify it passes**

Run: `mvn -q -pl octo-spring-boot-starter test -Dtest=OctoPayoutAutoConfigurationTest`
Expected: PASS. Then `mvn -q -pl octo-spring-boot-starter test` — all starter tests green.

- [ ] **Step 6: Commit**

```bash
git add -A && git commit -m "feat(starter): octo.payout.* properties bound into the client"
```

---

### Task 10: Full build + Javadoc pass

**Files:** possibly any payout file with a Javadoc gap.

- [ ] **Step 1: Full clean build (both modules, all tests)**

Run: `mvn -q clean install`
Expected: BUILD SUCCESS, all tests green (payments suite unchanged + new payout tests).

- [ ] **Step 2: Javadoc build**

Run: `mvn -q javadoc:jar -DskipTests`
Expected: BUILD SUCCESS for both modules. Doclint is off, so only real syntax errors fail — skim output for warnings on the new public payout types (`PayoutsApi`, `InitPayoutRequest`, `RecipientData`, `SenderData`, `SenderDocument`, `PayoutInit`, `Payout`, `PayoutStatus`, `PayoutError`, `DocType`, `PayoutToken`, `OctoClient` new methods) and fix any missing `@param`/`@return` / dangling `{@link}` on public API.

- [ ] **Step 3: Commit (only if fixes were made)**

```bash
git add -A && git commit -m "docs: javadoc completeness pass for payout package"
```

---

### Task 11: README.md — OCT Payouts section (English)

**Files:**
- Modify: `README.md`

- [ ] **Step 1: Add the section**

Insert a new top-level section "## OCT Payouts (B2C credit transfer)" after the existing payments content and before the License section. It MUST contain (verify every snippet against the implemented source signatures):

1. **What OCT is** — a *credit* operation that sends money TO a recipient's Humo/Uzcard card (opposite of payment-acceptance). Needs only the recipient PAN. Two-stage: `init` (validate) → `execute` (perform) → poll `status`. No webhook — status is polled.
2. **Configuration** — `application.yml` block + a table of the five `octo.payout.*` properties (name, default, description) copied from `OctoProperties.Payout`:
   ```yaml
   octo:
     shop-id: 242
     secret: ${OCTO_SECRET}
     payout:
       login: ${OCTO_PAYOUT_LOGIN}
       password: ${OCTO_PAYOUT_PASSWORD}
       base-url: https://secure.octo.uz       # confirm the real payout hosts with OCTO
       checkout-url: https://secure.octo.uz
       token-refresh-margin: 60s
   ```
   With a note: "The PDF spec leaves the payout hosts as placeholders — confirm the actual `base-url`/`checkout-url` with OCTO; they default to the payments host."
3. **Quick start** — complete code:
   ```java
   PayoutInit init = octo.payouts().init(InitPayoutRequest.builder()
           .recipient(RecipientData.builder()
                   .lastName("ISAKOV").firstName("ISA")
                   .pan("9860090101437334").expiry(CardExpiry.of(28, 8))
                   .pinfl("30906996070038").birthDate("22.03.2000")
                   .build())
           .sender(SenderData.builder()
                   .lastName("ISAKOV").firstName("ISA").pinfl("12345678912345")
                   .build())
           .amount(new BigDecimal("1000"), Currency.UZS)
           .cardType(CardVendor.HUMO)
           .productId("deal_1212")
           .description("Payout for deal_1212")
           .build());

   if (init.status() == PayoutStatus.CHECKED) {
       Payout payout = octo.payouts().execute(init.octoPayoutUUID());
       // poll later:
       Payout latest = octo.payouts().status(init.octoPayoutUUID());
   }
   ```
4. **The token is automatic** — one line: login/password → the 30-min JWT is fetched, cached, and refreshed for you; `payouts().login()` exists for manual use.
5. **Large payouts / detailSenderData** — add `.senderDocument(SenderDocument.builder().nationality("UZB").docType(DocType.PASSPORT).seriesNumber("AB1234567").docExpires("04.10.2026").birthDate("03.10.2000").build())` when the amount exceeds the BRV threshold (36 BRV uzcard / 50 BRV humo); otherwise OCTO returns error `210`. Note the BRV value changes over time — the library does not hard-code it.
6. **Statuses** — table: INIT, CHECKED, PENDING, SUCCEEDED, FAILED, UNRESOLVED (+ what UNRESOLVED means: poll until it resolves; contact OCTO if it persists).
7. **Errors** — payouts surface as `OctoApiException`; read `PayoutError.fromCode(e.errorCode())` for the typed code, and `e.errDescription()` for Limit Service (601) detail. Short table of the common codes (104, 201, 203, 210, 213, 214, 601, 900).
8. **Constraints** — PAN only (no token payouts); HUMO/Uzcard only; the `init` UUID is valid 30 minutes before `execute`.

- [ ] **Step 2: Verify snippets compile conceptually**

Cross-check each method/builder name against the source (`InitPayoutRequest.builder().recipient(...).sender(...).amount(BigDecimal,Currency).cardType(CardVendor).productId(...).description(...)`, `octo.payouts().init/execute/status`, `PayoutStatus.CHECKED`, `PayoutError.fromCode`). Fix the README, not the code.

- [ ] **Step 3: Commit**

```bash
git add README.md && git commit -m "docs: English README OCT Payouts section"
```

---

### Task 12: README.uz.md — OCT Payouts section (Uzbek)

**Files:**
- Modify: `README.uz.md`

- [ ] **Step 1: Add the Uzbek mirror section**

Translate the Task 11 section into Uzbek (latin), same structure and same code blocks (code/identifiers/yml English; comments inside snippets and prose Uzbek). Heading: "## OCT To'lovlar (kartaga pul o'tkazish — B2C)". Use the established glossary (to'lov, qaytarish, ushlab turish (hold), webhook, karta tokeni, maxfiy kalit, fiskal chek) plus payout-specific terms: payout → to'lov/pul o'tkazish; recipient → qabul qiluvchi; sender → jo'natuvchi; credit transfer → kreditli o'tkazma. Preserve the "confirm payout hosts with OCTO" caveat and the BRV "value changes over time" note at full force.

- [ ] **Step 2: Verify code-block parity**

`grep -c '^```' README.md` must equal `grep -c '^```' README.uz.md` (both READMEs gained the same number of code fences). Fix until equal.

- [ ] **Step 3: Commit**

```bash
git add README.uz.md && git commit -m "docs: Uzbek README OCT Payouts section"
```

---

### Task 13: MEDIUM_POST.md — OCT Payouts section (Uzbek)

**Files:**
- Modify: `MEDIUM_POST.md`

- [ ] **Step 1: Add a short payouts section**

Before the existing "Xulosa" (conclusion) section, add a new section "## OCT To'lovlar — kartaga pul o'tkazish" (~150–250 Uzbek words). Cover: what OCT payouts are (kreditli o'tkazma — pul kartaga **chiqadi**, to'lov qabul qilishning teskarisi); the 3-call flow (`init` → `execute` → `status`) with the JWT hidden; a short code snippet reusing the README quick-start (init→execute); one line that the 30-min token is auto-managed; link back to the README payouts section. Keep code English, prose Uzbek. Update the conclusion's feature list to mention payouts if it enumerates capabilities.

- [ ] **Step 2: Commit**

```bash
git add MEDIUM_POST.md && git commit -m "docs: Uzbek Medium post OCT Payouts section"
```

---

### Task 14: Final review + v0.2.0 tag

- [ ] **Step 1: Spec coverage check**

Open `docs/superpowers/specs/2026-06-13-octo-payouts-design.md` and confirm each section maps to shipped code/docs:
- §3 package structure ↔ `payout/*` files present
- §4 auto-JWT ↔ `PayoutsApi` token cache + refresh + `login()`
- §5 API surface ↔ `init`/`execute`/`status`
- §6 transport additions ↔ `postWithBearer`/`getWithBearer`/`postNoAuth`
- §7 errors ↔ `PayoutError` + `OctoApiException.errDescription`
- §8 starter ↔ `OctoProperties.Payout` + autoconfig wiring
- §9 testing ↔ payout test classes
- §10 docs ↔ README en+uz + Medium sections + `docs/api/octo-payouts-spec.md`
- §11 version ↔ 0.2.0 across modules
- §12 out-of-scope respected (no daily-balance, no token-payout, no payout webhook, no date parsing, no BRV hard-code)

- [ ] **Step 2: Full clean build**

Run: `mvn -q clean install`
Expected: BUILD SUCCESS.

- [ ] **Step 3: Smoke-check artifact versions**

Run: `ls ~/.m2/repository/io/github/davlatov284/octo-core/0.2.0/ ~/.m2/repository/io/github/davlatov284/octo-spring-boot-starter/0.2.0/`
Expected: 0.2.0 jars + poms present.

- [ ] **Step 4: Final commit + tag**

```bash
git add -A && git commit -m "chore: v0.2.0 release readiness (OCT Payouts)" --allow-empty
git tag v0.2.0
```

---

## Post-plan notes for the executor

- **Publishing** is not part of this plan (`mvn clean deploy -P release` + push, when the user is ready). Parent pom already configured.
- **Payout base hosts** are deliberately defaulted to `secure.octo.uz` and configurable — if OCTO uses different hosts, set `octo.payout.base-url`/`checkout-url`; no code change.
- **Backward compatibility:** `OctoApiException` gains a ctor + accessor (additive); `OctoClient`'s private constructor signature changed (internal only); `CardVendor` gains `BANK_CARD` (additive). No public payments API changed.
- WireMock dependency is `org.wiremock:wiremock-jetty12` (Boot 3.4 Jetty 12) — already in the poms from v0.1.0.
- The `OctoClient` private-constructor change in Task 7 will break compilation until that task's edits are complete — Task 7 is atomic (constructor + caller in the same `build()` edit).

