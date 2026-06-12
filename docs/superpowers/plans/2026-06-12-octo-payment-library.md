# OCTO Payment Library Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Multi-module Maven library (`octo-core` + `octo-spring-boot-starter`) wrapping the OCTO payment API so developers supply only business data and one handler interface.

**Architecture:** Layered facade — `OctoClient` entry point exposing `payments()`, `cards()`, `fiscal()` domain APIs over an internal JDK-HttpClient transport that injects credentials and unwraps the OCTO response envelope. Framework-agnostic webhook processing in core (sealed callback types, auto-discrimination); Spring Boot starter adds auto-configuration and a webhook controller.

**Tech Stack:** Java 21, Jackson databind, slf4j-api, JDK `java.net.http`, Spring Boot 3.4.x (starter only), JUnit 5 + AssertJ + WireMock 3 (tests), MockMvc (starter tests).

**Reference documents (read before starting):**
- Spec: `docs/superpowers/specs/2026-06-12-octo-payment-library-design.md`
- API reference: `docs/api/octo-api-spec.md` (canonical merged OCTO docs — endpoint shapes, examples, quirks §11)

**Conventions used throughout:**
- Requests are built as Jackson `ObjectNode`s with explicit API field names (no global naming strategy — the API mixes snake_case and camelCase).
- Responses are parsed with static `fromJson(JsonNode)` factories on records (explicit, quirk-tolerant).
- All public API gets English Javadoc as it is written (not deferred to the end).
- Run all Maven commands from the repo root `/home/kali/IdeaProjects/paymentLibraries/octo`.
- Every enum parsed from API responses has an `UNKNOWN` fallback — parsing never throws on new/variant API values; raw string is always kept alongside.

---

## File Structure

```
octo/
├── pom.xml                                  parent: BOMs, plugin mgmt, release profile (GPG+Central)
├── .gitignore
├── LICENSE                                  MIT
├── README.md                                English (Task 20)
├── README.uz.md                             Uzbek mirror (Task 21)
├── MEDIUM_POST.md                           Uzbek (Task 22)
├── docs/api/octo-api-spec.md                (exists)
├── docs/superpowers/...                     (exists)
├── octo-core/
│   ├── pom.xml
│   └── src/main/java/io/github/davlatov284/octo/
│       ├── OctoClient.java                  entry point + Builder
│       ├── exception/
│       │   ├── OctoException.java           base unchecked
│       │   ├── OctoApiException.java        error != 0
│       │   ├── OctoNetworkException.java    IO/timeout
│       │   ├── OctoValidationException.java pre-flight
│       │   └── OctoError.java               API error-code enum
│       ├── model/
│       │   ├── PaymentStatus.java           + variant spellings, UNKNOWN
│       │   ├── RefundStatus.java
│       │   ├── TokenStatus.java
│       │   ├── PaymentMethod.java
│       │   ├── Language.java
│       │   ├── Currency.java                constants + of() passthrough
│       │   ├── Vat.java                     nds 0/1
│       │   ├── CardExpiry.java              YYMM value type
│       │   ├── CardVendor.java              HUMO/UZCARD
│       │   ├── DeclineReason.java           processor decline tables
│       │   └── BasketItem.java              fiscalization item, inn XOR pinfl
│       ├── internal/
│       │   ├── OctoJson.java                shared ObjectMapper + JsonNode helpers
│       │   ├── OctoConfig.java              immutable client config record
│       │   └── OctoHttpTransport.java       HTTP + credential injection + envelope unwrap
│       ├── payment/
│       │   ├── PaymentsApi.java             create/status/capture/cancel/refund
│       │   ├── CreatePaymentRequest.java    builder
│       │   ├── Payment.java                 create response
│       │   ├── PaymentStatusInfo.java       status response
│       │   ├── CaptureResult.java           set_accept response
│       │   └── RefundResult.java            refund response
│       ├── card/
│       │   ├── CardsApi.java                pay/OTP/tokenization
│       │   ├── CardDetails.java             builder (pan, expiry, …)
│       │   ├── PaymentConfirmation.java     /pay + /check_sms_key response
│       │   ├── OtpInfo.java                 verificationInfo/check_pan response
│       │   ├── BindCardRequest.java         builder
│       │   └── CardBinding.java             bind_card responses
│       ├── fiscal/
│       │   ├── FiscalApi.java
│       │   └── FiscalData.java
│       └── webhook/
│           ├── OctoCallback.java            sealed interface
│           ├── CaptureCallback.java
│           ├── TokenCallback.java
│           ├── StatusNotification.java
│           ├── NotificationParser.java
│           ├── SignatureVerifier.java
│           ├── PaymentEvent.java
│           ├── CaptureEvent.java
│           ├── CardBoundEvent.java
│           ├── CaptureDecision.java
│           ├── OctoPaymentHandler.java      THE developer interface
│           ├── WebhookResponse.java
│           └── OctoWebhookProcessor.java    framework-agnostic dispatch
└── octo-spring-boot-starter/
    ├── pom.xml
    └── src/main/
        ├── java/io/github/davlatov284/octo/spring/
        │   ├── OctoProperties.java          @ConfigurationProperties("octo")
        │   ├── OctoAutoConfiguration.java   client + processor beans, fail-fast validation
        │   └── OctoWebhookController.java   single POST endpoint
        └── resources/META-INF/spring/
            └── org.springframework.boot.autoconfigure.AutoConfiguration.imports
```

Test files mirror main packages under `src/test/java`.

---

### Task 1: Repository skeleton (parent pom, module poms, license, gitignore)

**Files:**
- Create: `pom.xml`
- Create: `octo-core/pom.xml`
- Create: `octo-spring-boot-starter/pom.xml`
- Create: `.gitignore`
- Create: `LICENSE`

- [ ] **Step 1: Create `.gitignore`**

```gitignore
target/
*.class
*.jar
.idea/
*.iml
.vscode/
.DS_Store
.mvn/wrapper/maven-wrapper.jar
```

- [ ] **Step 2: Create `LICENSE` (MIT)**

```text
MIT License

Copyright (c) 2026 davlatov284

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.
```

- [ ] **Step 3: Create parent `pom.xml`**

Publishing config mirrors `~/IdeaProjects/clickIntegration/pom.xml` but inside a `release` profile so plain `mvn install` needs no GPG key. We do NOT use `spring-boot-starter-parent` as parent — a published library owns its own parent and imports the Boot BOM instead.

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <groupId>io.github.davlatov284</groupId>
    <artifactId>octo-parent</artifactId>
    <version>0.1.0</version>
    <packaging>pom</packaging>

    <name>octo-parent</name>
    <description>Java client libraries for the OCTO payment system (Uzbekistan)</description>
    <url>https://github.com/davlatov284/octo-integration</url>

    <licenses>
        <license>
            <name>MIT License</name>
            <url>https://opensource.org/licenses/MIT</url>
            <distribution>repo</distribution>
        </license>
    </licenses>

    <developers>
        <developer>
            <id>davlatov284</id>
            <name>davlatov284</name>
            <url>https://github.com/davlatov284</url>
        </developer>
    </developers>

    <scm>
        <connection>scm:git:git://github.com/davlatov284/octo-integration.git</connection>
        <developerConnection>scm:git:ssh://git@github.com/davlatov284/octo-integration.git</developerConnection>
        <tag>HEAD</tag>
        <url>https://github.com/davlatov284/octo-integration</url>
    </scm>

    <modules>
        <module>octo-core</module>
        <module>octo-spring-boot-starter</module>
    </modules>

    <properties>
        <maven.compiler.release>21</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
        <spring-boot.version>3.4.3</spring-boot.version>
        <jackson.version>2.18.2</jackson.version>
        <slf4j.version>2.0.16</slf4j.version>
        <assertj.version>3.26.3</assertj.version>
        <wiremock.version>3.10.0</wiremock.version>
    </properties>

    <dependencyManagement>
        <dependencies>
            <!-- Explicit pins FIRST so they win over the Boot BOM -->
            <dependency>
                <groupId>io.github.davlatov284</groupId>
                <artifactId>octo-core</artifactId>
                <version>${project.version}</version>
            </dependency>
            <dependency>
                <groupId>com.fasterxml.jackson.core</groupId>
                <artifactId>jackson-databind</artifactId>
                <version>${jackson.version}</version>
            </dependency>
            <dependency>
                <groupId>org.slf4j</groupId>
                <artifactId>slf4j-api</artifactId>
                <version>${slf4j.version}</version>
            </dependency>
            <dependency>
                <groupId>org.slf4j</groupId>
                <artifactId>slf4j-simple</artifactId>
                <version>${slf4j.version}</version>
            </dependency>
            <dependency>
                <groupId>org.assertj</groupId>
                <artifactId>assertj-core</artifactId>
                <version>${assertj.version}</version>
            </dependency>
            <dependency>
                <!-- jetty12 flavor: Boot 3.4 BOM pins Jetty 12; plain 'wiremock' needs Jetty 11 -->
                <groupId>org.wiremock</groupId>
                <artifactId>wiremock-jetty12</artifactId>
                <version>${wiremock.version}</version>
            </dependency>
            <dependency>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-dependencies</artifactId>
                <version>${spring-boot.version}</version>
                <type>pom</type>
                <scope>import</scope>
            </dependency>
        </dependencies>
    </dependencyManagement>

    <build>
        <pluginManagement>
            <plugins>
                <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-compiler-plugin</artifactId>
                    <version>3.13.0</version>
                </plugin>
                <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-surefire-plugin</artifactId>
                    <version>3.5.2</version>
                </plugin>
                <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-source-plugin</artifactId>
                    <version>3.3.1</version>
                </plugin>
                <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-javadoc-plugin</artifactId>
                    <version>3.11.2</version>
                    <configuration>
                        <doclint>none</doclint>
                    </configuration>
                </plugin>
                <plugin>
                    <groupId>org.apache.maven.plugins</groupId>
                    <artifactId>maven-gpg-plugin</artifactId>
                    <version>3.2.7</version>
                </plugin>
                <plugin>
                    <groupId>org.sonatype.central</groupId>
                    <artifactId>central-publishing-maven-plugin</artifactId>
                    <version>0.7.0</version>
                </plugin>
            </plugins>
        </pluginManagement>
    </build>

    <profiles>
        <profile>
            <id>release</id>
            <build>
                <plugins>
                    <plugin>
                        <groupId>org.apache.maven.plugins</groupId>
                        <artifactId>maven-source-plugin</artifactId>
                        <executions>
                            <execution>
                                <id>attach-sources</id>
                                <goals>
                                    <goal>jar-no-fork</goal>
                                </goals>
                            </execution>
                        </executions>
                    </plugin>
                    <plugin>
                        <groupId>org.apache.maven.plugins</groupId>
                        <artifactId>maven-javadoc-plugin</artifactId>
                        <executions>
                            <execution>
                                <id>attach-javadocs</id>
                                <goals>
                                    <goal>jar</goal>
                                </goals>
                            </execution>
                        </executions>
                    </plugin>
                    <plugin>
                        <groupId>org.apache.maven.plugins</groupId>
                        <artifactId>maven-gpg-plugin</artifactId>
                        <executions>
                            <execution>
                                <id>sign-artifacts</id>
                                <phase>verify</phase>
                                <goals>
                                    <goal>sign</goal>
                                </goals>
                            </execution>
                        </executions>
                    </plugin>
                    <plugin>
                        <groupId>org.sonatype.central</groupId>
                        <artifactId>central-publishing-maven-plugin</artifactId>
                        <extensions>true</extensions>
                        <configuration>
                            <publishingServerId>central</publishingServerId>
                            <autoPublish>true</autoPublish>
                        </configuration>
                    </plugin>
                </plugins>
            </build>
        </profile>
    </profiles>
</project>
```

- [ ] **Step 4: Create `octo-core/pom.xml`**

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>io.github.davlatov284</groupId>
        <artifactId>octo-parent</artifactId>
        <version>0.1.0</version>
    </parent>

    <artifactId>octo-core</artifactId>
    <name>octo-core</name>
    <description>Framework-agnostic Java client for the OCTO payment system (Uzbekistan): payments, refunds, tokenization, fiscal data, webhook processing</description>
    <url>https://github.com/davlatov284/octo-integration</url>

    <dependencies>
        <dependency>
            <groupId>com.fasterxml.jackson.core</groupId>
            <artifactId>jackson-databind</artifactId>
        </dependency>
        <dependency>
            <groupId>org.slf4j</groupId>
            <artifactId>slf4j-api</artifactId>
        </dependency>

        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.assertj</groupId>
            <artifactId>assertj-core</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.wiremock</groupId>
            <artifactId>wiremock-jetty12</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.slf4j</groupId>
            <artifactId>slf4j-simple</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

- [ ] **Step 5: Create `octo-spring-boot-starter/pom.xml`**

`spring-webmvc` is `optional` — the controller only loads in servlet web apps (guarded by `@ConditionalOnWebApplication`).

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 https://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>
    <parent>
        <groupId>io.github.davlatov284</groupId>
        <artifactId>octo-parent</artifactId>
        <version>0.1.0</version>
    </parent>

    <artifactId>octo-spring-boot-starter</artifactId>
    <name>octo-spring-boot-starter</name>
    <description>Spring Boot starter for the OCTO payment system (Uzbekistan): auto-configured client and webhook endpoint</description>
    <url>https://github.com/davlatov284/octo-integration</url>

    <dependencies>
        <dependency>
            <groupId>io.github.davlatov284</groupId>
            <artifactId>octo-core</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-autoconfigure</artifactId>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-configuration-processor</artifactId>
            <optional>true</optional>
        </dependency>
        <dependency>
            <groupId>org.springframework</groupId>
            <artifactId>spring-webmvc</artifactId>
            <optional>true</optional>
        </dependency>

        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

- [ ] **Step 6: Create source directories**

```bash
mkdir -p octo-core/src/main/java/io/github/davlatov284/octo \
         octo-core/src/test/java/io/github/davlatov284/octo \
         octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring \
         octo-spring-boot-starter/src/main/resources/META-INF/spring \
         octo-spring-boot-starter/src/test/java/io/github/davlatov284/octo/spring
```

- [ ] **Step 7: Verify the build resolves**

Run: `mvn -q validate`
Expected: BUILD SUCCESS (no output with -q means success; check exit code 0)

- [ ] **Step 8: Commit**

```bash
git add -A && git commit -m "build: multi-module skeleton (octo-core, octo-spring-boot-starter), MIT, release profile"
```

---

### Task 2: Exception hierarchy + OctoError

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/exception/OctoException.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/exception/OctoError.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/exception/OctoApiException.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/exception/OctoNetworkException.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/exception/OctoValidationException.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/exception/OctoErrorTest.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/exception/OctoApiExceptionTest.java`

- [ ] **Step 1: Write the failing tests**

`OctoErrorTest.java`:
```java
package io.github.davlatov284.octo.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OctoErrorTest {

    @Test
    void mapsAllDocumentedCodes() {
        assertThat(OctoError.fromCode(1)).isEqualTo(OctoError.DATA_FORMAT);
        assertThat(OctoError.fromCode(2)).isEqualTo(OctoError.WRONG_SECRET);
        assertThat(OctoError.fromCode(4)).isEqualTo(OctoError.INTERNAL);
        assertThat(OctoError.fromCode(5)).isEqualTo(OctoError.TOKEN_NOT_FOUND);
        assertThat(OctoError.fromCode(6)).isEqualTo(OctoError.TOKEN_NOT_ACTIVE);
        assertThat(OctoError.fromCode(17)).isEqualTo(OctoError.SMS_RESEND_LIMIT);
        assertThat(OctoError.fromCode(20)).isEqualTo(OctoError.TOKEN_EXISTS);
        assertThat(OctoError.fromCode(22)).isEqualTo(OctoError.WRONG_REFUND_AMOUNT);
    }

    @Test
    void undocumentedCodeFallsBackToUnknown() {
        assertThat(OctoError.fromCode(999)).isEqualTo(OctoError.UNKNOWN);
        assertThat(OctoError.fromCode(-1)).isEqualTo(OctoError.UNKNOWN);
    }

    @Test
    void exposesNumericCode() {
        assertThat(OctoError.WRONG_SECRET.code()).isEqualTo(2);
    }
}
```

`OctoApiExceptionTest.java`:
```java
package io.github.davlatov284.octo.exception;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OctoApiExceptionTest {

    @Test
    void exposesAllFields() {
        OctoApiException e = new OctoApiException(2, "Wrong secret", "Use errMessage");
        assertThat(e.errorCode()).isEqualTo(2);
        assertThat(e.error()).isEqualTo(OctoError.WRONG_SECRET);
        assertThat(e.errMessage()).isEqualTo("Wrong secret");
        assertThat(e.apiMessageForDevelopers()).isEqualTo("Use errMessage");
        assertThat(e.getMessage()).contains("2").contains("Wrong secret");
    }

    @Test
    void toleratesNullMessages() {
        OctoApiException e = new OctoApiException(77, null, null);
        assertThat(e.error()).isEqualTo(OctoError.UNKNOWN);
        assertThat(e.errMessage()).isNull();
        assertThat(e.getMessage()).contains("77");
    }

    @Test
    void hierarchyIsUnchecked() {
        assertThat(new OctoApiException(1, "x", "")).isInstanceOf(OctoException.class).isInstanceOf(RuntimeException.class);
        assertThat(new OctoNetworkException("io", new java.io.IOException())).isInstanceOf(OctoException.class);
        assertThat(new OctoValidationException("bad")).isInstanceOf(OctoException.class);
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -pl octo-core test -Dtest='OctoErrorTest,OctoApiExceptionTest'`
Expected: COMPILATION ERROR (classes don't exist)

- [ ] **Step 3: Implement the exception package**

`OctoException.java`:
```java
package io.github.davlatov284.octo.exception;

/**
 * Base unchecked exception for all errors raised by the OCTO client library.
 */
public class OctoException extends RuntimeException {

    public OctoException(String message) {
        super(message);
    }

    public OctoException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

`OctoError.java`:
```java
package io.github.davlatov284.octo.exception;

/**
 * Documented OCTO API error codes (see docs/api/octo-api-spec.md §8).
 * Codes not in this list map to {@link #UNKNOWN}; the numeric code is always
 * available via {@link OctoApiException#errorCode()}.
 */
public enum OctoError {
    /** 1 — data format error. */
    DATA_FORMAT(1),
    /** 2 — authorization error / wrong secret. */
    WRONG_SECRET(2),
    /** 4 — internal OCTO service error. */
    INTERNAL(4),
    /** 5 — card token not found. */
    TOKEN_NOT_FOUND(5),
    /** 6 — card token is not in active status. */
    TOKEN_NOT_ACTIVE(6),
    /** 17 — maximum number of SMS resend attempts reached. */
    SMS_RESEND_LIMIT(17),
    /** 20 — an active or pending token already exists for this card. */
    TOKEN_EXISTS(20),
    /** 22 — wrong amount to refund. */
    WRONG_REFUND_AMOUNT(22),
    /** Any code not documented above. */
    UNKNOWN(-1);

    private final int code;

    OctoError(int code) {
        this.code = code;
    }

    /** The numeric API error code, or -1 for {@link #UNKNOWN}. */
    public int code() {
        return code;
    }

    /** Maps a numeric API error code to the enum, falling back to {@link #UNKNOWN}. */
    public static OctoError fromCode(int code) {
        for (OctoError e : values()) {
            if (e != UNKNOWN && e.code == code) {
                return e;
            }
        }
        return UNKNOWN;
    }
}
```

`OctoApiException.java`:
```java
package io.github.davlatov284.octo.exception;

/**
 * Thrown when the OCTO API answers with a non-zero {@code error} code.
 */
public final class OctoApiException extends OctoException {

    private final int errorCode;
    private final String errMessage;
    private final String apiMessageForDevelopers;

    public OctoApiException(int errorCode, String errMessage, String apiMessageForDevelopers) {
        super("OCTO API error " + errorCode + (errMessage != null ? ": " + errMessage : ""));
        this.errorCode = errorCode;
        this.errMessage = errMessage;
        this.apiMessageForDevelopers = apiMessageForDevelopers;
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

    /** Informational hint OCTO sends to integrators; may be empty. */
    public String apiMessageForDevelopers() {
        return apiMessageForDevelopers;
    }
}
```

`OctoNetworkException.java`:
```java
package io.github.davlatov284.octo.exception;

/**
 * Thrown when the OCTO API cannot be reached (connect/read failure, timeout, interrupt).
 * <p>The library never retries mutating calls automatically — a payment must not be
 * double-fired. After this exception the caller should verify state with
 * {@code payments().status(shopTransactionId)} before retrying.
 */
public final class OctoNetworkException extends OctoException {

    public OctoNetworkException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

`OctoValidationException.java`:
```java
package io.github.davlatov284.octo.exception;

/**
 * Thrown client-side, before any HTTP call, when a request is missing required
 * fields or contains values OCTO would reject.
 */
public final class OctoValidationException extends OctoException {

    public OctoValidationException(String message) {
        super(message);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn -q -pl octo-core test -Dtest='OctoErrorTest,OctoApiExceptionTest'`
Expected: PASS (exit 0)

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): exception hierarchy and OctoError code mapping"
```

---

### Task 3: Model enums (statuses, methods, language, currency, VAT)

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/PaymentStatus.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/RefundStatus.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/TokenStatus.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/PaymentMethod.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/Language.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/Currency.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/Vat.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/model/StatusEnumsTest.java`

- [ ] **Step 1: Write the failing test**

`StatusEnumsTest.java`:
```java
package io.github.davlatov284.octo.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StatusEnumsTest {

    @Test
    void paymentStatusMapsCanonicalValues() {
        assertThat(PaymentStatus.fromApi("created")).isEqualTo(PaymentStatus.CREATED);
        assertThat(PaymentStatus.fromApi("wait_user_action")).isEqualTo(PaymentStatus.WAIT_USER_ACTION);
        assertThat(PaymentStatus.fromApi("waiting_for_capture")).isEqualTo(PaymentStatus.WAITING_FOR_CAPTURE);
        assertThat(PaymentStatus.fromApi("succeeded")).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(PaymentStatus.fromApi("canceled")).isEqualTo(PaymentStatus.CANCELED);
    }

    @Test
    void paymentStatusToleratesDocumentedSpellingVariants() {
        // docs use waiting_user_action on two-stage pages and cancelled in places
        assertThat(PaymentStatus.fromApi("waiting_user_action")).isEqualTo(PaymentStatus.WAIT_USER_ACTION);
        assertThat(PaymentStatus.fromApi("cancelled")).isEqualTo(PaymentStatus.CANCELED);
        assertThat(PaymentStatus.fromApi("SUCCEEDED")).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(PaymentStatus.fromApi(" succeeded ")).isEqualTo(PaymentStatus.SUCCEEDED);
    }

    @Test
    void paymentStatusMapsNonCanonicalDocumentedValues() {
        // set_accept / two-stage pages document these even though statuses.html omits them
        assertThat(PaymentStatus.fromApi("failed")).isEqualTo(PaymentStatus.FAILED);
        assertThat(PaymentStatus.fromApi("pending")).isEqualTo(PaymentStatus.PENDING);
    }

    @Test
    void paymentStatusNeverThrows() {
        assertThat(PaymentStatus.fromApi("weird_new_status")).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(PaymentStatus.fromApi(null)).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(PaymentStatus.fromApi("")).isEqualTo(PaymentStatus.UNKNOWN);
    }

    @Test
    void refundStatusMapping() {
        assertThat(RefundStatus.fromApi("succeeded")).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(RefundStatus.fromApi("failed")).isEqualTo(RefundStatus.FAILED);
        assertThat(RefundStatus.fromApi("pending")).isEqualTo(RefundStatus.PENDING);
        assertThat(RefundStatus.fromApi("weird")).isEqualTo(RefundStatus.UNKNOWN);
        assertThat(RefundStatus.fromApi(null)).isEqualTo(RefundStatus.UNKNOWN);
    }

    @Test
    void tokenStatusMapping() {
        assertThat(TokenStatus.fromApi("active")).isEqualTo(TokenStatus.ACTIVE);
        assertThat(TokenStatus.fromApi("blocked")).isEqualTo(TokenStatus.BLOCKED);
        assertThat(TokenStatus.fromApi("init")).isEqualTo(TokenStatus.INIT);
        assertThat(TokenStatus.fromApi("failed")).isEqualTo(TokenStatus.FAILED);
        assertThat(TokenStatus.fromApi(null)).isEqualTo(TokenStatus.UNKNOWN);
    }

    @Test
    void paymentMethodApiValues() {
        assertThat(PaymentMethod.BANK_CARD.apiValue()).isEqualTo("bank_card");
        assertThat(PaymentMethod.UZCARD.apiValue()).isEqualTo("uzcard");
        assertThat(PaymentMethod.HUMO.apiValue()).isEqualTo("humo");
    }

    @Test
    void languageApiValues() {
        assertThat(Language.EN.apiValue()).isEqualTo("en");
        assertThat(Language.UZ.apiValue()).isEqualTo("uz");
        assertThat(Language.RU.apiValue()).isEqualTo("ru");
    }

    @Test
    void currencyConstantsAndPassthrough() {
        assertThat(Currency.UZS.code()).isEqualTo("UZS");
        assertThat(Currency.USD.code()).isEqualTo("USD");
        assertThat(Currency.RUB.code()).isEqualTo("RUB");
        assertThat(Currency.of("eur").code()).isEqualTo("EUR");
        assertThat(Currency.of("UZS")).isEqualTo(Currency.UZS);
        assertThatThrownBy(() -> Currency.of(" ")).isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> Currency.of(null)).isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }

    @Test
    void vatCodes() {
        assertThat(Vat.NONE.code()).isEqualTo(0);
        assertThat(Vat.INCLUDED.code()).isEqualTo(1);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=StatusEnumsTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement the enums**

`PaymentStatus.java`:
```java
package io.github.davlatov284.octo.model;

import java.util.Locale;

/**
 * OCTO transaction status (docs §7). Parsing is lenient: documented spelling
 * variants are normalized and anything else maps to {@link #UNKNOWN} — the raw
 * string stays available on response objects.
 */
public enum PaymentStatus {
    /** Payment registered, nothing happened yet. */
    CREATED,
    /** Waiting for the customer (e.g. entering the OTP code). */
    WAIT_USER_ACTION,
    /** Two-stage payment: funds are held, waiting for merchant capture/cancel. */
    WAITING_FOR_CAPTURE,
    /** Payment completed successfully. */
    SUCCEEDED,
    /** Payment canceled. */
    CANCELED,
    /** Payment failed (appears in set_accept/two-stage responses; not in the canonical statuses.html list). */
    FAILED,
    /** Operation still in progress (two-stage/set_accept contexts; not in the canonical statuses.html list). */
    PENDING,
    /** Any status value this library version does not know. */
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static PaymentStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "created" -> CREATED;
            case "wait_user_action", "waiting_user_action" -> WAIT_USER_ACTION;
            case "waiting_for_capture" -> WAITING_FOR_CAPTURE;
            case "succeeded" -> SUCCEEDED;
            case "canceled", "cancelled" -> CANCELED;
            case "failed" -> FAILED;
            case "pending" -> PENDING;
            default -> UNKNOWN;
        };
    }
}
```

`RefundStatus.java`:
```java
package io.github.davlatov284.octo.model;

import java.util.Locale;

/** Result status of a refund operation. */
public enum RefundStatus {
    SUCCEEDED,
    FAILED,
    PENDING,
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static RefundStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "succeeded" -> SUCCEEDED;
            case "failed" -> FAILED;
            case "pending" -> PENDING;
            default -> UNKNOWN;
        };
    }
}
```

`TokenStatus.java`:
```java
package io.github.davlatov284.octo.model;

import java.util.Locale;

/** Card token status (tokenization flow). */
public enum TokenStatus {
    /** Token usable for payments. */
    ACTIVE,
    /** Token revoked via block_card_token. */
    BLOCKED,
    /** Binding/authorization still in progress. */
    INIT,
    /** Binding failed. */
    FAILED,
    UNKNOWN;

    /** Lenient mapping from the raw API value; never throws. */
    public static TokenStatus fromApi(String raw) {
        if (raw == null) {
            return UNKNOWN;
        }
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "active" -> ACTIVE;
            case "blocked" -> BLOCKED;
            case "init" -> INIT;
            case "failed" -> FAILED;
            default -> UNKNOWN;
        };
    }
}
```

`PaymentMethod.java`:
```java
package io.github.davlatov284.octo.model;

/** Payment instrument accepted by OCTO. */
public enum PaymentMethod {
    /** International cards (Visa / MasterCard). */
    BANK_CARD("bank_card"),
    /** Uzcard local cards. */
    UZCARD("uzcard"),
    /** Humo local cards. */
    HUMO("humo");

    private final String apiValue;

    PaymentMethod(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Exact string the OCTO API expects. */
    public String apiValue() {
        return apiValue;
    }
}
```

`Language.java`:
```java
package io.github.davlatov284.octo.model;

/** Language of the hosted OCTO payment page. */
public enum Language {
    EN("en"),
    UZ("uz"),
    RU("ru");

    private final String apiValue;

    Language(String apiValue) {
        this.apiValue = apiValue;
    }

    /** Exact string the OCTO API expects. */
    public String apiValue() {
        return apiValue;
    }
}
```

`Currency.java`:
```java
package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;

import java.util.Locale;
import java.util.Objects;

/**
 * ISO 4217 currency code value type. OCTO documents UZS, USD, RUB as
 * non-exhaustive examples, so any code passes through {@link #of(String)}.
 */
public final class Currency {

    public static final Currency UZS = new Currency("UZS");
    public static final Currency USD = new Currency("USD");
    public static final Currency RUB = new Currency("RUB");

    private final String code;

    private Currency(String code) {
        this.code = code;
    }

    /** Creates a currency from any non-blank code (normalized to upper case). */
    public static Currency of(String code) {
        if (code == null || code.isBlank()) {
            throw new OctoValidationException("currency code must not be blank");
        }
        return new Currency(code.trim().toUpperCase(Locale.ROOT));
    }

    /** The upper-case currency code sent to the API. */
    public String code() {
        return code;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Currency c && code.equals(c.code);
    }

    @Override
    public int hashCode() {
        return Objects.hash(code);
    }

    @Override
    public String toString() {
        return code;
    }
}
```

`Vat.java`:
```java
package io.github.davlatov284.octo.model;

/** VAT flag for a fiscalization basket item ({@code nds} field). */
public enum Vat {
    /** 0 — price contains no VAT. */
    NONE(0),
    /** 1 — VAT included in the price. */
    INCLUDED(1);

    private final int code;

    Vat(int code) {
        this.code = code;
    }

    /** Numeric value the OCTO API expects in the {@code nds} field. */
    public int code() {
        return code;
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=StatusEnumsTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): status/method/language/currency/vat model types with lenient parsing"
```

---

### Task 4: CardExpiry, CardVendor, DeclineReason

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/CardExpiry.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/CardVendor.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/DeclineReason.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/model/CardExpiryTest.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/model/DeclineReasonTest.java`

- [ ] **Step 1: Write the failing tests**

`CardExpiryTest.java`:
```java
package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CardExpiryTest {

    @Test
    void serializesAsYymm() {
        // doc examples: "2602" = Feb 2026, "2601", "2006"
        assertThat(CardExpiry.of(26, 2).toApiValue()).isEqualTo("2602");
        assertThat(CardExpiry.of(26, 12).toApiValue()).isEqualTo("2612");
        assertThat(CardExpiry.of(6, 1).toApiValue()).isEqualTo("0601");
    }

    @Test
    void acceptsFourDigitYear() {
        assertThat(CardExpiry.of(2026, 2).toApiValue()).isEqualTo("2602");
    }

    @Test
    void rejectsInvalidMonth() {
        assertThatThrownBy(() -> CardExpiry.of(26, 0)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> CardExpiry.of(26, 13)).isInstanceOf(OctoValidationException.class);
    }

    @Test
    void rejectsInvalidYear() {
        assertThatThrownBy(() -> CardExpiry.of(-1, 5)).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> CardExpiry.of(100, 5)).isInstanceOf(OctoValidationException.class);
    }
}
```

`DeclineReasonTest.java`:
```java
package io.github.davlatov284.octo.model;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DeclineReasonTest {

    @Test
    void looksUpHumoCodes() {
        assertThat(DeclineReason.fromCode(CardVendor.HUMO, 116)).contains(DeclineReason.HUMO_INSUFFICIENT_FUNDS);
        assertThat(DeclineReason.HUMO_INSUFFICIENT_FUNDS.code()).isEqualTo(116);
        assertThat(DeclineReason.HUMO_INSUFFICIENT_FUNDS.vendor()).isEqualTo(CardVendor.HUMO);
        assertThat(DeclineReason.HUMO_INSUFFICIENT_FUNDS.description()).contains("sufficient funds");
    }

    @Test
    void looksUpUzcardCodes() {
        assertThat(DeclineReason.fromCode(CardVendor.UZCARD, 15)).contains(DeclineReason.UZCARD_CARD_BLOCKED);
        assertThat(DeclineReason.fromCode(CardVendor.UZCARD, 702)).contains(DeclineReason.UZCARD_UNIRED_NOT_ALLOWED);
    }

    @Test
    void unknownCodeIsEmpty() {
        assertThat(DeclineReason.fromCode(CardVendor.HUMO, 9999)).isEmpty();
        // code 116 is Humo, not Uzcard
        assertThat(DeclineReason.fromCode(CardVendor.UZCARD, 116)).isEmpty();
    }

    @Test
    void coversFullDocumentedTables() {
        long humo = java.util.Arrays.stream(DeclineReason.values()).filter(d -> d.vendor() == CardVendor.HUMO).count();
        long uzcard = java.util.Arrays.stream(DeclineReason.values()).filter(d -> d.vendor() == CardVendor.UZCARD).count();
        assertThat(humo).isEqualTo(31);   // codes 100..130
        assertThat(uzcard).isEqualTo(7);  // 9,10,11,12,15,500,702
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -pl octo-core test -Dtest='CardExpiryTest,DeclineReasonTest'`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`CardExpiry.java`:
```java
package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;

/**
 * Card expiry date. OCTO doc pages contradict each other on the wire format
 * (YYMM vs MMYY); every example in the docs is YYMM ("2602" = Feb 2026), so this
 * type always serializes YYMM and shields callers from the ambiguity.
 *
 * @param yearTwoDigits last two digits of the year (0–99)
 * @param month         calendar month (1–12)
 */
public record CardExpiry(int yearTwoDigits, int month) {

    public CardExpiry {
        if (yearTwoDigits < 0 || yearTwoDigits > 99) {
            throw new OctoValidationException("expiry year must be 0..99 (two digits), got " + yearTwoDigits);
        }
        if (month < 1 || month > 12) {
            throw new OctoValidationException("expiry month must be 1..12, got " + month);
        }
    }

    /**
     * Creates an expiry. Accepts either a two-digit year (26) or a four-digit
     * year (2026).
     */
    public static CardExpiry of(int year, int month) {
        int y = year >= 100 ? year % 100 : year;
        if (year >= 100 && (year < 2000 || year > 2099)) {
            throw new OctoValidationException("four-digit expiry year must be 2000..2099, got " + year);
        }
        return new CardExpiry(y, month);
    }

    /** The YYMM string the OCTO API expects, e.g. {@code "2602"}. */
    public String toApiValue() {
        return String.format(java.util.Locale.ROOT, "%02d%02d", yearTwoDigits, month);
    }
}
```

`CardVendor.java`:
```java
package io.github.davlatov284.octo.model;

/** Card processor vendor for decline-code lookup. */
public enum CardVendor {
    HUMO,
    UZCARD
}
```

`DeclineReason.java` (full documented tables — docs §12):
```java
package io.github.davlatov284.octo.model;

import java.util.Optional;

/**
 * Processor decline codes from the OCTO documentation (Humo 100–130, Uzcard).
 * OCTO surfaces these inside error/processing messages; this enum is a
 * developer-facing decoder: {@code DeclineReason.fromCode(CardVendor.HUMO, 116)}.
 */
public enum DeclineReason {
    HUMO_GENERAL(CardVendor.HUMO, 100, "Decline: General, no comments"),
    HUMO_EXPIRED_CARD(CardVendor.HUMO, 101, "Decline: Expired card"),
    HUMO_SUSPECTED_FRAUD(CardVendor.HUMO, 102, "Decline: Suspected fraud"),
    HUMO_CONTACT_ACQUIRER(CardVendor.HUMO, 103, "Decline: Card acceptor contact acquirer"),
    HUMO_RESTRICTED_CARD(CardVendor.HUMO, 104, "Decline: Restricted card"),
    HUMO_CALL_ACQUIRER_SECURITY(CardVendor.HUMO, 105, "Decline: Card acceptor call acquirer's security department"),
    HUMO_PIN_TRIES_EXCEEDED(CardVendor.HUMO, 106, "Decline: Allowable PIN tries exceeded"),
    HUMO_REFER_TO_ISSUER(CardVendor.HUMO, 107, "Decline: Refer to card issuer"),
    HUMO_REFER_TO_ISSUER_SPECIAL(CardVendor.HUMO, 108, "Decline: Refer to card issuer's special conditions"),
    HUMO_INVALID_MERCHANT(CardVendor.HUMO, 109, "Decline: Invalid merchant"),
    HUMO_INVALID_AMOUNT(CardVendor.HUMO, 110, "Decline: Invalid amount"),
    HUMO_INVALID_CARD_NUMBER(CardVendor.HUMO, 111, "Decline: Invalid card number"),
    HUMO_PIN_REQUIRED(CardVendor.HUMO, 112, "Decline: PIN data required"),
    HUMO_UNACCEPTABLE_FEE(CardVendor.HUMO, 113, "Decline: Unacceptable fee"),
    HUMO_NO_ACCOUNT_TYPE(CardVendor.HUMO, 114, "Decline: No account of type requested"),
    HUMO_FUNCTION_NOT_SUPPORTED(CardVendor.HUMO, 115, "Decline: Requested function not supported"),
    HUMO_INSUFFICIENT_FUNDS(CardVendor.HUMO, 116, "Decline: Not sufficient funds"),
    HUMO_INCORRECT_PIN(CardVendor.HUMO, 117, "Decline: Incorrect PIN"),
    HUMO_NO_CARD_RECORD(CardVendor.HUMO, 118, "Decline: No card record"),
    HUMO_NOT_PERMITTED_CARDHOLDER(CardVendor.HUMO, 119, "Decline: Transaction not permitted to cardholder"),
    HUMO_NOT_PERMITTED_TERMINAL(CardVendor.HUMO, 120, "Decline: Transaction not permitted to terminal"),
    HUMO_AMOUNT_LIMIT(CardVendor.HUMO, 121, "Decline: Exceeds withdrawal amount limit"),
    HUMO_SECURITY_VIOLATION(CardVendor.HUMO, 122, "Decline: Security violation"),
    HUMO_FREQUENCY_LIMIT(CardVendor.HUMO, 123, "Decline: Exceeds withdrawal frequency limit"),
    HUMO_LAW_VIOLATION(CardVendor.HUMO, 124, "Decline: Violation of law"),
    HUMO_CARD_NOT_EFFECTIVE(CardVendor.HUMO, 125, "Decline: Card not effective"),
    HUMO_INVALID_PIN_BLOCK(CardVendor.HUMO, 126, "Decline: Invalid PIN block"),
    HUMO_PIN_LENGTH_ERROR(CardVendor.HUMO, 127, "Decline: PIN length error"),
    HUMO_PIN_KEY_SYNC(CardVendor.HUMO, 128, "Decline: PIN key sync error"),
    HUMO_COUNTERFEIT_CARD(CardVendor.HUMO, 129, "Decline: Suspected counterfeit card"),
    HUMO_CARDHOLDER_WISH(CardVendor.HUMO, 130, "Decline: By cardholder's wish"),

    UZCARD_WRONG_PAN(CardVendor.UZCARD, 9, "Wrong pan"),
    UZCARD_WRONG_EXPIRY(CardVendor.UZCARD, 10, "Wrong card expired date"),
    UZCARD_UNAVAILABLE(CardVendor.UZCARD, 11, "Uzcard unavailable"),
    UZCARD_NOT_FOUND_OR_EXPIRED(CardVendor.UZCARD, 12, "Uzcard card not found / Card expired"),
    UZCARD_CARD_BLOCKED(CardVendor.UZCARD, 15, "Card is blocked"),
    UZCARD_VERIFICATION_NOT_FOUND(CardVendor.UZCARD, 500, "Verification record not found"),
    UZCARD_UNIRED_NOT_ALLOWED(CardVendor.UZCARD, 702, "Unired card not allowed");

    private final CardVendor vendor;
    private final int code;
    private final String description;

    DeclineReason(CardVendor vendor, int code, String description) {
        this.vendor = vendor;
        this.code = code;
        this.description = description;
    }

    public CardVendor vendor() {
        return vendor;
    }

    public int code() {
        return code;
    }

    public String description() {
        return description;
    }

    /** Looks up a decline reason by vendor and numeric code. */
    public static Optional<DeclineReason> fromCode(CardVendor vendor, int code) {
        for (DeclineReason d : values()) {
            if (d.vendor == vendor && d.code == code) {
                return Optional.of(d);
            }
        }
        return Optional.empty();
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn -q -pl octo-core test -Dtest='CardExpiryTest,DeclineReasonTest'`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): CardExpiry YYMM value type, DeclineReason processor tables"
```

---

### Task 5: BasketItem (fiscalization)

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/model/BasketItem.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/model/BasketItemTest.java`

- [ ] **Step 1: Write the failing test**

`BasketItemTest.java`:
```java
package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BasketItemTest {

    private BasketItem.Builder valid() {
        return BasketItem.builder()
                .positionDesc("Salted or brackish water fish")
                .count(BigDecimal.ONE)
                .price(new BigDecimal("100.0"))
                .spic("00305001001000000")
                .packageCode("1425207")
                .vat(Vat.INCLUDED)
                .inn("123456");
    }

    @Test
    void buildsWithInn() {
        BasketItem item = valid().build();
        assertThat(item.positionDesc()).isEqualTo("Salted or brackish water fish");
        assertThat(item.count()).isEqualTo(BigDecimal.ONE);
        assertThat(item.price()).isEqualTo(new BigDecimal("100.0"));
        assertThat(item.spic()).isEqualTo("00305001001000000");
        assertThat(item.packageCode()).isEqualTo("1425207");
        assertThat(item.vat()).isEqualTo(Vat.INCLUDED);
        assertThat(item.inn()).isEqualTo("123456");
        assertThat(item.pinfl()).isNull();
    }

    @Test
    void buildsWithPinfl() {
        BasketItem item = valid().inn(null).pinfl("30101011234567").build();
        assertThat(item.pinfl()).isEqualTo("30101011234567");
        assertThat(item.inn()).isNull();
    }

    @Test
    void rejectsBothInnAndPinfl() {
        assertThatThrownBy(() -> valid().pinfl("30101011234567").build())
                .isInstanceOf(OctoValidationException.class)
                .hasMessageContaining("inn")
                .hasMessageContaining("pinfl");
    }

    @Test
    void rejectsNeitherInnNorPinfl() {
        assertThatThrownBy(() -> valid().inn(null).build())
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void rejectsMissingRequiredFields() {
        assertThatThrownBy(() -> BasketItem.builder().build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().positionDesc(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().count(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().price(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().packageCode(null).build()).isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> valid().vat(null).build()).isInstanceOf(OctoValidationException.class);
    }

    @Test
    void spicIsOptional() {
        assertThat(valid().spic(null).build().spic()).isNull();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=BasketItemTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement `BasketItem.java`**

```java
package io.github.davlatov284.octo.model;

import io.github.davlatov284.octo.exception.OctoValidationException;

import java.math.BigDecimal;

/**
 * One fiscalization (OFD) basket position. Legal entities identify with
 * {@code inn}, individual entrepreneurs with {@code pinfl} — exactly one must
 * be set. The spic/package_code pair must be pre-registered with OCTO,
 * otherwise the API rejects the payment with HTTP 403.
 */
public final class BasketItem {

    private final String positionDesc;
    private final BigDecimal count;
    private final BigDecimal price;
    private final String spic;
    private final String packageCode;
    private final Vat vat;
    private final String inn;
    private final String pinfl;

    private BasketItem(Builder b) {
        this.positionDesc = b.positionDesc;
        this.count = b.count;
        this.price = b.price;
        this.spic = b.spic;
        this.packageCode = b.packageCode;
        this.vat = b.vat;
        this.inn = b.inn;
        this.pinfl = b.pinfl;
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Item name shown on the fiscal receipt. */
    public String positionDesc() {
        return positionDesc;
    }

    public BigDecimal count() {
        return count;
    }

    public BigDecimal price() {
        return price;
    }

    /** IKPU/SPIC classifier code; optional. */
    public String spic() {
        return spic;
    }

    public String packageCode() {
        return packageCode;
    }

    public Vat vat() {
        return vat;
    }

    /** Merchant TIN (legal entities); mutually exclusive with {@link #pinfl()}. */
    public String inn() {
        return inn;
    }

    /** PINFL (individual entrepreneurs); mutually exclusive with {@link #inn()}. */
    public String pinfl() {
        return pinfl;
    }

    public static final class Builder {
        private String positionDesc;
        private BigDecimal count;
        private BigDecimal price;
        private String spic;
        private String packageCode;
        private Vat vat;
        private String inn;
        private String pinfl;

        public Builder positionDesc(String positionDesc) {
            this.positionDesc = positionDesc;
            return this;
        }

        public Builder count(BigDecimal count) {
            this.count = count;
            return this;
        }

        public Builder price(BigDecimal price) {
            this.price = price;
            return this;
        }

        public Builder spic(String spic) {
            this.spic = spic;
            return this;
        }

        public Builder packageCode(String packageCode) {
            this.packageCode = packageCode;
            return this;
        }

        public Builder vat(Vat vat) {
            this.vat = vat;
            return this;
        }

        public Builder inn(String inn) {
            this.inn = inn;
            return this;
        }

        public Builder pinfl(String pinfl) {
            this.pinfl = pinfl;
            return this;
        }

        public BasketItem build() {
            require(positionDesc != null && !positionDesc.isBlank(), "positionDesc is required");
            require(count != null && count.signum() > 0, "count is required and must be > 0");
            require(price != null && price.signum() >= 0, "price is required and must be >= 0");
            require(packageCode != null && !packageCode.isBlank(), "packageCode is required");
            require(vat != null, "vat is required");
            boolean hasInn = inn != null && !inn.isBlank();
            boolean hasPinfl = pinfl != null && !pinfl.isBlank();
            require(hasInn != hasPinfl, "exactly one of inn (legal entity) or pinfl (individual entrepreneur) must be set");
            return new BasketItem(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("BasketItem: " + message);
            }
        }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=BasketItemTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): BasketItem with inn/pinfl XOR validation"
```

---

### Task 6: Internal transport (OctoJson, OctoConfig, OctoHttpTransport)

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/internal/OctoJson.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/internal/OctoConfig.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/internal/OctoHttpTransport.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/internal/OctoHttpTransportTest.java`

- [ ] **Step 1: Write the failing test**

`OctoHttpTransportTest.java`:
```java
package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.exception.OctoNetworkException;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class OctoHttpTransportTest {

    private static OctoConfig config(String baseUrl) {
        return new OctoConfig(123L, "s3cret", false, baseUrl, Language.UZ,
                null, null, null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
    }

    private static OctoHttpTransport transport(WireMockRuntimeInfo wm) {
        return new OctoHttpTransport(config(wm.getHttpBaseUrl()));
    }

    @Test
    void injectsCredentialsWhenRequested(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson("{\"error\":0,\"data\":{\"x\":1}}")));

        ObjectNode body = OctoJson.newObject().put("a", "b");
        JsonNode data = transport(wm).postData("/prepare_payment", body, true);

        assertThat(data.path("x").asInt()).isEqualTo(1);
        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withHeader("Content-Type", containing("application/json"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.a", equalTo("b"))));
    }

    @Test
    void omitsCredentialsWhenNotRequested(WireMockRuntimeInfo wm) {
        stubFor(post("/check_sms_key").willReturn(okJson("{\"error\":0,\"data\":{}}")));

        transport(wm).postData("/check_sms_key", OctoJson.newObject().put("smsKey", "1"), false);

        verify(postRequestedFor(urlEqualTo("/check_sms_key"))
                .withRequestBody(notMatching("(?s).*octo_secret.*")));
    }

    @Test
    void apiErrorBecomesOctoApiException(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson(
                "{\"error\":22,\"errMessage\":\"Wrong amount to refund.\",\"data\":null,\"apiMessageForDevelopers\":\"hint\"}")));

        assertThatThrownBy(() -> transport(wm).postData("/refund", OctoJson.newObject(), true))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.errorCode()).isEqualTo(22);
                    assertThat(e.error()).isEqualTo(OctoError.WRONG_REFUND_AMOUNT);
                    assertThat(e.errMessage()).isEqualTo("Wrong amount to refund.");
                    assertThat(e.apiMessageForDevelopers()).isEqualTo("hint");
                });
    }

    @Test
    void fallsBackToDeprecatedErrorMessageField(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(okJson("{\"error\":7,\"errorMessage\":\"Legacy text\",\"data\":null}")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.errMessage()).isEqualTo("Legacy text"));
    }

    @Test
    void nonJsonBodyBecomesOctoApiExceptionWithStatus(WireMockRuntimeInfo wm) {
        stubFor(post("/x").willReturn(aResponse().withStatus(502).withBody("Bad gateway")));

        assertThatThrownBy(() -> transport(wm).postData("/x", OctoJson.newObject(), false))
                .isInstanceOfSatisfying(OctoApiException.class, e -> {
                    assertThat(e.error()).isEqualTo(OctoError.UNKNOWN);
                    assertThat(e.getMessage()).contains("502");
                });
    }

    @Test
    void connectionFailureBecomesOctoNetworkException() {
        OctoHttpTransport dead = new OctoHttpTransport(config("http://127.0.0.1:1"));

        assertThatThrownBy(() -> dead.postData("/x", OctoJson.newObject(), false))
                .isInstanceOf(OctoNetworkException.class);
    }

    @Test
    void getDataUnwrapsEnvelope(WireMockRuntimeInfo wm) {
        stubFor(get("/verificationInfo/abc").willReturn(okJson(
                "{\"error\":0,\"errMessage\":\"\",\"data\":{\"verifyId\":819}}")));

        JsonNode data = transport(wm).getData("/verificationInfo/abc");

        assertThat(data.path("verifyId").asLong()).isEqualTo(819L);
    }

    @Test
    void postRootReturnsTopLevelForBlockCardTokenQuirk(WireMockRuntimeInfo wm) {
        // block_card_token returns status at TOP level, not under data
        stubFor(post("/block_card_token").willReturn(okJson(
                "{\"error\":0,\"errMessage\":null,\"status\":\"blocked\"}")));

        JsonNode root = transport(wm).postRoot("/block_card_token", OctoJson.newObject(), true);

        assertThat(root.path("status").asText()).isEqualTo("blocked");
    }

    @Test
    void jsonHelpersHandleMissingAndNull() {
        JsonNode n = OctoJson.read("{\"a\":\"x\",\"b\":null,\"c\":12.5,\"d\":\"819\"}");
        assertThat(OctoJson.text(n, "a")).isEqualTo("x");
        assertThat(OctoJson.text(n, "b")).isNull();
        assertThat(OctoJson.text(n, "missing")).isNull();
        assertThat(OctoJson.decimal(n, "c")).isEqualByComparingTo("12.5");
        assertThat(OctoJson.decimal(n, "a")).isNull();
        assertThat(OctoJson.longValue(n, "d")).isEqualTo(819L); // textual numbers tolerated
        assertThat(OctoJson.longValue(n, "missing")).isNull();
        assertThat(OctoJson.intValue(n, "c")).isEqualTo(12);
        assertThat(OctoJson.boolValue(n, "missing")).isNull();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=OctoHttpTransportTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`OctoJson.java`:
```java
package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoValidationException;

import java.math.BigDecimal;

/**
 * Internal shared JSON plumbing. Not part of the public API — may change
 * without notice between minor versions.
 */
public final class OctoJson {

    public static final ObjectMapper MAPPER = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private OctoJson() {
    }

    public static ObjectNode newObject() {
        return MAPPER.createObjectNode();
    }

    public static JsonNode read(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            throw new OctoValidationException("Malformed JSON: " + e.getMessage());
        }
    }

    /** Field as text, or null when missing/null. */
    public static String text(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isMissingNode() || v.isNull() ? null : v.asText();
    }

    /** Field as BigDecimal, or null when missing/null/non-numeric. */
    public static BigDecimal decimal(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isNumber() ? v.decimalValue() : null;
    }

    /** Field as Long; tolerates textual numbers ("819"); null when missing/null. */
    public static Long longValue(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        return v.asLong();
    }

    /** Field as Integer; tolerates textual numbers; null when missing/null. */
    public static Integer intValue(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        return v.asInt();
    }

    /** Field as Boolean, or null when missing/null. */
    public static Boolean boolValue(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (v.isMissingNode() || v.isNull()) {
            return null;
        }
        return v.asBoolean();
    }
}
```

`OctoConfig.java`:
```java
package io.github.davlatov284.octo.internal;

import io.github.davlatov284.octo.model.Language;

import java.time.Duration;

/**
 * Immutable resolved client configuration. Built by {@code OctoClient.Builder};
 * internal — constructor signature may change between minor versions.
 */
public record OctoConfig(
        long shopId,
        String secret,
        boolean testMode,
        String baseUrl,
        Language language,
        String defaultReturnUrl,
        String defaultNotifyUrl,
        String notificationKey,
        boolean defaultAutoCapture,
        boolean verifyStatusOnNotification,
        Duration connectTimeout,
        Duration requestTimeout) {
}
```

`OctoHttpTransport.java`:
```java
package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoNetworkException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

/**
 * Internal HTTP layer: injects merchant credentials, sends JSON, unwraps the
 * standard OCTO response envelope ({@code error}/{@code errMessage}/{@code data})
 * and converts failures into the library exception hierarchy.
 */
public final class OctoHttpTransport {

    private static final Logger log = LoggerFactory.getLogger(OctoHttpTransport.class);

    private final OctoConfig config;
    private final HttpClient http;

    public OctoHttpTransport(OctoConfig config) {
        this.config = config;
        this.http = HttpClient.newBuilder()
                .connectTimeout(config.connectTimeout())
                .build();
    }

    /** POST and return the {@code data} node of the envelope. */
    public JsonNode postData(String path, ObjectNode body, boolean withCredentials) {
        return postRoot(path, body, withCredentials).path("data");
    }

    /**
     * POST and return the whole envelope root (after the error check) — needed
     * for quirky endpoints like {@code /block_card_token} that put fields at the
     * top level instead of under {@code data}.
     */
    public JsonNode postRoot(String path, ObjectNode body, boolean withCredentials) {
        if (withCredentials) {
            body.put("octo_shop_id", config.shopId());
            body.put("octo_secret", config.secret());
        }
        HttpRequest request = HttpRequest.newBuilder(URI.create(config.baseUrl() + path))
                .timeout(config.requestTimeout())
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        return checkEnvelope(send(request), path);
    }

    /** GET and return the {@code data} node of the envelope. */
    public JsonNode getData(String path) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(config.baseUrl() + path))
                .timeout(config.requestTimeout())
                .header("Content-Type", "application/json")
                .GET()
                .build();
        return checkEnvelope(send(request), path).path("data");
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new OctoNetworkException("I/O error calling OCTO API " + request.uri() + ": " + e.getMessage(), e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new OctoNetworkException("Interrupted calling OCTO API " + request.uri(), e);
        }
    }

    private JsonNode checkEnvelope(HttpResponse<String> response, String path) {
        JsonNode root;
        try {
            root = OctoJson.read(response.body());
        } catch (RuntimeException e) {
            throw new OctoApiException(-1,
                    "HTTP " + response.statusCode() + " from " + path + ": " + abbreviate(response.body()), "");
        }
        int error = root.path("error").asInt(0);
        if (error != 0) {
            String message = OctoJson.text(root, "errMessage");
            if (message == null) {
                message = OctoJson.text(root, "errorMessage"); // deprecated duplicate
            }
            log.debug("OCTO API {} answered error {}: {}", path, error, message);
            throw new OctoApiException(error, message, root.path("apiMessageForDevelopers").asText(""));
        }
        return root;
    }

    private static String abbreviate(String body) {
        if (body == null) {
            return "";
        }
        return body.length() <= 200 ? body : body.substring(0, 200) + "…";
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=OctoHttpTransportTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): internal HTTP transport with credential injection and envelope unwrap"
```

---

### Task 7: CreatePaymentRequest + Payment + PaymentsApi.create

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payment/CreatePaymentRequest.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payment/Payment.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payment/PaymentsApi.java` (create only; other methods in Task 8)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payment/PaymentsApiCreateTest.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payment/CreatePaymentRequestTest.java`

- [ ] **Step 1: Write the failing tests**

`CreatePaymentRequestTest.java`:
```java
package io.github.davlatov284.octo.payment;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.Currency;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CreatePaymentRequestTest {

    @Test
    void requiresAmountAndDescription() {
        assertThatThrownBy(() -> CreatePaymentRequest.builder().description("x").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("amount");
        assertThatThrownBy(() -> CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("description");
    }

    @Test
    void rejectsNonPositiveAmount() {
        assertThatThrownBy(() -> CreatePaymentRequest.builder()
                .amount(BigDecimal.ZERO, Currency.UZS).description("x").build())
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void twoStageSetsAutoCaptureFalse() {
        CreatePaymentRequest r = CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").twoStage().build();
        assertThat(r.autoCapture()).isFalse();
    }

    @Test
    void optionalFieldsDefaultToNull() {
        CreatePaymentRequest r = CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build();
        assertThat(r.shopTransactionId()).isNull();
        assertThat(r.autoCapture()).isNull();
        assertThat(r.test()).isNull();
        assertThat(r.userId()).isNull();
        assertThat(r.basket()).isEmpty();
        assertThat(r.paymentMethods()).isEmpty();
        assertThat(r.ttlMinutes()).isNull();
    }

    @Test
    void userRequiresAllThreeFields() {
        assertThatThrownBy(() -> CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x")
                .user("u1", null, "a@b.c").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("user");
    }
}
```

`PaymentsApiCreateTest.java`:
```java
package io.github.davlatov284.octo.payment;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.model.PaymentMethod;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.Vat;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class PaymentsApiCreateTest {

    // verbatim shape from docs §2.1 (with legacy top-level duplicates)
    private static final String PREPARE_OK = """
            {
              "error": 0,
              "data": {
                "shop_transaction_id": "order-42",
                "octo_payment_UUID": "e3f40dc3-4955-412a-853a-2ddd28d3201f",
                "status": "created",
                "octo_pay_url": "https://pay2.octo.uz/pay/e3f40dc3-4955-412a-853a-2ddd28d3201f?language=uz",
                "refunded_sum": 0,
                "total_sum": 1000.0
              },
              "apiMessageForDevelopers": "",
              "shop_transaction_id": "LEGACY-IGNORE-ME",
              "octo_payment_UUID": "LEGACY-IGNORE-ME",
              "status": "LEGACY-IGNORE-ME",
              "octo_pay_url": "LEGACY-IGNORE-ME",
              "refunded_sum": 999,
              "total_sum": 999
            }""";

    private static PaymentsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", true, wm.getHttpBaseUrl(), Language.UZ,
                "https://shop.uz/return", "https://shop.uz/octo/callback", null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new PaymentsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void sendsFullContractAndParsesDataOnly(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        Payment p = api(wm).create(CreatePaymentRequest.builder()
                .shopTransactionId("order-42")
                .amount(new BigDecimal("1000.00"), Currency.UZS)
                .description("TEST_PAYMENT")
                .user("Elbek", "998901234567", "client@mail.com")
                .paymentMethods(PaymentMethod.BANK_CARD, PaymentMethod.UZCARD)
                .ttlMinutes(15)
                .build());

        // response parsed from data.*, legacy top-level duplicates ignored
        assertThat(p.uuid()).isEqualTo("e3f40dc3-4955-412a-853a-2ddd28d3201f");
        assertThat(p.payUrl()).startsWith("https://pay2.octo.uz/pay/");
        assertThat(p.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(p.rawStatus()).isEqualTo("created");
        assertThat(p.shopTransactionId()).isEqualTo("order-42");
        assertThat(p.totalSum()).isEqualByComparingTo("1000.0");
        assertThat(p.refundedSum()).isEqualByComparingTo("0");

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id", equalTo("order-42")))
                .withRequestBody(matchingJsonPath("$.auto_capture", equalTo("true")))
                .withRequestBody(matchingJsonPath("$.test", equalTo("true")))   // from config testMode
                .withRequestBody(matchingJsonPath("$.init_time", matching("\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}")))
                .withRequestBody(matchingJsonPath("$.user_data.user_id", equalTo("Elbek")))
                .withRequestBody(matchingJsonPath("$.user_data.phone", equalTo("998901234567")))
                .withRequestBody(matchingJsonPath("$.user_data.email", equalTo("client@mail.com")))
                .withRequestBody(matchingJsonPath("$.total_sum", equalTo("1000.0"))) // Jayway JsonPath parses numbers as Double — trailing zero lost in assertion (wire value stays 1000.00)
                .withRequestBody(matchingJsonPath("$.currency", equalTo("UZS")))
                .withRequestBody(matchingJsonPath("$.description", equalTo("TEST_PAYMENT")))
                .withRequestBody(matchingJsonPath("$.payment_methods[0].method", equalTo("bank_card")))
                .withRequestBody(matchingJsonPath("$.payment_methods[1].method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.return_url", equalTo("https://shop.uz/return")))     // config default
                .withRequestBody(matchingJsonPath("$.notify_url", equalTo("https://shop.uz/octo/callback"))) // config default
                .withRequestBody(matchingJsonPath("$.language", equalTo("uz")))
                .withRequestBody(matchingJsonPath("$.ttl", equalTo("15"))));
    }

    @Test
    void generatesShopTransactionIdWhenAbsent(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id",
                        matching("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))));
    }

    @Test
    void twoStageSendsAutoCaptureFalse(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").twoStage().build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.auto_capture", equalTo("false"))));
    }

    @Test
    void sendsBasketWithFiscalFields(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api(wm).create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("100.0"), Currency.UZS).description("fish")
                .addBasketItem(BasketItem.builder()
                        .positionDesc("Salted fish").count(BigDecimal.ONE)
                        .price(new BigDecimal("100.0")).spic("00305001001000000")
                        .packageCode("1425207").vat(Vat.INCLUDED).inn("123456").build())
                .build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.basket[0].position_desc", equalTo("Salted fish")))
                .withRequestBody(matchingJsonPath("$.basket[0].count", equalTo("1")))
                .withRequestBody(matchingJsonPath("$.basket[0].price", equalTo("100.0")))
                .withRequestBody(matchingJsonPath("$.basket[0].spic", equalTo("00305001001000000")))
                .withRequestBody(matchingJsonPath("$.basket[0].package_code", equalTo("1425207")))
                .withRequestBody(matchingJsonPath("$.basket[0].nds", equalTo("1")))
                .withRequestBody(matchingJsonPath("$.basket[0].inn", equalTo("123456"))));
    }

    @Test
    void omitsAbsentOptionalFields(WireMockRuntimeInfo wm) {
        OctoConfig bare = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        PaymentsApi api = new PaymentsApi(new OctoHttpTransport(bare), bare);
        stubFor(post("/prepare_payment").willReturn(okJson(PREPARE_OK)));

        api.create(CreatePaymentRequest.builder()
                .amount(new BigDecimal("10"), Currency.UZS).description("x").build());

        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(notMatching("(?s).*user_data.*"))
                .withRequestBody(notMatching("(?s).*basket.*"))
                .withRequestBody(notMatching("(?s).*payment_methods.*"))
                .withRequestBody(notMatching("(?s).*return_url.*"))
                .withRequestBody(notMatching("(?s).*notify_url.*"))
                .withRequestBody(notMatching("(?s).*language.*"))
                .withRequestBody(notMatching("(?s).*ttl.*"))
                .withRequestBody(matchingJsonPath("$.test", equalTo("false"))));
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -pl octo-core test -Dtest='CreatePaymentRequestTest,PaymentsApiCreateTest'`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`CreatePaymentRequest.java`:
```java
package io.github.davlatov284.octo.payment;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.Currency;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.model.PaymentMethod;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Parameters for creating a payment. Only business data — credentials,
 * {@code init_time} and the {@code test} flag are added by the library.
 * Unset optional values fall back to the {@code OctoClient} defaults.
 */
public final class CreatePaymentRequest {

    private final String shopTransactionId;
    private final BigDecimal amount;
    private final Currency currency;
    private final String description;
    private final Boolean autoCapture;
    private final Boolean test;
    private final String userId;
    private final String userPhone;
    private final String userEmail;
    private final List<BasketItem> basket;
    private final List<PaymentMethod> paymentMethods;
    private final String returnUrl;
    private final String notifyUrl;
    private final Language language;
    private final Integer ttlMinutes;

    private CreatePaymentRequest(Builder b) {
        this.shopTransactionId = b.shopTransactionId;
        this.amount = b.amount;
        this.currency = b.currency;
        this.description = b.description;
        this.autoCapture = b.autoCapture;
        this.test = b.test;
        this.userId = b.userId;
        this.userPhone = b.userPhone;
        this.userEmail = b.userEmail;
        this.basket = List.copyOf(b.basket);
        this.paymentMethods = List.copyOf(b.paymentMethods);
        this.returnUrl = b.returnUrl;
        this.notifyUrl = b.notifyUrl;
        this.language = b.language;
        this.ttlMinutes = b.ttlMinutes;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String shopTransactionId() {
        return shopTransactionId;
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return currency;
    }

    public String description() {
        return description;
    }

    /** Null means "use the client default". */
    public Boolean autoCapture() {
        return autoCapture;
    }

    /** Null means "use the client default". */
    public Boolean test() {
        return test;
    }

    public String userId() {
        return userId;
    }

    public String userPhone() {
        return userPhone;
    }

    public String userEmail() {
        return userEmail;
    }

    public List<BasketItem> basket() {
        return basket;
    }

    public List<PaymentMethod> paymentMethods() {
        return paymentMethods;
    }

    public String returnUrl() {
        return returnUrl;
    }

    public String notifyUrl() {
        return notifyUrl;
    }

    public Language language() {
        return language;
    }

    public Integer ttlMinutes() {
        return ttlMinutes;
    }

    public static final class Builder {
        private String shopTransactionId;
        private BigDecimal amount;
        private Currency currency;
        private String description;
        private Boolean autoCapture;
        private Boolean test;
        private String userId;
        private String userPhone;
        private String userEmail;
        private final List<BasketItem> basket = new ArrayList<>();
        private final List<PaymentMethod> paymentMethods = new ArrayList<>();
        private String returnUrl;
        private String notifyUrl;
        private Language language;
        private Integer ttlMinutes;

        /** Your order/transaction ID. Omit to auto-generate a UUID. */
        public Builder shopTransactionId(String shopTransactionId) {
            this.shopTransactionId = shopTransactionId;
            return this;
        }

        public Builder amount(BigDecimal amount, Currency currency) {
            this.amount = amount;
            this.currency = currency;
            return this;
        }

        public Builder description(String description) {
            this.description = description;
            return this;
        }

        public Builder autoCapture(boolean autoCapture) {
            this.autoCapture = autoCapture;
            return this;
        }

        /** Shorthand for {@code autoCapture(false)} — hold funds, capture later. */
        public Builder twoStage() {
            this.autoCapture = false;
            return this;
        }

        /** Override the client-level test mode for this payment only. */
        public Builder test(boolean test) {
            this.test = test;
            return this;
        }

        /** Customer shown on the payment page. All three fields required by OCTO when present. */
        public Builder user(String userId, String phone, String email) {
            this.userId = userId;
            this.userPhone = phone;
            this.userEmail = email;
            return this;
        }

        public Builder basket(List<BasketItem> items) {
            this.basket.clear();
            this.basket.addAll(items);
            return this;
        }

        public Builder addBasketItem(BasketItem item) {
            this.basket.add(item);
            return this;
        }

        public Builder paymentMethods(PaymentMethod... methods) {
            this.paymentMethods.clear();
            this.paymentMethods.addAll(List.of(methods));
            return this;
        }

        public Builder returnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
            return this;
        }

        public Builder notifyUrl(String notifyUrl) {
            this.notifyUrl = notifyUrl;
            return this;
        }

        public Builder language(Language language) {
            this.language = language;
            return this;
        }

        /** Payment lifetime in minutes ({@code ttl}). */
        public Builder ttlMinutes(int ttlMinutes) {
            this.ttlMinutes = ttlMinutes;
            return this;
        }

        public CreatePaymentRequest build() {
            if (amount == null || currency == null) {
                throw new OctoValidationException("CreatePaymentRequest: amount(amount, currency) is required");
            }
            if (amount.signum() <= 0) {
                throw new OctoValidationException("CreatePaymentRequest: amount must be positive");
            }
            if (description == null || description.isBlank()) {
                throw new OctoValidationException("CreatePaymentRequest: description is required");
            }
            boolean anyUser = userId != null || userPhone != null || userEmail != null;
            boolean allUser = userId != null && userPhone != null && userEmail != null;
            if (anyUser && !allUser) {
                throw new OctoValidationException(
                        "CreatePaymentRequest: user requires all of userId, phone, email (OCTO mandates all three when user_data is sent)");
            }
            return new CreatePaymentRequest(this);
        }
    }
}
```

`Payment.java`:
```java
package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * A created payment. Redirect the customer to {@link #payUrl()} and persist
 * {@link #uuid()} — every later call (capture, refund, fiscal data) needs it.
 */
public record Payment(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        String payUrl,
        BigDecimal totalSum,
        BigDecimal refundedSum) {

    /** Parses the {@code data} node of a prepare_payment response. */
    public static Payment fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new Payment(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(data, "octo_pay_url"),
                OctoJson.decimal(data, "total_sum"),
                OctoJson.decimal(data, "refunded_sum"));
    }
}
```

`PaymentsApi.java` (create only for now):
```java
package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.PaymentMethod;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/**
 * Payment lifecycle operations: create, check status, capture/cancel a
 * two-stage hold, refund.
 *
 * <p>One-stage flow: {@link #create} → redirect customer to
 * {@link Payment#payUrl()} → OCTO calls your {@code notify_url}.
 * Two-stage flow: {@code create(...twoStage())} → funds held
 * ({@code waiting_for_capture}) → {@code capture} or {@code cancel}.
 */
public final class PaymentsApi {

    static final DateTimeFormatter INIT_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    static final ZoneId TASHKENT = ZoneId.of("Asia/Tashkent");

    private final OctoHttpTransport transport;
    private final OctoConfig config;

    /** Internal — obtain via {@code OctoClient.payments()}. */
    public PaymentsApi(OctoHttpTransport transport, OctoConfig config) {
        this.transport = transport;
        this.config = config;
    }

    /**
     * Creates a payment (POST /prepare_payment). Credentials, init_time and
     * defaults are filled in automatically.
     *
     * @throws io.github.davlatov284.octo.exception.OctoApiException if OCTO answers with an error code
     */
    public Payment create(CreatePaymentRequest r) {
        ObjectNode b = io.github.davlatov284.octo.internal.OctoJson.newObject();
        b.put("shop_transaction_id",
                r.shopTransactionId() != null ? r.shopTransactionId() : UUID.randomUUID().toString());
        b.put("auto_capture", r.autoCapture() != null ? r.autoCapture() : config.defaultAutoCapture());
        b.put("test", r.test() != null ? r.test() : config.testMode());
        b.put("init_time", LocalDateTime.now(TASHKENT).format(INIT_TIME));
        if (r.userId() != null) {
            ObjectNode user = b.putObject("user_data");
            user.put("user_id", r.userId());
            user.put("phone", r.userPhone());
            user.put("email", r.userEmail());
        }
        b.put("total_sum", r.amount());
        b.put("currency", r.currency().code());
        b.put("description", r.description());
        if (!r.basket().isEmpty()) {
            ArrayNode basket = b.putArray("basket");
            for (BasketItem item : r.basket()) {
                ObjectNode n = basket.addObject();
                n.put("position_desc", item.positionDesc());
                n.put("count", item.count());
                n.put("price", item.price());
                if (item.spic() != null) {
                    n.put("spic", item.spic());
                }
                if (item.inn() != null) {
                    n.put("inn", item.inn());
                }
                if (item.pinfl() != null) {
                    n.put("pinfl", item.pinfl());
                }
                n.put("package_code", item.packageCode());
                n.put("nds", item.vat().code());
            }
        }
        if (!r.paymentMethods().isEmpty()) {
            ArrayNode methods = b.putArray("payment_methods");
            for (PaymentMethod m : r.paymentMethods()) {
                methods.addObject().put("method", m.apiValue());
            }
        }
        putFirstNonNull(b, "return_url", r.returnUrl(), config.defaultReturnUrl());
        putFirstNonNull(b, "notify_url", r.notifyUrl(), config.defaultNotifyUrl());
        String language = r.language() != null ? r.language().apiValue()
                : config.language() != null ? config.language().apiValue() : null;
        if (language != null) {
            b.put("language", language);
        }
        if (r.ttlMinutes() != null) {
            b.put("ttl", r.ttlMinutes());
        }

        JsonNode data = transport.postData("/prepare_payment", b, true);
        return Payment.fromJson(data);
    }

    private static void putFirstNonNull(ObjectNode node, String field, String preferred, String fallback) {
        String value = preferred != null ? preferred : fallback;
        if (value != null) {
            node.put(field, value);
        }
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn -q -pl octo-core test -Dtest='CreatePaymentRequestTest,PaymentsApiCreateTest'`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): PaymentsApi.create with full prepare_payment contract"
```

---

### Task 8: PaymentsApi status / capture / cancel / refund

**Files:**
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/payment/PaymentsApi.java` (add 4 methods)
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payment/PaymentStatusInfo.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payment/CaptureResult.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/payment/RefundResult.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/payment/PaymentsApiLifecycleTest.java`

- [ ] **Step 1: Write the failing test**

`PaymentsApiLifecycleTest.java`:
```java
package io.github.davlatov284.octo.payment;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.RefundStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class PaymentsApiLifecycleTest {

    private static final String UUID_ = "6b6b4477-ab8b-49dc-97eb-638b15b9b3e9";

    private static PaymentsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new PaymentsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void statusSendsOnlyThreeFields(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"order-42",
                 "octo_payment_UUID":"%s","status":"succeeded"}}""".formatted(UUID_))));

        PaymentStatusInfo info = api(wm).status("order-42");

        assertThat(info.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(info.uuid()).isEqualTo(UUID_);
        assertThat(info.shopTransactionId()).isEqualTo("order-42");
        // status-check variant: ONLY credentials + shop_transaction_id (docs §2.2)
        verify(postRequestedFor(urlEqualTo("/prepare_payment"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id"))
                .withRequestBody(matchingJsonPath("$.octo_secret"))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id", equalTo("order-42")))
                .withRequestBody(notMatching("(?s).*total_sum.*"))
                .withRequestBody(notMatching("(?s).*init_time.*"))
                .withRequestBody(notMatching("(?s).*auto_capture.*")));
    }

    @Test
    void captureSendsAcceptStatusAndFinalAmount(WireMockRuntimeInfo wm) {
        stubFor(post("/set_accept").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"t1","octo_payment_UUID":"%s",
                 "status":"succeeded","octo_pay_url":"https://dev-pay.octo.uz/pay/%s",
                 "transfer_sum":980.00,"refunded_sum":0.00,"total_sum":1000.00,
                 "payed_time":"2024-12-18 16:15:34"},"apiMessageForDevelopers":""}""".formatted(UUID_, UUID_))));

        CaptureResult r = api(wm).capture(UUID_, new BigDecimal("10.00"));

        assertThat(r.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(r.transferSum()).isEqualByComparingTo("980.00");
        assertThat(r.totalSum()).isEqualByComparingTo("1000.00");
        assertThat(r.paidTime()).isEqualTo("2024-12-18 16:15:34");
        verify(postRequestedFor(urlEqualTo("/set_accept"))
                .withRequestBody(matchingJsonPath("$.octo_payment_UUID", equalTo(UUID_)))
                .withRequestBody(matchingJsonPath("$.accept_status", equalTo("capture")))
                .withRequestBody(matchingJsonPath("$.final_amount", equalTo("10.0")))); // Jayway Double normalization
    }

    @Test
    void cancelOmitsFinalAmountUnlessPartial(WireMockRuntimeInfo wm) {
        stubFor(post("/set_accept").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + UUID_ + "\",\"status\":\"canceled\"}}")));

        api(wm).cancel(UUID_);
        verify(postRequestedFor(urlEqualTo("/set_accept"))
                .withRequestBody(matchingJsonPath("$.accept_status", equalTo("cancel")))
                .withRequestBody(notMatching("(?s).*final_amount.*")));

        api(wm).cancel(UUID_, new BigDecimal("700.00"));
        verify(postRequestedFor(urlEqualTo("/set_accept"))
                .withRequestBody(matchingJsonPath("$.accept_status", equalTo("cancel")))
                .withRequestBody(matchingJsonPath("$.final_amount", equalTo("700.0")))); // Jayway Double normalization
    }

    @Test
    void refundAutoGeneratesShopRefundId(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson("""
                {"error":0,"errMessage":null,"data":{"octo_payment_UUID":"%s",
                 "refund_id":"9ddd6a6c-e8c7-4859-9943-70c5bf7b4405",
                 "refund_time":"2024-12-18 16:59:39","status":"succeeded"}}""".formatted(UUID_))));

        RefundResult r = api(wm).refund(UUID_, new BigDecimal("1000.00"));

        assertThat(r.status()).isEqualTo(RefundStatus.SUCCEEDED);
        assertThat(r.refundId()).isEqualTo("9ddd6a6c-e8c7-4859-9943-70c5bf7b4405");
        assertThat(r.refundTime()).isEqualTo("2024-12-18 16:59:39");
        verify(postRequestedFor(urlEqualTo("/refund"))
                .withRequestBody(matchingJsonPath("$.octo_payment_UUID", equalTo(UUID_)))
                .withRequestBody(matchingJsonPath("$.amount", equalTo("1000.0"))) // Jayway Double normalization
                .withRequestBody(matchingJsonPath("$.shop_refund_id",
                        matching("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))));
    }

    @Test
    void refundAcceptsExplicitShopRefundId(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + UUID_ + "\",\"status\":\"pending\"}}")));

        RefundResult r = api(wm).refund(UUID_, new BigDecimal("5.00"), "my-refund-1");

        assertThat(r.status()).isEqualTo(RefundStatus.PENDING);
        verify(postRequestedFor(urlEqualTo("/refund"))
                .withRequestBody(matchingJsonPath("$.shop_refund_id", equalTo("my-refund-1"))));
    }

    @Test
    void refundErrorMapsToWrongRefundAmount(WireMockRuntimeInfo wm) {
        stubFor(post("/refund").willReturn(okJson(
                "{\"error\":22,\"errMessage\":\"Wrong amount to refund.\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).refund(UUID_, new BigDecimal("999999")))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.WRONG_REFUND_AMOUNT));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=PaymentsApiLifecycleTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement the DTOs**

`PaymentStatusInfo.java`:
```java
package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

/** Current state of a transaction, looked up by your {@code shop_transaction_id}. */
public record PaymentStatusInfo(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus) {

    /** Parses the {@code data} node of a status-check response. */
    public static PaymentStatusInfo fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new PaymentStatusInfo(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw);
    }
}
```

`CaptureResult.java`:
```java
package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/** Result of a capture or cancel ({@code set_accept}) call. */
public record CaptureResult(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        String payUrl,
        BigDecimal transferSum,
        BigDecimal refundedSum,
        BigDecimal totalSum,
        String paidTime) {

    /** Parses the {@code data} node of a set_accept response. */
    public static CaptureResult fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new CaptureResult(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(data, "octo_pay_url"),
                OctoJson.decimal(data, "transfer_sum"),
                OctoJson.decimal(data, "refunded_sum"),
                OctoJson.decimal(data, "total_sum"),
                OctoJson.text(data, "payed_time"));
    }
}
```

`RefundResult.java`:
```java
package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.RefundStatus;

/** Result of a refund call. {@code PENDING} means poll later or wait for the notification. */
public record RefundResult(
        String uuid,
        String refundId,
        String refundTime,
        RefundStatus status,
        String rawStatus) {

    /** Parses the {@code data} node of a refund response. */
    public static RefundResult fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new RefundResult(
                OctoJson.text(data, "octo_payment_UUID"),
                OctoJson.text(data, "refund_id"),
                OctoJson.text(data, "refund_time"),
                RefundStatus.fromApi(raw),
                raw);
    }
}
```

- [ ] **Step 4: Add the methods to `PaymentsApi.java`**

Append inside the class (after `create`, before `putFirstNonNull`):

```java
    /**
     * Checks the current status of a transaction by your shop_transaction_id.
     * (OCTO has no dedicated endpoint — a 3-field prepare_payment call returns
     * the existing transaction instead of creating one.) Safe to retry.
     */
    public PaymentStatusInfo status(String shopTransactionId) {
        ObjectNode b = io.github.davlatov284.octo.internal.OctoJson.newObject();
        b.put("shop_transaction_id", shopTransactionId);
        JsonNode data = transport.postData("/prepare_payment", b, true);
        return PaymentStatusInfo.fromJson(data);
    }

    /**
     * Captures a held two-stage payment. {@code finalAmount} may be less than
     * the held amount — OCTO automatically refunds the difference.
     */
    public CaptureResult capture(String paymentUuid, BigDecimal finalAmount) {
        return setAccept(paymentUuid, "capture", finalAmount);
    }

    /** Cancels a held two-stage payment in full (releases the hold). */
    public CaptureResult cancel(String paymentUuid) {
        return setAccept(paymentUuid, "cancel", null);
    }

    /** Partially cancels a held two-stage payment ({@code finalAmount} = amount to keep). */
    public CaptureResult cancel(String paymentUuid, BigDecimal finalAmount) {
        return setAccept(paymentUuid, "cancel", finalAmount);
    }

    private CaptureResult setAccept(String paymentUuid, String acceptStatus, BigDecimal finalAmount) {
        ObjectNode b = io.github.davlatov284.octo.internal.OctoJson.newObject();
        b.put("octo_payment_UUID", paymentUuid);
        b.put("accept_status", acceptStatus);
        if (finalAmount != null) {
            b.put("final_amount", finalAmount);
        }
        JsonNode data = transport.postData("/set_accept", b, true);
        return CaptureResult.fromJson(data);
    }

    /**
     * Refunds a succeeded payment (full or partial). A unique
     * {@code shop_refund_id} is generated automatically.
     */
    public RefundResult refund(String paymentUuid, BigDecimal amount) {
        return refund(paymentUuid, amount, UUID.randomUUID().toString());
    }

    /** Refund with your own idempotent {@code shop_refund_id}. */
    public RefundResult refund(String paymentUuid, BigDecimal amount, String shopRefundId) {
        ObjectNode b = io.github.davlatov284.octo.internal.OctoJson.newObject();
        b.put("shop_refund_id", shopRefundId);
        b.put("octo_payment_UUID", paymentUuid);
        b.put("amount", amount);
        JsonNode data = transport.postData("/refund", b, true);
        return RefundResult.fromJson(data);
    }
```

Add the missing import at the top of `PaymentsApi.java`:
```java
import java.math.BigDecimal;
```

- [ ] **Step 5: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=PaymentsApiLifecycleTest`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add -A && git commit -m "feat(core): PaymentsApi status/capture/cancel/refund"
```

---

### Task 9: OctoClient entry point

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/OctoClient.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/OctoClientTest.java`

- [ ] **Step 1: Write the failing test**

`OctoClientTest.java`:
```java
package io.github.davlatov284.octo;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.Language;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OctoClientTest {

    @Test
    void buildsWithMinimalConfigAndSaneDefaults() {
        OctoClient octo = OctoClient.builder().shopId(123L).secret("s").build();
        assertThat(octo.config().baseUrl()).isEqualTo("https://secure.octo.uz");
        assertThat(octo.config().testMode()).isFalse();
        assertThat(octo.config().defaultAutoCapture()).isTrue();
        assertThat(octo.config().verifyStatusOnNotification()).isTrue();
        assertThat(octo.config().connectTimeout()).isEqualTo(Duration.ofSeconds(10));
        assertThat(octo.config().requestTimeout()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void requiresShopIdAndSecret() {
        assertThatThrownBy(() -> OctoClient.builder().secret("s").build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("shopId");
        assertThatThrownBy(() -> OctoClient.builder().shopId(1).build())
                .isInstanceOf(OctoValidationException.class).hasMessageContaining("secret");
    }

    @Test
    void stripsTrailingSlashFromBaseUrl() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").baseUrl("https://x.example/").build();
        assertThat(octo.config().baseUrl()).isEqualTo("https://x.example");
    }

    @Test
    void domainApisAreSingletons() {
        OctoClient octo = OctoClient.builder().shopId(1).secret("s").build();
        assertThat(octo.payments()).isSameAs(octo.payments());
    }

    @Test
    void carriesAllConfiguredValues() {
        OctoClient octo = OctoClient.builder()
                .shopId(7L).secret("sec").testMode(true)
                .baseUrl("https://x.example").language(Language.RU)
                .defaultReturnUrl("https://r").defaultNotifyUrl("https://n")
                .notificationKey("key").defaultAutoCapture(false)
                .verifyStatusOnNotification(false)
                .connectTimeout(Duration.ofSeconds(3)).requestTimeout(Duration.ofSeconds(7))
                .build();
        assertThat(octo.config().shopId()).isEqualTo(7L);
        assertThat(octo.config().secret()).isEqualTo("sec");
        assertThat(octo.config().testMode()).isTrue();
        assertThat(octo.config().language()).isEqualTo(Language.RU);
        assertThat(octo.config().defaultReturnUrl()).isEqualTo("https://r");
        assertThat(octo.config().defaultNotifyUrl()).isEqualTo("https://n");
        assertThat(octo.config().notificationKey()).isEqualTo("key");
        assertThat(octo.config().defaultAutoCapture()).isFalse();
        assertThat(octo.config().verifyStatusOnNotification()).isFalse();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=OctoClientTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement `OctoClient.java`**

Note: `cards()` and `fiscal()` accessors are added in Tasks 10–12; `webhookProcessor()` in Task 16. Build only `payments()` now.

```java
package io.github.davlatov284.octo;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.payment.PaymentsApi;

import java.time.Duration;

/**
 * Entry point to the OCTO payment API.
 *
 * <pre>{@code
 * OctoClient octo = OctoClient.builder()
 *         .shopId(123L)
 *         .secret(System.getenv("OCTO_SECRET"))
 *         .testMode(true)
 *         .build();
 *
 * Payment p = octo.payments().create(CreatePaymentRequest.builder()
 *         .amount(new BigDecimal("50000"), Currency.UZS)
 *         .description("Order #42")
 *         .build());
 * // redirect the customer to p.payUrl()
 * }</pre>
 *
 * <p>Thread-safe; create one instance per shop and reuse it.
 */
public final class OctoClient {

    private final OctoConfig config;
    private final OctoHttpTransport transport;
    private final PaymentsApi payments;

    private OctoClient(OctoConfig config) {
        this.config = config;
        this.transport = new OctoHttpTransport(config);
        this.payments = new PaymentsApi(transport, config);
    }

    public static Builder builder() {
        return new Builder();
    }

    /** Payment lifecycle: create, status, capture, cancel, refund. */
    public PaymentsApi payments() {
        return payments;
    }

    /** Resolved configuration (internal type — accessor mainly for the starter and webhook processor). */
    public OctoConfig config() {
        return config;
    }

    /** Internal transport accessor used by sibling APIs added in later tasks. */
    OctoHttpTransport transport() {
        return transport;
    }

    public static final class Builder {
        private Long shopId;
        private String secret;
        private boolean testMode = false;
        private String baseUrl = "https://secure.octo.uz";
        private Language language;
        private String defaultReturnUrl;
        private String defaultNotifyUrl;
        private String notificationKey;
        private boolean defaultAutoCapture = true;
        private boolean verifyStatusOnNotification = true;
        private Duration connectTimeout = Duration.ofSeconds(10);
        private Duration requestTimeout = Duration.ofSeconds(30);

        /** Shop ID from the OCTO merchant cabinet (merchant.octo.uz). Required. */
        public Builder shopId(long shopId) {
            this.shopId = shopId;
            return this;
        }

        /** Secret key from the OCTO merchant cabinet. Required. Keep server-side only. */
        public Builder secret(String secret) {
            this.secret = secret;
            return this;
        }

        /** When true every payment is created with {@code "test": true} unless overridden per request. */
        public Builder testMode(boolean testMode) {
            this.testMode = testMode;
            return this;
        }

        /** Override the API host (default {@code https://secure.octo.uz}). */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** Default hosted-page language for created payments. */
        public Builder language(Language language) {
            this.language = language;
            return this;
        }

        /** Default {@code return_url} for created payments. */
        public Builder defaultReturnUrl(String defaultReturnUrl) {
            this.defaultReturnUrl = defaultReturnUrl;
            return this;
        }

        /** Default {@code notify_url} (webhook) for created payments. */
        public Builder defaultNotifyUrl(String defaultNotifyUrl) {
            this.defaultNotifyUrl = defaultNotifyUrl;
            return this;
        }

        /**
         * The {@code unique_key} issued by the OCTO technical team. When set,
         * status-notification signatures are verified (sha1).
         */
        public Builder notificationKey(String notificationKey) {
            this.notificationKey = notificationKey;
            return this;
        }

        /** Default for {@code auto_capture} when a request does not specify it (default true = one-stage). */
        public Builder defaultAutoCapture(boolean defaultAutoCapture) {
            this.defaultAutoCapture = defaultAutoCapture;
            return this;
        }

        /**
         * When true (default) the webhook processor re-checks the payment status
         * via the API before dispatching a status notification — recommended by
         * the OCTO docs.
         */
        public Builder verifyStatusOnNotification(boolean verifyStatusOnNotification) {
            this.verifyStatusOnNotification = verifyStatusOnNotification;
            return this;
        }

        public Builder connectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
            return this;
        }

        public Builder requestTimeout(Duration requestTimeout) {
            this.requestTimeout = requestTimeout;
            return this;
        }

        public OctoClient build() {
            if (shopId == null) {
                throw new OctoValidationException("OctoClient: shopId is required (merchant cabinet → shop ID)");
            }
            if (secret == null || secret.isBlank()) {
                throw new OctoValidationException("OctoClient: secret is required (merchant cabinet → secret key)");
            }
            String url = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
            return new OctoClient(new OctoConfig(shopId, secret, testMode, url, language,
                    defaultReturnUrl, defaultNotifyUrl, notificationKey, defaultAutoCapture,
                    verifyStatusOnNotification, connectTimeout, requestTimeout));
        }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=OctoClientTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): OctoClient builder entry point"
```

---

### Task 10: CardsApi — host-to-host payment + OTP chain

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/card/CardDetails.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/card/PaymentConfirmation.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/card/OtpInfo.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/card/CardsApi.java` (pay/OTP methods; tokenization in Task 11)
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/OctoClient.java` (add `cards()`)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/card/CardsApiPayTest.java`

- [ ] **Step 1: Write the failing test**

`CardsApiPayTest.java`:
```java
package io.github.davlatov284.octo.card;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;
import io.github.davlatov284.octo.model.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@WireMockTest
class CardsApiPayTest {

    private static final String UUID_ = "04b7f6dd-4693-4afa-96e9-f42790413de7";

    private static CardsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new CardsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void payWithCardSendsCardFieldsWithoutCredentials(WireMockRuntimeInfo wm) {
        stubFor(post("/pay/" + UUID_).willReturn(okJson("""
                {"error":0,"errMessage":"","data":{"id":822,"uuid":"%s","status":"created",
                 "totalSum":1000.00,"currency":"UZS",
                 "redirectUrl":"https://dev-pay.octo.uz/sms/%s",
                 "details":{"transType":"SMS"}}}""".formatted(UUID_, UUID_))));

        PaymentConfirmation c = api(wm).payWithCard(UUID_, CardDetails.builder()
                .pan("8600313260861293")
                .expiry(CardExpiry.of(26, 2))
                .cvc2("123")
                .cardHolderName("CardHolder Name")
                .method(PaymentMethod.UZCARD)
                .email("client@mail.com")
                .build());

        assertThat(c.id()).isEqualTo(822L);
        assertThat(c.uuid()).isEqualTo(UUID_);
        assertThat(c.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(c.redirectUrl()).contains("dev-pay.octo.uz");
        verify(postRequestedFor(urlEqualTo("/pay/" + UUID_))
                .withRequestBody(matchingJsonPath("$.pan", equalTo("8600313260861293")))
                .withRequestBody(matchingJsonPath("$.exp", equalTo("2602")))
                .withRequestBody(matchingJsonPath("$.cvc2", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.cardHolderName", equalTo("CardHolder Name")))
                .withRequestBody(matchingJsonPath("$.method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.email", equalTo("client@mail.com")))
                .withRequestBody(notMatching("(?s).*octo_secret.*")));
    }

    @Test
    void payWithTokenSendsTokenBody(WireMockRuntimeInfo wm) {
        stubFor(post("/pay/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"data\":{\"id\":823,\"uuid\":\"" + UUID_ + "\",\"status\":\"created\"}}")));

        api(wm).payWithToken(UUID_, "tok-123", PaymentMethod.UZCARD, "client@mail.com");

        verify(postRequestedFor(urlEqualTo("/pay/" + UUID_))
                .withRequestBody(matchingJsonPath("$.card_token", equalTo("tok-123")))
                .withRequestBody(matchingJsonPath("$.method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.email", equalTo("client@mail.com")))
                .withRequestBody(notMatching("(?s).*pan.*")));
    }

    @Test
    void verificationInfoParsesOtpState(WireMockRuntimeInfo wm) {
        stubFor(get("/verificationInfo/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"errMessage\":\"\",\"data\":{\"verifyId\":819,\"phone\":\"+998** *****33\",\"secondsLeft\":221}}")));

        OtpInfo otp = api(wm).verificationInfo(UUID_);

        assertThat(otp.verifyId()).isEqualTo(819L);
        assertThat(otp.maskedPhone()).isEqualTo("+998** *****33");
        assertThat(otp.secondsLeft()).isEqualTo(221);
        assertThat(otp.isExpired()).isFalse();
    }

    @Test
    void verificationInfoExpiryQuirkSecondsLeftZero(WireMockRuntimeInfo wm) {
        // docs §11.12: expiry comes back as error=0 with secondsLeft=0, NOT an error code
        stubFor(get("/verificationInfo/" + UUID_).willReturn(okJson(
                "{\"error\":0,\"data\":{\"verifyId\":819,\"phone\":\"+998** *****33\",\"secondsLeft\":0}}")));

        assertThat(api(wm).verificationInfo(UUID_).isExpired()).isTrue();
    }

    @Test
    void confirmOtpExecutesDebit(WireMockRuntimeInfo wm) {
        stubFor(post("/check_sms_key").willReturn(okJson("""
                {"error":0,"errMessage":"","data":{"id":5520,"uuid":"%s",
                 "totalSum":1000.00,"currency":"UZS","status":"succeeded",
                 "peyedTime":1732700437809,"fee":20.0000,"transferSum":980.0000,
                 "processingReference":"1732700437604_5520"}}""".formatted(UUID_))));

        PaymentConfirmation c = api(wm).confirmOtp(822L, 819L, "317168");

        assertThat(c.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(c.fee()).isEqualByComparingTo("20.0000");
        assertThat(c.transferSum()).isEqualByComparingTo("980.0000");
        assertThat(c.paidTimeEpochMs()).isEqualTo(1732700437809L); // 'peyedTime' misspelling absorbed
        assertThat(c.processingReference()).isEqualTo("1732700437604_5520");
        verify(postRequestedFor(urlEqualTo("/check_sms_key"))
                .withRequestBody(matchingJsonPath("$.smsKey", equalTo("317168")))
                .withRequestBody(matchingJsonPath("$.paymentId", equalTo("822")))
                .withRequestBody(matchingJsonPath("$.verifyId", equalTo("819")))
                .withRequestBody(notMatching("(?s).*octo_secret.*")));
    }

    @Test
    void resendOtpUsesExpDateFieldName(WireMockRuntimeInfo wm) {
        stubFor(post("/check_pan").willReturn(okJson(
                "{\"error\":0,\"errMessage\":\"\",\"data\":{\"verifyId\":856,\"phone\":\"+998** *****33\",\"secondsLeft\":120}}")));

        OtpInfo otp = api(wm).resendOtp("8600313260861293", CardExpiry.of(26, 1), 822L);

        assertThat(otp.verifyId()).isEqualTo(856L);
        verify(postRequestedFor(urlEqualTo("/check_pan"))
                .withRequestBody(matchingJsonPath("$.pan", equalTo("8600313260861293")))
                .withRequestBody(matchingJsonPath("$.expDate", equalTo("2601")))   // check_pan uses expDate, not exp
                .withRequestBody(matchingJsonPath("$.paymentId", equalTo("822"))));
    }

    @Test
    void resendLimitMapsToSmsResendLimit(WireMockRuntimeInfo wm) {
        stubFor(post("/check_pan").willReturn(okJson(
                "{\"error\":17,\"errMessage\":\"Maximum number of SMS resend attempts\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).resendOtp("8600", CardExpiry.of(26, 1), 822L))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.SMS_RESEND_LIMIT));
    }

    @Test
    void cardDetailsValidation() {
        assertThatThrownBy(() -> CardDetails.builder().build())
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
        assertThatThrownBy(() -> CardDetails.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2))
                .cardHolderName("X").email("a@b.c").build()) // missing method
                .isInstanceOf(io.github.davlatov284.octo.exception.OctoValidationException.class);
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=CardsApiPayTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`CardDetails.java`:
```java
package io.github.davlatov284.octo.card;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;

/**
 * Card data for the host-to-host (partner-site) flow. Handling raw PANs
 * requires PCI DSS certification — most merchants should use the hosted
 * OCTO page instead ({@code Payment.payUrl()}).
 */
public final class CardDetails {

    private final String pan;
    private final CardExpiry expiry;
    private final String cvc2;
    private final String cardHolderName;
    private final PaymentMethod method;
    private final String email;

    private CardDetails(Builder b) {
        this.pan = b.pan;
        this.expiry = b.expiry;
        this.cvc2 = b.cvc2;
        this.cardHolderName = b.cardHolderName;
        this.method = b.method;
        this.email = b.email;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String pan() {
        return pan;
    }

    public CardExpiry expiry() {
        return expiry;
    }

    /** Optional. */
    public String cvc2() {
        return cvc2;
    }

    public String cardHolderName() {
        return cardHolderName;
    }

    public PaymentMethod method() {
        return method;
    }

    public String email() {
        return email;
    }

    public static final class Builder {
        private String pan;
        private CardExpiry expiry;
        private String cvc2;
        private String cardHolderName;
        private PaymentMethod method;
        private String email;

        public Builder pan(String pan) {
            this.pan = pan;
            return this;
        }

        public Builder expiry(CardExpiry expiry) {
            this.expiry = expiry;
            return this;
        }

        public Builder cvc2(String cvc2) {
            this.cvc2 = cvc2;
            return this;
        }

        public Builder cardHolderName(String cardHolderName) {
            this.cardHolderName = cardHolderName;
            return this;
        }

        public Builder method(PaymentMethod method) {
            this.method = method;
            return this;
        }

        public Builder email(String email) {
            this.email = email;
            return this;
        }

        public CardDetails build() {
            require(pan != null && !pan.isBlank(), "pan is required");
            require(expiry != null, "expiry is required");
            require(cardHolderName != null && !cardHolderName.isBlank(), "cardHolderName is required");
            require(method != null, "method is required");
            require(email != null && !email.isBlank(), "email is required");
            return new CardDetails(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("CardDetails: " + message);
            }
        }
    }
}
```

`PaymentConfirmation.java`:
```java
package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * Transaction state returned by {@code /pay} and {@code /check_sms_key}.
 * After {@code payWithCard}: Humo/Uzcard continue with the OTP chain
 * ({@code verificationInfo} → {@code confirmOtp}); Visa/MasterCard customers
 * must instead complete 3-D Secure at {@link #redirectUrl()}.
 */
public record PaymentConfirmation(
        long id,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        BigDecimal totalSum,
        String currency,
        String redirectUrl,
        BigDecimal fee,
        BigDecimal transferSum,
        Long paidTimeEpochMs,
        String processingReference) {

    /** Parses the {@code data} node; absorbs the documented {@code peyedTime} misspelling. */
    public static PaymentConfirmation fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        Long paid = OctoJson.longValue(data, "peyedTime");
        if (paid == null) {
            paid = OctoJson.longValue(data, "payedTime"); // in case OCTO ever fixes the typo halfway
        }
        return new PaymentConfirmation(
                OctoJson.longValue(data, "id") != null ? OctoJson.longValue(data, "id") : -1L,
                OctoJson.text(data, "uuid"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.decimal(data, "totalSum"),
                OctoJson.text(data, "currency"),
                OctoJson.text(data, "redirectUrl"),
                OctoJson.decimal(data, "fee"),
                OctoJson.decimal(data, "transferSum"),
                paid,
                OctoJson.text(data, "processingReference"));
    }
}
```

`OtpInfo.java`:
```java
package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * OTP verification state. OCTO signals an expired OTP with
 * {@code error=0, secondsLeft=0} — check {@link #isExpired()}, not the error code.
 */
public record OtpInfo(long verifyId, String maskedPhone, int secondsLeft) {

    /** Parses the {@code data} node of verificationInfo / check_pan. */
    public static OtpInfo fromJson(JsonNode data) {
        Long verifyId = OctoJson.longValue(data, "verifyId");
        Integer seconds = OctoJson.intValue(data, "secondsLeft");
        return new OtpInfo(verifyId != null ? verifyId : -1L,
                OctoJson.text(data, "phone"),
                seconds != null ? seconds : 0);
    }

    /** True when the OTP window has run out and the code can no longer be entered. */
    public boolean isExpired() {
        return secondsLeft <= 0;
    }
}
```

`CardsApi.java` (pay/OTP part):
```java
package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;

/**
 * Host-to-host card operations (PCI DSS required for raw card data) and card
 * tokenization.
 *
 * <p>Partner-site payment flow (Humo/Uzcard):
 * <ol>
 *   <li>{@code payments().create(...)} → payment UUID</li>
 *   <li>{@link #payWithCard} with the customer's card data</li>
 *   <li>{@link #verificationInfo} → verifyId; the processor sends an SMS OTP</li>
 *   <li>{@link #confirmOtp} with the code → debit/hold executed</li>
 * </ol>
 * Visa/MasterCard: after step 2 redirect the customer to
 * {@link PaymentConfirmation#redirectUrl()} for 3-D Secure — skip steps 3–4.
 */
public final class CardsApi {

    private final OctoHttpTransport transport;
    private final OctoConfig config;

    /** Internal — obtain via {@code OctoClient.cards()}. */
    public CardsApi(OctoHttpTransport transport, OctoConfig config) {
        this.transport = transport;
        this.config = config;
    }

    /** Pays an existing payment with raw card data (POST /pay/{uuid}; no credentials by design). */
    public PaymentConfirmation payWithCard(String paymentUuid, CardDetails card) {
        ObjectNode b = OctoJson.newObject();
        b.put("pan", card.pan());
        b.put("exp", card.expiry().toApiValue());
        if (card.cvc2() != null) {
            b.put("cvc2", card.cvc2());
        }
        b.put("cardHolderName", card.cardHolderName());
        b.put("method", card.method().apiValue());
        b.put("email", card.email());
        JsonNode data = transport.postData("/pay/" + paymentUuid, b, false);
        return PaymentConfirmation.fromJson(data);
    }

    /** Pays an existing payment with a saved card token (issued via {@code bind}). */
    public PaymentConfirmation payWithToken(String paymentUuid, String cardToken,
                                            PaymentMethod method, String email) {
        ObjectNode b = OctoJson.newObject();
        b.put("card_token", cardToken);
        b.put("method", method.apiValue());
        b.put("email", email);
        JsonNode data = transport.postData("/pay/" + paymentUuid, b, false);
        return PaymentConfirmation.fromJson(data);
    }

    /** Fetches the OTP verification state for a payment (GET /verificationInfo/{uuid}). */
    public OtpInfo verificationInfo(String paymentUuid) {
        JsonNode data = transport.getData("/verificationInfo/" + paymentUuid);
        return OtpInfo.fromJson(data);
    }

    /**
     * Confirms the SMS OTP and executes the debit (one-stage) or hold (two-stage).
     * The customer has 3 attempts; afterwards OCTO cancels the transaction.
     */
    public PaymentConfirmation confirmOtp(long paymentId, long verifyId, String smsKey) {
        ObjectNode b = OctoJson.newObject();
        b.put("smsKey", smsKey);
        b.put("paymentId", paymentId);
        b.put("verifyId", verifyId);
        JsonNode data = transport.postData("/check_sms_key", b, false);
        return PaymentConfirmation.fromJson(data);
    }

    /** Resends the OTP SMS (POST /check_pan — note the {@code expDate} field name quirk). */
    public OtpInfo resendOtp(String pan, CardExpiry expiry, long paymentId) {
        ObjectNode b = OctoJson.newObject();
        b.put("pan", pan);
        b.put("expDate", expiry.toApiValue());
        b.put("paymentId", paymentId);
        JsonNode data = transport.postData("/check_pan", b, false);
        return OtpInfo.fromJson(data);
    }
}
```

- [ ] **Step 4: Wire `cards()` into `OctoClient`**

In `OctoClient.java` add the field, constructor line and accessor:

```java
import io.github.davlatov284.octo.card.CardsApi;
```
```java
    private final CardsApi cards;
```
In the constructor after `this.payments = ...`:
```java
        this.cards = new CardsApi(transport, config);
```
Accessor after `payments()`:
```java
    /** Host-to-host card payments, OTP chain, tokenization (PCI DSS flows). */
    public CardsApi cards() {
        return cards;
    }
```

- [ ] **Step 5: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=CardsApiPayTest`
Expected: PASS

- [ ] **Step 6: Commit**

```bash
git add -A && git commit -m "feat(core): CardsApi host-to-host pay and OTP chain"
```

---

### Task 11: CardsApi — tokenization (bind, confirm, block)

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/card/BindCardRequest.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/card/CardBinding.java`
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/card/CardsApi.java` (add 3 methods)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/card/CardsApiTokenizationTest.java`

- [ ] **Step 1: Write the failing test**

`CardsApiTokenizationTest.java`:
```java
package io.github.davlatov284.octo.card;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.exception.OctoApiException;
import io.github.davlatov284.octo.exception.OctoError;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;
import io.github.davlatov284.octo.model.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

@WireMockTest
class CardsApiTokenizationTest {

    private static final String BIND_UUID = "06000144-db56-47b6-9eba-021ad4ff246b";

    private static CardsApi api(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(123L, "s3cret", false, wm.getHttpBaseUrl(), null,
                "https://shop.uz/return", null, null, true, true,
                Duration.ofSeconds(5), Duration.ofSeconds(5));
        return new CardsApi(new OctoHttpTransport(cfg), cfg);
    }

    @Test
    void bindSendsFullContractWithCredentials(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"tx-1","octo_payment_UUID":"%s",
                 "status":"created","octo_pay_url":"https://pay-dev.octo.uz/uzcard/sms/%s",
                 "refunded_sum":0,"total_sum":1000}}""".formatted(BIND_UUID, BIND_UUID))));

        CardBinding b = api(wm).bind(BindCardRequest.builder()
                .shopTransactionId("tx-1")
                .pan("8600313260861293")
                .expiry(CardExpiry.of(26, 2))
                .phone("998901234567")
                .cardHolderName("BOB MARLEY")
                .method(PaymentMethod.UZCARD)
                .bindNotifyUrl("https://shop.uz/octo/callback")
                .build());

        assertThat(b.uuid()).isEqualTo(BIND_UUID);
        assertThat(b.status()).isEqualTo(PaymentStatus.CREATED);
        assertThat(b.payUrl()).contains("pay-dev.octo.uz");
        verify(postRequestedFor(urlEqualTo("/bind_card"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id", equalTo("tx-1")))
                .withRequestBody(matchingJsonPath("$.pan", equalTo("8600313260861293")))
                .withRequestBody(matchingJsonPath("$.exp", equalTo("2602")))
                .withRequestBody(matchingJsonPath("$.phone", equalTo("998901234567")))
                .withRequestBody(matchingJsonPath("$.cardHolderName", equalTo("BOB MARLEY")))
                .withRequestBody(matchingJsonPath("$.method", equalTo("uzcard")))
                .withRequestBody(matchingJsonPath("$.return_url", equalTo("https://shop.uz/return"))) // config default
                .withRequestBody(matchingJsonPath("$.bind_notify_url", equalTo("https://shop.uz/octo/callback"))));
    }

    @Test
    void bindAutoGeneratesShopTransactionId(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card").willReturn(okJson(
                "{\"error\":0,\"data\":{\"octo_payment_UUID\":\"" + BIND_UUID + "\",\"status\":\"created\"}}")));

        api(wm).bind(BindCardRequest.builder()
                .pan("8600313260861293").expiry(CardExpiry.of(26, 2))
                .phone("998901234567").cardHolderName("X")
                .method(PaymentMethod.UZCARD).returnUrl("https://r").build());

        verify(postRequestedFor(urlEqualTo("/bind_card"))
                .withRequestBody(matchingJsonPath("$.shop_transaction_id",
                        matching("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))));
    }

    @Test
    void existingTokenMapsToTokenExists(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card").willReturn(okJson(
                "{\"error\":20,\"errMessage\":\"Active or pending token already exists\",\"data\":null}")));

        assertThatThrownBy(() -> api(wm).bind(BindCardRequest.builder()
                .pan("8600").expiry(CardExpiry.of(26, 2)).phone("998").cardHolderName("X")
                .method(PaymentMethod.UZCARD).returnUrl("https://r").build()))
                .isInstanceOfSatisfying(OctoApiException.class,
                        e -> assertThat(e.error()).isEqualTo(OctoError.TOKEN_EXISTS));
    }

    @Test
    void confirmBindOtpUsesPaymentUUIDFieldName(WireMockRuntimeInfo wm) {
        stubFor(post("/bind_card/check_sms_key").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"tx-1","octo_payment_UUID":"%s",
                 "status":"succeeded","octo_pay_url":"https://pay-dev.octo.uz/status/%s",
                 "processor_key":"023205044087","processing_reference":"1735210612392_71229",
                 "transfer_sum":980.0000,"refunded_sum":1000.00,"total_sum":1000.00,
                 "payed_time":"2024-12-26 15:56:52","first6":"860050","last4":"2744"}}""".formatted(BIND_UUID, BIND_UUID))));

        CardBinding b = api(wm).confirmBindOtp(BIND_UUID, 819L, "61135");

        assertThat(b.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(b.first6()).isEqualTo("860050");
        assertThat(b.last4()).isEqualTo("2744");
        assertThat(b.processorKey()).isEqualTo("023205044087");
        assertThat(b.paidTime()).isEqualTo("2024-12-26 15:56:52");
        // tokenization OTP confirm uses paymentUUID (string), NOT paymentId — docs §11.9
        verify(postRequestedFor(urlEqualTo("/bind_card/check_sms_key"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("s3cret")))
                .withRequestBody(matchingJsonPath("$.smsKey", equalTo("61135")))
                .withRequestBody(matchingJsonPath("$.paymentUUID", equalTo(BIND_UUID)))
                .withRequestBody(matchingJsonPath("$.verifyId", equalTo("819"))));
    }

    @Test
    void blockTokenHandlesTopLevelStatusQuirk(WireMockRuntimeInfo wm) {
        // block_card_token returns status at the TOP level, not under data — docs §11.9
        stubFor(post("/block_card_token").willReturn(okJson(
                "{\"error\":0,\"errMessage\":null,\"status\":\"blocked\"}")));

        assertThatCode(() -> api(wm).blockToken("tok-123")).doesNotThrowAnyException();

        verify(postRequestedFor(urlEqualTo("/block_card_token"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("123")))
                .withRequestBody(matchingJsonPath("$.card_token", equalTo("tok-123"))));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=CardsApiTokenizationTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`BindCardRequest.java`:
```java
package io.github.davlatov284.octo.card;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.CardExpiry;
import io.github.davlatov284.octo.model.PaymentMethod;

/**
 * Parameters for card tokenization ({@code /bind_card}). OCTO takes a small
 * test charge during binding and refunds it automatically; the resulting token
 * arrives asynchronously on your {@code bind_notify_url} webhook
 * ({@code onCardBound}).
 */
public final class BindCardRequest {

    private final String shopTransactionId;
    private final String pan;
    private final CardExpiry expiry;
    private final String phone;
    private final String cardHolderName;
    private final String cvc2;
    private final PaymentMethod method;
    private final String returnUrl;
    private final String notifyUrl;
    private final String bindNotifyUrl;

    private BindCardRequest(Builder b) {
        this.shopTransactionId = b.shopTransactionId;
        this.pan = b.pan;
        this.expiry = b.expiry;
        this.phone = b.phone;
        this.cardHolderName = b.cardHolderName;
        this.cvc2 = b.cvc2;
        this.method = b.method;
        this.returnUrl = b.returnUrl;
        this.notifyUrl = b.notifyUrl;
        this.bindNotifyUrl = b.bindNotifyUrl;
    }

    public static Builder builder() {
        return new Builder();
    }

    public String shopTransactionId() {
        return shopTransactionId;
    }

    public String pan() {
        return pan;
    }

    public CardExpiry expiry() {
        return expiry;
    }

    public String phone() {
        return phone;
    }

    public String cardHolderName() {
        return cardHolderName;
    }

    public String cvc2() {
        return cvc2;
    }

    public PaymentMethod method() {
        return method;
    }

    public String returnUrl() {
        return returnUrl;
    }

    public String notifyUrl() {
        return notifyUrl;
    }

    public String bindNotifyUrl() {
        return bindNotifyUrl;
    }

    public static final class Builder {
        private String shopTransactionId;
        private String pan;
        private CardExpiry expiry;
        private String phone;
        private String cardHolderName;
        private String cvc2;
        private PaymentMethod method;
        private String returnUrl;
        private String notifyUrl;
        private String bindNotifyUrl;

        /** Omit to auto-generate a UUID. */
        public Builder shopTransactionId(String shopTransactionId) {
            this.shopTransactionId = shopTransactionId;
            return this;
        }

        public Builder pan(String pan) {
            this.pan = pan;
            return this;
        }

        public Builder expiry(CardExpiry expiry) {
            this.expiry = expiry;
            return this;
        }

        /** Client phone linked to the card (required by OCTO). */
        public Builder phone(String phone) {
            this.phone = phone;
            return this;
        }

        public Builder cardHolderName(String cardHolderName) {
            this.cardHolderName = cardHolderName;
            return this;
        }

        public Builder cvc2(String cvc2) {
            this.cvc2 = cvc2;
            return this;
        }

        public Builder method(PaymentMethod method) {
            this.method = method;
            return this;
        }

        /** Falls back to the client's defaultReturnUrl when omitted. */
        public Builder returnUrl(String returnUrl) {
            this.returnUrl = returnUrl;
            return this;
        }

        public Builder notifyUrl(String notifyUrl) {
            this.notifyUrl = notifyUrl;
            return this;
        }

        /** Where OCTO posts the binding result (the token). Falls back to defaultNotifyUrl. */
        public Builder bindNotifyUrl(String bindNotifyUrl) {
            this.bindNotifyUrl = bindNotifyUrl;
            return this;
        }

        public BindCardRequest build() {
            require(pan != null && !pan.isBlank(), "pan is required");
            require(expiry != null, "expiry is required");
            require(phone != null && !phone.isBlank(), "phone is required");
            require(cardHolderName != null && !cardHolderName.isBlank(), "cardHolderName is required");
            require(method != null, "method is required");
            return new BindCardRequest(this);
        }

        private static void require(boolean ok, String message) {
            if (!ok) {
                throw new OctoValidationException("BindCardRequest: " + message);
            }
        }
    }
}
```

`CardBinding.java`:
```java
package io.github.davlatov284.octo.card;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * State of a card-binding (tokenization) transaction. The actual card token is
 * NOT here — OCTO delivers it asynchronously to your {@code bind_notify_url}
 * ({@code OctoPaymentHandler.onCardBound}).
 */
public record CardBinding(
        String shopTransactionId,
        String uuid,
        PaymentStatus status,
        String rawStatus,
        String payUrl,
        String processorKey,
        String processingReference,
        BigDecimal transferSum,
        BigDecimal refundedSum,
        BigDecimal totalSum,
        String paidTime,
        String first6,
        String last4) {

    /** Parses the {@code data} node of bind_card / bind_card/check_sms_key responses. */
    public static CardBinding fromJson(JsonNode data) {
        String raw = OctoJson.text(data, "status");
        return new CardBinding(
                OctoJson.text(data, "shop_transaction_id"),
                OctoJson.text(data, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(data, "octo_pay_url"),
                OctoJson.text(data, "processor_key"),
                OctoJson.text(data, "processing_reference"),
                OctoJson.decimal(data, "transfer_sum"),
                OctoJson.decimal(data, "refunded_sum"),
                OctoJson.decimal(data, "total_sum"),
                OctoJson.text(data, "payed_time"),
                OctoJson.text(data, "first6"),
                OctoJson.text(data, "last4"));
    }
}
```

Add to `CardsApi.java` (after `resendOtp`, plus `import java.util.UUID;` at the top):

```java
    /**
     * Starts card tokenization (POST /bind_card). Humo/Uzcard: continue with
     * {@link #verificationInfo} + {@link #confirmBindOtp}. Visa/MasterCard: the
     * customer completes 3-D Secure at {@code CardBinding.payUrl()} instead.
     */
    public CardBinding bind(BindCardRequest r) {
        ObjectNode b = OctoJson.newObject();
        b.put("shop_transaction_id",
                r.shopTransactionId() != null ? r.shopTransactionId() : UUID.randomUUID().toString());
        b.put("pan", r.pan());
        b.put("exp", r.expiry().toApiValue());
        b.put("phone", r.phone());
        b.put("cardHolderName", r.cardHolderName());
        if (r.cvc2() != null) {
            b.put("cvc2", r.cvc2());
        }
        b.put("method", r.method().apiValue());
        String returnUrl = r.returnUrl() != null ? r.returnUrl() : config.defaultReturnUrl();
        if (returnUrl != null) {
            b.put("return_url", returnUrl);
        }
        String notifyUrl = r.notifyUrl() != null ? r.notifyUrl() : config.defaultNotifyUrl();
        if (notifyUrl != null) {
            b.put("notify_url", notifyUrl);
        }
        String bindNotifyUrl = r.bindNotifyUrl() != null ? r.bindNotifyUrl() : config.defaultNotifyUrl();
        if (bindNotifyUrl != null) {
            b.put("bind_notify_url", bindNotifyUrl);
        }
        JsonNode data = transport.postData("/bind_card", b, true);
        return CardBinding.fromJson(data);
    }

    /**
     * Confirms the tokenization OTP (POST /bind_card/check_sms_key). Note the
     * API quirk: this endpoint identifies the transaction by {@code paymentUUID}
     * (string), unlike the payment flow's numeric {@code paymentId}.
     */
    public CardBinding confirmBindOtp(String paymentUuid, long verifyId, String smsKey) {
        ObjectNode b = OctoJson.newObject();
        b.put("smsKey", smsKey);
        b.put("paymentUUID", paymentUuid);
        b.put("verifyId", verifyId);
        JsonNode data = transport.postData("/bind_card/check_sms_key", b, true);
        return CardBinding.fromJson(data);
    }

    /**
     * Revokes a card token (POST /block_card_token). Throws
     * {@code OctoApiException} on failure; returns normally when blocked.
     */
    public void blockToken(String cardToken) {
        ObjectNode b = OctoJson.newObject();
        b.put("card_token", cardToken);
        transport.postRoot("/block_card_token", b, true); // top-level status quirk; error check is enough
    }
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=CardsApiTokenizationTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): card tokenization (bind, OTP confirm, block token)"
```

---

### Task 12: FiscalApi

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/fiscal/FiscalApi.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/fiscal/FiscalData.java`
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/OctoClient.java` (add `fiscal()`)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/fiscal/FiscalApiTest.java`

- [ ] **Step 1: Write the failing test**

`FiscalApiTest.java`:
```java
package io.github.davlatov284.octo.fiscal;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class FiscalApiTest {

    @Test
    void receiptUsesSnakeCasePaymentUuidQuirk(WireMockRuntimeInfo wm) {
        OctoConfig cfg = new OctoConfig(10000L, "sec", false, wm.getHttpBaseUrl(), null,
                null, null, null, true, true, Duration.ofSeconds(5), Duration.ofSeconds(5));
        FiscalApi api = new FiscalApi(new OctoHttpTransport(cfg), cfg);

        stubFor(post("/fiscal-data").willReturn(okJson("""
                {"error":0,"errMessage":"","data":{"phone":"998781290011","code":0,
                 "message":"accepted","terminalID":"EZ000000000102","receiptId":2121,
                 "dateTime":"20220929013159","fiscalSign":"420808230750",
                 "qrCodeURL":"https://ofd.soliq.uz/epi?t=EZ000000000102&r=2121&c=20220929013159&s=420808230750"}}""")));

        FiscalData f = api.receipt("1145df74-bb95-47cf-a616-8d6dcee2e222");

        assertThat(f.phone()).isEqualTo("998781290011");
        assertThat(f.code()).isEqualTo(0);
        assertThat(f.message()).isEqualTo("accepted");
        assertThat(f.terminalId()).isEqualTo("EZ000000000102");
        assertThat(f.receiptId()).isEqualTo(2121L);
        assertThat(f.dateTime()).isEqualTo("20220929013159");
        assertThat(f.fiscalSign()).isEqualTo("420808230750");
        assertThat(f.qrCodeUrl()).startsWith("https://ofd.soliq.uz/epi");
        // fiscal-data uses snake_case payment_uuid, unlike octo_payment_UUID elsewhere — docs §11.9
        verify(postRequestedFor(urlEqualTo("/fiscal-data"))
                .withRequestBody(matchingJsonPath("$.octo_shop_id", equalTo("10000")))
                .withRequestBody(matchingJsonPath("$.octo_secret", equalTo("sec")))
                .withRequestBody(matchingJsonPath("$.payment_uuid", equalTo("1145df74-bb95-47cf-a616-8d6dcee2e222"))));
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=FiscalApiTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`FiscalData.java`:
```java
package io.github.davlatov284.octo.fiscal;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * Fiscal (OFD) receipt data for a succeeded payment. {@link #qrCodeUrl()}
 * points at the official ofd.soliq.uz receipt page.
 */
public record FiscalData(
        String phone,
        int code,
        String message,
        String terminalId,
        long receiptId,
        String dateTime,
        String fiscalSign,
        String qrCodeUrl) {

    /** Parses the {@code data} node of a fiscal-data response. */
    public static FiscalData fromJson(JsonNode data) {
        Integer code = OctoJson.intValue(data, "code");
        Long receiptId = OctoJson.longValue(data, "receiptId");
        return new FiscalData(
                OctoJson.text(data, "phone"),
                code != null ? code : -1,
                OctoJson.text(data, "message"),
                OctoJson.text(data, "terminalID"),
                receiptId != null ? receiptId : -1L,
                OctoJson.text(data, "dateTime"),
                OctoJson.text(data, "fiscalSign"),
                OctoJson.text(data, "qrCodeURL"));
    }
}
```

`FiscalApi.java`:
```java
package io.github.davlatov284.octo.fiscal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * Fiscalization (OFD) data lookup. Requires the payment's basket
 * spic/package_code pairs to be pre-registered with OCTO.
 */
public final class FiscalApi {

    private final OctoHttpTransport transport;
    private final OctoConfig config;

    /** Internal — obtain via {@code OctoClient.fiscal()}. */
    public FiscalApi(OctoHttpTransport transport, OctoConfig config) {
        this.transport = transport;
        this.config = config;
    }

    /** Fetches the fiscal receipt for a payment (POST /fiscal-data). */
    public FiscalData receipt(String paymentUuid) {
        ObjectNode b = OctoJson.newObject();
        b.put("payment_uuid", paymentUuid); // snake_case quirk of this endpoint
        JsonNode data = transport.postData("/fiscal-data", b, true);
        return FiscalData.fromJson(data);
    }
}
```

Wire into `OctoClient.java`:
```java
import io.github.davlatov284.octo.fiscal.FiscalApi;
```
```java
    private final FiscalApi fiscal;
```
Constructor: `this.fiscal = new FiscalApi(transport, config);`
Accessor:
```java
    /** Fiscal (OFD) receipt data. */
    public FiscalApi fiscal() {
        return fiscal;
    }
```

- [ ] **Step 4: Run test + full module to verify**

Run: `mvn -q -pl octo-core test`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): FiscalApi OFD receipt lookup"
```

---

### Task 13: Webhook callback types + NotificationParser

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/OctoCallback.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/CaptureCallback.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/TokenCallback.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/StatusNotification.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/NotificationParser.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/webhook/NotificationParserTest.java`

- [ ] **Step 1: Write the failing test**

`NotificationParserTest.java`:
```java
package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.TokenStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class NotificationParserTest {

    // verbatim doc examples (docs §4)
    static final String STATUS_JSON = """
            {"shop_transaction_id":"7339d5be-871b-45d8-ab07-dbbd51364c2f",
             "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
             "signature":"64F35398F22FE63FE780583F8BEEDE170094CE5D",
             "hash_key":"e27d3f79-3189-44e9-8a66-566a141025df",
             "total_sum":1,"transfer_sum":0.97,"refunded_sum":0,"card_country":"UZ",
             "maskedPan":"427831** **** 3011","rrn":"436456776123","riskLevel":0,
             "payed_time":"2024-12-25 15:25:14","card_type":"internationalVisa",
             "currency":"UZS","card_vendor":"Visa"}""";

    static final String CAPTURE_JSON = """
            {"octo_secret":"s3cret","octo_payment_UUID":"0800a75f-1f50-4da8-9225-ae43028cbad1",
             "accept_status":"capture","final_amount":437278.66}""";

    static final String TOKEN_JSON = """
            {"shop_transaction_id":"d87f4hd8d76f4h58d","pan":"4276380012341025","exp":"2006",
             "cardHolderName":"BOB MARLEY","card_token":"sdf9g87sd6f9g876sdf9g876sdf98g","status":"active"}""";

    @Test
    void discriminatesStatusNotification() {
        OctoCallback cb = NotificationParser.parse(STATUS_JSON);

        assertThat(cb).isInstanceOfSatisfying(StatusNotification.class, n -> {
            assertThat(n.shopTransactionId()).isEqualTo("7339d5be-871b-45d8-ab07-dbbd51364c2f");
            assertThat(n.paymentUuid()).isEqualTo("4556a13e-f763-4b91-9387-92395fd51ccf");
            assertThat(n.status()).isEqualTo(PaymentStatus.SUCCEEDED);
            assertThat(n.signature()).isEqualTo("64F35398F22FE63FE780583F8BEEDE170094CE5D");
            assertThat(n.hashKey()).isEqualTo("e27d3f79-3189-44e9-8a66-566a141025df");
            assertThat(n.totalSum()).isEqualByComparingTo("1");
            assertThat(n.transferSum()).isEqualByComparingTo("0.97");
            assertThat(n.maskedPan()).isEqualTo("427831** **** 3011");
            assertThat(n.rrn()).isEqualTo("436456776123");
            assertThat(n.riskLevel()).isEqualTo(0);
            assertThat(n.paidTime()).isEqualTo("2024-12-25 15:25:14");
            assertThat(n.cardType()).isEqualTo("internationalVisa");
            assertThat(n.currency()).isEqualTo("UZS");
            assertThat(n.cardVendor()).isEqualTo("Visa");
        });
    }

    @Test
    void discriminatesCaptureCallback() {
        OctoCallback cb = NotificationParser.parse(CAPTURE_JSON);

        assertThat(cb).isInstanceOfSatisfying(CaptureCallback.class, c -> {
            assertThat(c.octoSecret()).isEqualTo("s3cret");
            assertThat(c.paymentUuid()).isEqualTo("0800a75f-1f50-4da8-9225-ae43028cbad1");
            assertThat(c.acceptStatus()).isEqualTo("capture");
            assertThat(c.finalAmount()).isEqualByComparingTo("437278.66");
        });
    }

    @Test
    void discriminatesTokenCallback() {
        OctoCallback cb = NotificationParser.parse(TOKEN_JSON);

        assertThat(cb).isInstanceOfSatisfying(TokenCallback.class, t -> {
            assertThat(t.shopTransactionId()).isEqualTo("d87f4hd8d76f4h58d");
            assertThat(t.pan()).isEqualTo("4276380012341025");
            assertThat(t.expiry()).isEqualTo("2006");
            assertThat(t.cardHolderName()).isEqualTo("BOB MARLEY");
            assertThat(t.cardToken()).isEqualTo("sdf9g87sd6f9g876sdf9g876sdf98g");
            assertThat(t.status()).isEqualTo(TokenStatus.ACTIVE);
        });
    }

    @Test
    void unrecognizedPayloadThrows() {
        assertThatThrownBy(() -> NotificationParser.parse("{\"foo\":1}"))
                .isInstanceOf(OctoValidationException.class);
        assertThatThrownBy(() -> NotificationParser.parse("not json"))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void sealedHierarchyIsExhaustive() {
        // switch must compile without default — locks the sealed permits list
        OctoCallback cb = NotificationParser.parse(TOKEN_JSON);
        String kind = switch (cb) {
            case CaptureCallback c -> "capture";
            case TokenCallback t -> "token";
            case StatusNotification s -> "status";
        };
        assertThat(kind).isEqualTo("token");
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=NotificationParserTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`OctoCallback.java`:
```java
package io.github.davlatov284.octo.webhook;

/**
 * One of the three callback payloads OCTO can deliver to a merchant URL.
 * OCTO sends all of them to the same {@code notify_url} — discriminate with
 * {@link NotificationParser#parse} and a sealed switch.
 */
public sealed interface OctoCallback permits CaptureCallback, TokenCallback, StatusNotification {
}
```

`CaptureCallback.java`:
```java
package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;

import java.math.BigDecimal;

/**
 * Two-stage capture-confirmation callback. OCTO authenticates it by echoing
 * your {@code octo_secret} and re-sends it until your HTTP response contains a
 * capture/cancel decision — handlers must be idempotent.
 */
public record CaptureCallback(
        String octoSecret,
        String paymentUuid,
        String acceptStatus,
        BigDecimal finalAmount) implements OctoCallback {

    static CaptureCallback fromJson(JsonNode n) {
        return new CaptureCallback(
                OctoJson.text(n, "octo_secret"),
                OctoJson.text(n, "octo_payment_UUID"),
                OctoJson.text(n, "accept_status"),
                OctoJson.decimal(n, "final_amount"));
    }
}
```

`TokenCallback.java`:
```java
package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.TokenStatus;

/**
 * Card-binding result callback carrying the issued token. Must be answered
 * with HTTP 200 — OCTO retries 3 times, then invalidates the token.
 */
public record TokenCallback(
        String shopTransactionId,
        String pan,
        String expiry,
        String cardHolderName,
        String cardToken,
        TokenStatus status,
        String rawStatus) implements OctoCallback {

    static TokenCallback fromJson(JsonNode n) {
        String raw = OctoJson.text(n, "status");
        return new TokenCallback(
                OctoJson.text(n, "shop_transaction_id"),
                OctoJson.text(n, "pan"),
                OctoJson.text(n, "exp"),
                OctoJson.text(n, "cardHolderName"),
                OctoJson.text(n, "card_token"),
                TokenStatus.fromApi(raw),
                raw);
    }
}
```

`StatusNotification.java`:
```java
package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;

import java.math.BigDecimal;

/**
 * Payment status-change notification. Optionally signed — see
 * {@link SignatureVerifier}. The OCTO docs recommend re-verifying the status
 * via the API before shipping goods; {@code OctoWebhookProcessor} does that
 * automatically unless disabled.
 */
public record StatusNotification(
        String shopTransactionId,
        String paymentUuid,
        PaymentStatus status,
        String rawStatus,
        String signature,
        String hashKey,
        BigDecimal totalSum,
        BigDecimal transferSum,
        BigDecimal refundedSum,
        String cardCountry,
        String maskedPan,
        String rrn,
        Integer riskLevel,
        String paidTime,
        String cardType,
        String currency,
        String cardVendor,
        Boolean physicalCard) implements OctoCallback {

    static StatusNotification fromJson(JsonNode n) {
        String raw = OctoJson.text(n, "status");
        return new StatusNotification(
                OctoJson.text(n, "shop_transaction_id"),
                OctoJson.text(n, "octo_payment_UUID"),
                PaymentStatus.fromApi(raw),
                raw,
                OctoJson.text(n, "signature"),
                OctoJson.text(n, "hash_key"),
                OctoJson.decimal(n, "total_sum"),
                OctoJson.decimal(n, "transfer_sum"),
                OctoJson.decimal(n, "refunded_sum"),
                OctoJson.text(n, "card_country"),
                OctoJson.text(n, "maskedPan"),
                OctoJson.text(n, "rrn"),
                OctoJson.intValue(n, "riskLevel"),
                OctoJson.text(n, "payed_time"),
                OctoJson.text(n, "card_type"),
                OctoJson.text(n, "currency"),
                OctoJson.text(n, "card_vendor"),
                OctoJson.boolValue(n, "is_physical_card"));
    }
}
```

`NotificationParser.java`:
```java
package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoJson;

/**
 * Discriminates the three OCTO callback payload shapes that can all arrive on
 * the same merchant URL (docs §11.19):
 * <ul>
 *   <li>{@code accept_status} + {@code octo_secret} → {@link CaptureCallback}</li>
 *   <li>{@code card_token} → {@link TokenCallback}</li>
 *   <li>{@code status} + {@code signature} → {@link StatusNotification}</li>
 * </ul>
 */
public final class NotificationParser {

    private NotificationParser() {
    }

    /**
     * @throws OctoValidationException for malformed JSON or unrecognized shapes
     */
    public static OctoCallback parse(String json) {
        JsonNode n = OctoJson.read(json);
        if (n.has("accept_status") && n.has("octo_secret")) {
            return CaptureCallback.fromJson(n);
        }
        if (n.has("card_token")) {
            return TokenCallback.fromJson(n);
        }
        if (n.has("status") && n.has("signature")) {
            return StatusNotification.fromJson(n);
        }
        throw new OctoValidationException(
                "Unrecognized OCTO callback payload: expected capture-confirmation, token, or status-notification shape");
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=NotificationParserTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): sealed webhook callback types with auto-discrimination"
```

---

### Task 14: SignatureVerifier

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/SignatureVerifier.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/webhook/SignatureVerifierTest.java`

- [ ] **Step 1: Write the failing test**

`SignatureVerifierTest.java`:
```java
package io.github.davlatov284.octo.webhook;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;

class SignatureVerifierTest {

    private static String sha1Hex(String input) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(input.getBytes(StandardCharsets.UTF_8)));
    }

    private static StatusNotification notification(String signature) {
        return new StatusNotification("tx-1", "uuid-1", io.github.davlatov284.octo.model.PaymentStatus.SUCCEEDED,
                "succeeded", signature, "hash", null, null, null, null, null, null, null, null, null, null, null, null);
    }

    @Test
    void acceptsCorrectSignatureCaseInsensitively() throws Exception {
        // formula per docs §9: sha1(unique_key + uuid + status), concatenated in that order
        String sig = sha1Hex("my-key" + "uuid-1" + "succeeded");

        assertThat(SignatureVerifier.verify(notification(sig.toLowerCase()), "my-key")).isTrue();
        assertThat(SignatureVerifier.verify(notification(sig.toUpperCase()), "my-key")).isTrue();
    }

    @Test
    void rejectsWrongSignature() {
        assertThat(SignatureVerifier.verify(notification("DEADBEEF"), "my-key")).isFalse();
    }

    @Test
    void rejectsMissingSignatureOrKey() {
        assertThat(SignatureVerifier.verify(notification(null), "my-key")).isFalse();
        assertThat(SignatureVerifier.verify(notification("ABC"), null)).isFalse();
        assertThat(SignatureVerifier.verify(notification("ABC"), " ")).isFalse();
    }

    @Test
    void usesRawStatusStringNotEnum() throws Exception {
        // an UNKNOWN-status notification must still verify against its raw value
        StatusNotification n = new StatusNotification("tx", "u2", io.github.davlatov284.octo.model.PaymentStatus.UNKNOWN,
                "weird_status", sha1Hex("k" + "u2" + "weird_status"), null,
                null, null, null, null, null, null, null, null, null, null, null, null);
        assertThat(SignatureVerifier.verify(n, "k")).isTrue();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=SignatureVerifierTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement `SignatureVerifier.java`**

```java
package io.github.davlatov284.octo.webhook;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Verifies status-notification signatures: {@code sha1(unique_key + uuid + status)}
 * compared case-insensitively against the {@code signature} field.
 *
 * <p>The OCTO docs leave the concatenation underspecified ("sha1(unique_key,
 * uuid, status)"); this implementation uses plain concatenation in that order.
 * The {@code unique_key} must be requested from the OCTO technical team —
 * confirm the exact formula with them before enforcing verification in
 * production.
 */
public final class SignatureVerifier {

    private SignatureVerifier() {
    }

    /**
     * @return true when the notification's signature matches; false on any
     *         missing input or mismatch (never throws)
     */
    public static boolean verify(StatusNotification notification, String notificationKey) {
        if (notification == null || notificationKey == null || notificationKey.isBlank()
                || notification.signature() == null || notification.signature().isBlank()) {
            return false;
        }
        String input = notificationKey + notification.paymentUuid() + notification.rawStatus();
        String expected = sha1Hex(input);
        return expected.equalsIgnoreCase(notification.signature());
    }

    private static String sha1Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            return HexFormat.of().formatHex(digest.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-1 unavailable in this JVM", e); // cannot happen on JDK 21
        }
    }
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=SignatureVerifierTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): sha1 status-notification signature verification"
```

---

### Task 15: Handler contract (events, CaptureDecision, OctoPaymentHandler, WebhookResponse)

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/PaymentEvent.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/CaptureEvent.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/CardBoundEvent.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/CaptureDecision.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/OctoPaymentHandler.java`
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/WebhookResponse.java`
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/webhook/HandlerContractTest.java`

- [ ] **Step 1: Write the failing test**

`HandlerContractTest.java`:
```java
package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.model.TokenStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThatCode;

class HandlerContractTest {

    @Test
    void captureDecisionFactories() {
        assertThat(CaptureDecision.capture().acceptStatus()).isEqualTo("capture");
        assertThat(CaptureDecision.capture().finalAmount()).isNull();
        assertThat(CaptureDecision.capture(new BigDecimal("10")).finalAmount()).isEqualByComparingTo("10");
        assertThat(CaptureDecision.cancel().acceptStatus()).isEqualTo("cancel");
        assertThat(CaptureDecision.cancel().finalAmount()).isNull();
        assertThatThrownBy(() -> CaptureDecision.capture(new BigDecimal("-1")))
                .isInstanceOf(OctoValidationException.class);
    }

    @Test
    void allHandlerMethodsHaveDefaults() {
        OctoPaymentHandler bare = new OctoPaymentHandler() {
        };
        StatusNotification n = new StatusNotification("tx", "u", PaymentStatus.SUCCEEDED, "succeeded",
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        PaymentEvent pe = new PaymentEvent(n, PaymentStatus.SUCCEEDED);
        CaptureEvent ce = new CaptureEvent(new CaptureCallback("s", "u", "capture", new BigDecimal("5")));
        CardBoundEvent be = new CardBoundEvent(new TokenCallback("tx", "p", "2006", "N", "tok", TokenStatus.ACTIVE, "active"));

        assertThatCode(() -> {
            bare.onPaymentSucceeded(pe);
            bare.onPaymentCanceled(pe);
            bare.onStatusChanged(pe);
            bare.onCardBound(be);
            bare.onCardBindFailed(be);
        }).doesNotThrowAnyException();
        // default capture decision is full capture — matches one-stage semantics
        assertThat(bare.onCaptureRequired(ce).acceptStatus()).isEqualTo("capture");
    }

    @Test
    void eventConvenienceAccessors() {
        StatusNotification n = new StatusNotification("tx-9", "uuid-9", PaymentStatus.CANCELED, "canceled",
                null, null, null, null, null, null, null, null, null, null, null, null, null, null);
        PaymentEvent pe = new PaymentEvent(n, PaymentStatus.SUCCEEDED); // effective status may differ after API re-check
        assertThat(pe.paymentUuid()).isEqualTo("uuid-9");
        assertThat(pe.shopTransactionId()).isEqualTo("tx-9");
        assertThat(pe.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(pe.notification().status()).isEqualTo(PaymentStatus.CANCELED);

        CaptureEvent ce = new CaptureEvent(new CaptureCallback("s", "uuid-c", "capture", new BigDecimal("7")));
        assertThat(ce.paymentUuid()).isEqualTo("uuid-c");
        assertThat(ce.suggestedAmount()).isEqualByComparingTo("7");

        CardBoundEvent be = new CardBoundEvent(new TokenCallback("tx", "p", "2006", "N", "tok-5", TokenStatus.ACTIVE, "active"));
        assertThat(be.cardToken()).isEqualTo("tok-5");
        assertThat(be.success()).isTrue();
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=HandlerContractTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`PaymentEvent.java`:
```java
package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.model.PaymentStatus;

/**
 * A payment status event delivered to {@link OctoPaymentHandler}.
 *
 * @param notification the raw notification as received
 * @param status       the effective status — re-verified against the OCTO API
 *                     when verification is enabled, otherwise the payload status
 */
public record PaymentEvent(StatusNotification notification, PaymentStatus status) {

    public String paymentUuid() {
        return notification.paymentUuid();
    }

    public String shopTransactionId() {
        return notification.shopTransactionId();
    }
}
```

`CaptureEvent.java`:
```java
package io.github.davlatov284.octo.webhook;

import java.math.BigDecimal;

/** A two-stage capture-confirmation request. Decide with {@link CaptureDecision}. */
public record CaptureEvent(CaptureCallback callback) {

    public String paymentUuid() {
        return callback.paymentUuid();
    }

    /** The amount OCTO suggests (usually the held amount); may be null. */
    public BigDecimal suggestedAmount() {
        return callback.finalAmount();
    }
}
```

`CardBoundEvent.java`:
```java
package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.model.TokenStatus;

/** Result of a card-binding (tokenization) attempt, carrying the token on success. */
public record CardBoundEvent(TokenCallback callback) {

    /** The card token to persist. Null/meaningless when {@link #success()} is false. */
    public String cardToken() {
        return callback.cardToken();
    }

    public boolean success() {
        return callback.status() == TokenStatus.ACTIVE;
    }
}
```

`CaptureDecision.java`:
```java
package io.github.davlatov284.octo.webhook;

import io.github.davlatov284.octo.exception.OctoValidationException;

import java.math.BigDecimal;

/**
 * Merchant decision for a held two-stage payment: capture (optionally a smaller
 * amount — OCTO refunds the difference) or cancel (release the hold).
 */
public final class CaptureDecision {

    private final String acceptStatus;
    private final BigDecimal finalAmount;

    private CaptureDecision(String acceptStatus, BigDecimal finalAmount) {
        this.acceptStatus = acceptStatus;
        this.finalAmount = finalAmount;
    }

    /** Capture the full held amount. */
    public static CaptureDecision capture() {
        return new CaptureDecision("capture", null);
    }

    /** Capture a specific (possibly smaller) amount; the difference is auto-refunded. */
    public static CaptureDecision capture(BigDecimal finalAmount) {
        if (finalAmount == null || finalAmount.signum() <= 0) {
            throw new OctoValidationException("CaptureDecision: finalAmount must be positive");
        }
        return new CaptureDecision("capture", finalAmount);
    }

    /** Release the hold. */
    public static CaptureDecision cancel() {
        return new CaptureDecision("cancel", null);
    }

    public String acceptStatus() {
        return acceptStatus;
    }

    /** Null means "OCTO's suggested/held amount". */
    public BigDecimal finalAmount() {
        return finalAmount;
    }
}
```

`OctoPaymentHandler.java`:
```java
package io.github.davlatov284.octo.webhook;

/**
 * THE single interface a merchant implements to receive OCTO events. All
 * methods have defaults — override only what you need.
 *
 * <pre>{@code
 * @Component
 * class MyHandler implements OctoPaymentHandler {
 *     @Override
 *     public void onPaymentSucceeded(PaymentEvent e) {
 *         orders.markPaid(e.shopTransactionId());
 *     }
 * }
 * }</pre>
 *
 * <p><strong>Idempotency:</strong> OCTO re-sends capture-confirmation callbacks
 * until it receives a decision, and may repeat status notifications. Handlers
 * MUST tolerate duplicate events for the same payment.
 */
public interface OctoPaymentHandler {

    /** Payment completed successfully (also receives {@link #onStatusChanged}). */
    default void onPaymentSucceeded(PaymentEvent event) {
    }

    /** Payment canceled (also receives {@link #onStatusChanged}). */
    default void onPaymentCanceled(PaymentEvent event) {
    }

    /** Every status notification, regardless of status (called in addition to the specific hooks). */
    default void onStatusChanged(PaymentEvent event) {
    }

    /**
     * A two-stage payment is held and awaits your decision. Default: capture in
     * full. MUST be idempotent — OCTO repeats this callback until answered.
     */
    default CaptureDecision onCaptureRequired(CaptureEvent event) {
        return CaptureDecision.capture();
    }

    /** Card tokenization succeeded — persist {@code event.cardToken()} here. */
    default void onCardBound(CardBoundEvent event) {
    }

    /** Card tokenization failed. */
    default void onCardBindFailed(CardBoundEvent event) {
    }
}
```

`WebhookResponse.java`:
```java
package io.github.davlatov284.octo.webhook;

/**
 * The HTTP answer your endpoint must write back to OCTO. Produced by
 * {@link OctoWebhookProcessor#process}; the body is JSON (or empty).
 */
public record WebhookResponse(int status, String body) {
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-core test -Dtest=HandlerContractTest`
Expected: PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(core): OctoPaymentHandler contract with default methods and CaptureDecision"
```

---

### Task 16: OctoWebhookProcessor

**Files:**
- Create: `octo-core/src/main/java/io/github/davlatov284/octo/webhook/OctoWebhookProcessor.java`
- Modify: `octo-core/src/main/java/io/github/davlatov284/octo/OctoClient.java` (add `webhookProcessor()`)
- Test: `octo-core/src/test/java/io/github/davlatov284/octo/webhook/OctoWebhookProcessorTest.java`

- [ ] **Step 1: Write the failing test**

`OctoWebhookProcessorTest.java`:
```java
package io.github.davlatov284.octo.webhook;

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.PaymentStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;

@WireMockTest
class OctoWebhookProcessorTest {

    static class RecordingHandler implements OctoPaymentHandler {
        PaymentEvent succeeded;
        PaymentEvent canceled;
        PaymentEvent changed;
        CaptureEvent captureEvent;
        CardBoundEvent bound;
        CardBoundEvent bindFailed;
        CaptureDecision decision = CaptureDecision.capture();
        RuntimeException toThrow;

        @Override
        public void onPaymentSucceeded(PaymentEvent e) {
            if (toThrow != null) throw toThrow;
            succeeded = e;
        }

        @Override
        public void onPaymentCanceled(PaymentEvent e) {
            canceled = e;
        }

        @Override
        public void onStatusChanged(PaymentEvent e) {
            changed = e;
        }

        @Override
        public CaptureDecision onCaptureRequired(CaptureEvent e) {
            if (toThrow != null) throw toThrow;
            captureEvent = e;
            return decision;
        }

        @Override
        public void onCardBound(CardBoundEvent e) {
            bound = e;
        }

        @Override
        public void onCardBindFailed(CardBoundEvent e) {
            bindFailed = e;
        }
    }

    private static OctoClient client(WireMockRuntimeInfo wm, String notificationKey, boolean verifyStatus) {
        return OctoClient.builder()
                .shopId(123L).secret("s3cret")
                .baseUrl(wm.getHttpBaseUrl())
                .notificationKey(notificationKey)
                .verifyStatusOnNotification(verifyStatus)
                .build();
    }

    private static String sha1(String s) throws Exception {
        return HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-1").digest(s.getBytes(StandardCharsets.UTF_8)));
    }

    // --- capture callbacks ---

    @Test
    void captureCallbackAnswersWithHandlerDecision(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        h.decision = CaptureDecision.capture(new BigDecimal("1000.00"));
        OctoWebhookProcessor p = client(wm, null, false).webhookProcessor(h);

        WebhookResponse r = p.process(NotificationParserTest.CAPTURE_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body()).contains("\"accept_status\":\"capture\"").contains("\"final_amount\":1000.00");
        assertThat(h.captureEvent.paymentUuid()).isEqualTo("0800a75f-1f50-4da8-9225-ae43028cbad1");
    }

    @Test
    void captureCancelOmitsFinalAmount(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        h.decision = CaptureDecision.cancel();
        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.CAPTURE_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body()).contains("\"accept_status\":\"cancel\"").doesNotContain("final_amount");
    }

    @Test
    void captureCallbackWithWrongSecretIs403(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        String badSecret = NotificationParserTest.CAPTURE_JSON.replace("s3cret", "WRONG");

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(badSecret);

        assertThat(r.status()).isEqualTo(403);
        assertThat(h.captureEvent).isNull(); // handler never called
    }

    // --- token callbacks ---

    @Test
    void tokenCallbackDispatchesAndAnswersSuccess(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.TOKEN_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(r.body()).contains("\"status\":\"success\"");
        assertThat(h.bound.cardToken()).isEqualTo("sdf9g87sd6f9g876sdf9g876sdf98g");
        assertThat(h.bindFailed).isNull();
    }

    @Test
    void failedTokenCallbackDispatchesBindFailed(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        String failed = NotificationParserTest.TOKEN_JSON.replace("\"active\"", "\"failed\"");

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(failed);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.bindFailed).isNotNull();
        assertThat(h.bound).isNull();
    }

    // --- status notifications ---

    @Test
    void statusNotificationDispatchesWithoutKeyOrVerify(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.changed).isNotNull();
        assertThat(h.succeeded).isNotNull();
        assertThat(h.succeeded.status()).isEqualTo(PaymentStatus.SUCCEEDED);
        assertThat(h.canceled).isNull();
    }

    @Test
    void statusNotificationWithBadSignatureIs403WhenKeyConfigured(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, "my-key", false).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(403);
        assertThat(h.changed).isNull();
    }

    @Test
    void statusNotificationWithGoodSignatureDispatches(WireMockRuntimeInfo wm) throws Exception {
        RecordingHandler h = new RecordingHandler();
        String sig = sha1("my-key" + "4556a13e-f763-4b91-9387-92395fd51ccf" + "succeeded");
        String body = NotificationParserTest.STATUS_JSON
                .replace("64F35398F22FE63FE780583F8BEEDE170094CE5D", sig);

        WebhookResponse r = client(wm, "my-key", false).webhookProcessor(h).process(body);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.succeeded).isNotNull();
    }

    @Test
    void verifyStatusReChecksViaApiAndUsesApiStatus(WireMockRuntimeInfo wm) {
        // payload says succeeded, API says canceled → handler sees canceled
        stubFor(post("/prepare_payment").willReturn(okJson("""
                {"error":0,"data":{"shop_transaction_id":"7339d5be-871b-45d8-ab07-dbbd51364c2f",
                 "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"canceled"}}""")));
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, true).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.canceled).isNotNull();
        assertThat(h.succeeded).isNull();
        assertThat(h.canceled.status()).isEqualTo(PaymentStatus.CANCELED);
        assertThat(h.canceled.notification().status()).isEqualTo(PaymentStatus.SUCCEEDED); // raw payload kept
        verify(postRequestedFor(urlEqualTo("/prepare_payment")));
    }

    @Test
    void verifyStatusFallsBackToPayloadWhenApiUnreachable(WireMockRuntimeInfo wm) {
        stubFor(post("/prepare_payment").willReturn(aResponse().withStatus(500).withBody("boom")));
        RecordingHandler h = new RecordingHandler();

        WebhookResponse r = client(wm, null, true).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(200);
        assertThat(h.succeeded).isNotNull(); // payload status used
    }

    // --- error paths ---

    @Test
    void malformedBodyIs400(WireMockRuntimeInfo wm) {
        WebhookResponse r = client(wm, null, false).webhookProcessor(new RecordingHandler()).process("{\"foo\":1}");
        assertThat(r.status()).isEqualTo(400);
    }

    @Test
    void handlerExceptionIs500(WireMockRuntimeInfo wm) {
        RecordingHandler h = new RecordingHandler();
        h.toThrow = new IllegalStateException("merchant bug");

        WebhookResponse r = client(wm, null, false).webhookProcessor(h).process(NotificationParserTest.STATUS_JSON);

        assertThat(r.status()).isEqualTo(500);
    }
}
```

Also make the test fixtures in `NotificationParserTest` accessible: they are already declared `static final` package-visible (no `private`) — keep them that way.

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-core test -Dtest=OctoWebhookProcessorTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement `OctoWebhookProcessor.java`**

```java
package io.github.davlatov284.octo.webhook;

import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.exception.OctoException;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoJson;
import io.github.davlatov284.octo.model.PaymentStatus;
import io.github.davlatov284.octo.payment.PaymentStatusInfo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Framework-agnostic webhook dispatcher. Feed it the raw request body from ANY
 * web framework; write back the returned {@link WebhookResponse} status + body.
 *
 * <p>What it does for you: payload discrimination (3 callback shapes on one
 * URL), capture-callback authentication (echoed secret), optional signature
 * verification, optional API status re-check, dispatch to your
 * {@link OctoPaymentHandler}, and the correct response shape per callback type.
 */
public final class OctoWebhookProcessor {

    private static final Logger log = LoggerFactory.getLogger(OctoWebhookProcessor.class);

    private final OctoClient client;
    private final OctoPaymentHandler handler;
    private final boolean verifyStatusOnNotification;

    /** Prefer {@code OctoClient.webhookProcessor(handler)} which reads the client config. */
    public OctoWebhookProcessor(OctoClient client, OctoPaymentHandler handler, boolean verifyStatusOnNotification) {
        this.client = client;
        this.handler = handler;
        this.verifyStatusOnNotification = verifyStatusOnNotification;
    }

    /** Processes a raw callback body and returns the HTTP answer to write. */
    public WebhookResponse process(String rawBody) {
        OctoCallback callback;
        try {
            callback = NotificationParser.parse(rawBody);
        } catch (OctoValidationException e) {
            log.warn("Rejected unrecognized OCTO callback: {}", e.getMessage());
            return new WebhookResponse(400, "{\"error\":\"unrecognized payload\"}");
        }
        try {
            return switch (callback) {
                case CaptureCallback c -> handleCapture(c);
                case TokenCallback t -> handleToken(t);
                case StatusNotification n -> handleStatus(n);
            };
        } catch (RuntimeException e) {
            log.error("OctoPaymentHandler threw while processing {}", callback.getClass().getSimpleName(), e);
            return new WebhookResponse(500, "{\"error\":\"handler error\"}");
        }
    }

    private WebhookResponse handleCapture(CaptureCallback c) {
        if (c.octoSecret() == null || !c.octoSecret().equals(client.config().secret())) {
            log.warn("Capture callback for {} rejected: echoed secret mismatch", c.paymentUuid());
            return new WebhookResponse(403, "{\"error\":\"invalid secret\"}");
        }
        CaptureDecision decision = handler.onCaptureRequired(new CaptureEvent(c));
        ObjectNode body = OctoJson.newObject();
        body.put("accept_status", decision.acceptStatus());
        if (decision.finalAmount() != null) {
            body.put("final_amount", decision.finalAmount());
        }
        return new WebhookResponse(200, body.toString());
    }

    private WebhookResponse handleToken(TokenCallback t) {
        CardBoundEvent event = new CardBoundEvent(t);
        if (event.success()) {
            handler.onCardBound(event);
        } else {
            handler.onCardBindFailed(event);
        }
        // OCTO requires HTTP 200 with this shape, else it retries 3x and kills the token
        return new WebhookResponse(200, "{\"status\":\"success\",\"message\":\"OK\"}");
    }

    private WebhookResponse handleStatus(StatusNotification n) {
        String key = client.config().notificationKey();
        if (key != null && !key.isBlank() && !SignatureVerifier.verify(n, key)) {
            log.warn("Status notification for {} rejected: bad signature", n.paymentUuid());
            return new WebhookResponse(403, "{\"error\":\"invalid signature\"}");
        }
        PaymentStatus effective = n.status();
        if (verifyStatusOnNotification && n.shopTransactionId() != null) {
            try {
                PaymentStatusInfo info = client.payments().status(n.shopTransactionId());
                if (info.status() != n.status()) {
                    log.warn("Status mismatch for {}: notification says {}, API says {} — using API value",
                            n.paymentUuid(), n.rawStatus(), info.rawStatus());
                }
                effective = info.status();
            } catch (OctoException e) {
                log.warn("Could not re-verify status for {} ({}); using payload status",
                        n.paymentUuid(), e.getMessage());
            }
        }
        PaymentEvent event = new PaymentEvent(n, effective);
        handler.onStatusChanged(event);
        switch (effective) {
            case SUCCEEDED -> handler.onPaymentSucceeded(event);
            case CANCELED -> handler.onPaymentCanceled(event);
            default -> { /* specific hooks only for terminal states */ }
        }
        // merchant response for status notifications is undocumented; plain 200 acknowledges
        return new WebhookResponse(200, "");
    }
}
```

- [ ] **Step 4: Wire into `OctoClient`**

Add import and method to `OctoClient.java`:
```java
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
```
```java
    /**
     * Creates a webhook processor bound to this client. Status re-verification
     * follows {@code verifyStatusOnNotification} from the builder.
     */
    public OctoWebhookProcessor webhookProcessor(OctoPaymentHandler handler) {
        return new OctoWebhookProcessor(this, handler, config.verifyStatusOnNotification());
    }
```

- [ ] **Step 5: Run test + whole core module**

Run: `mvn -q -pl octo-core test`
Expected: ALL PASS

- [ ] **Step 6: Commit**

```bash
git add -A && git commit -m "feat(core): OctoWebhookProcessor — auth, signature, status re-check, dispatch"
```

---

### Task 17: Starter — OctoProperties + OctoAutoConfiguration

**Files:**
- Create: `octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/OctoProperties.java`
- Create: `octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/OctoAutoConfiguration.java`
- Create: `octo-spring-boot-starter/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- Test: `octo-spring-boot-starter/src/test/java/io/github/davlatov284/octo/spring/OctoAutoConfigurationTest.java`

- [ ] **Step 1: Write the failing test**

`OctoAutoConfigurationTest.java`:
```java
package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class OctoAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(OctoAutoConfiguration.class));

    @Test
    void createsClientFromProperties() {
        runner.withPropertyValues(
                        "octo.shop-id=123",
                        "octo.secret=s3cret",
                        "octo.test=true",
                        "octo.language=uz",
                        "octo.return-url=https://shop.uz/return",
                        "octo.notify-url=https://shop.uz/octo/callback",
                        "octo.notification-key=nkey",
                        "octo.auto-capture=false",
                        "octo.verify-status-on-notification=false",
                        "octo.http.connect-timeout=3s",
                        "octo.http.request-timeout=7s")
                .run(ctx -> {
                    assertThat(ctx).hasSingleBean(OctoClient.class);
                    OctoClient octo = ctx.getBean(OctoClient.class);
                    assertThat(octo.config().shopId()).isEqualTo(123L);
                    assertThat(octo.config().secret()).isEqualTo("s3cret");
                    assertThat(octo.config().testMode()).isTrue();
                    assertThat(octo.config().language()).isEqualTo(Language.UZ);
                    assertThat(octo.config().defaultReturnUrl()).isEqualTo("https://shop.uz/return");
                    assertThat(octo.config().defaultNotifyUrl()).isEqualTo("https://shop.uz/octo/callback");
                    assertThat(octo.config().notificationKey()).isEqualTo("nkey");
                    assertThat(octo.config().defaultAutoCapture()).isFalse();
                    assertThat(octo.config().verifyStatusOnNotification()).isFalse();
                    assertThat(octo.config().connectTimeout()).isEqualTo(Duration.ofSeconds(3));
                    assertThat(octo.config().requestTimeout()).isEqualTo(Duration.ofSeconds(7));
                });
    }

    @Test
    void failsFastWithoutCredentials() {
        runner.run(ctx -> assertThat(ctx).hasFailed());
        runner.withPropertyValues("octo.shop-id=123").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("octo.secret");
        });
        runner.withPropertyValues("octo.secret=s").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("octo.shop-id");
        });
    }

    @Test
    void userDefinedClientWins() {
        OctoClient custom = OctoClient.builder().shopId(9L).secret("mine").build();
        runner.withPropertyValues("octo.shop-id=123", "octo.secret=s")
                .withBean("myClient", OctoClient.class, () -> custom)
                .run(ctx -> assertThat(ctx.getBean(OctoClient.class)).isSameAs(custom));
    }

    @Test
    void processorOnlyExistsWithHandlerBean() {
        runner.withPropertyValues("octo.shop-id=123", "octo.secret=s")
                .run(ctx -> assertThat(ctx).doesNotHaveBean(OctoWebhookProcessor.class));

        runner.withPropertyValues("octo.shop-id=123", "octo.secret=s")
                .withBean(TestHandler.class)
                .run(ctx -> assertThat(ctx).hasSingleBean(OctoWebhookProcessor.class));
    }

    static class TestHandler implements OctoPaymentHandler {
    }
}
```

- [ ] **Step 2: Run test to verify it fails**

Run: `mvn -q -pl octo-spring-boot-starter test -Dtest=OctoAutoConfigurationTest`
Expected: COMPILATION ERROR

- [ ] **Step 3: Implement**

`OctoProperties.java`:
```java
package io.github.davlatov284.octo.spring;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * {@code octo.*} configuration properties.
 *
 * <pre>{@code
 * octo:
 *   shop-id: 123
 *   secret: ${OCTO_SECRET}
 *   test: true
 *   notify-url: https://shop.uz/api/octo/callback
 * }</pre>
 */
@ConfigurationProperties(prefix = "octo")
public class OctoProperties {

    /** Shop ID from the OCTO merchant cabinet. Required. */
    private Long shopId;

    /** Secret key from the OCTO merchant cabinet. Required. */
    private String secret;

    /** Create payments as test transactions by default. */
    private boolean test = false;

    /** OCTO API host. */
    private String baseUrl = "https://secure.octo.uz";

    /** Default hosted payment page language: en, uz or ru. */
    private String language;

    /** Default return_url for created payments. */
    private String returnUrl;

    /** Default notify_url (webhook) for created payments. */
    private String notifyUrl;

    /** unique_key from the OCTO technical team; enables signature verification when set. */
    private String notificationKey;

    /** Re-check payment status via the API before dispatching a notification (doc-recommended). */
    private boolean verifyStatusOnNotification = true;

    /** Default auto_capture for created payments (true = one-stage). */
    private boolean autoCapture = true;

    private final Webhook webhook = new Webhook();

    private final Http http = new Http();

    public Long getShopId() {
        return shopId;
    }

    public void setShopId(Long shopId) {
        this.shopId = shopId;
    }

    public String getSecret() {
        return secret;
    }

    public void setSecret(String secret) {
        this.secret = secret;
    }

    public boolean isTest() {
        return test;
    }

    public void setTest(boolean test) {
        this.test = test;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getReturnUrl() {
        return returnUrl;
    }

    public void setReturnUrl(String returnUrl) {
        this.returnUrl = returnUrl;
    }

    public String getNotifyUrl() {
        return notifyUrl;
    }

    public void setNotifyUrl(String notifyUrl) {
        this.notifyUrl = notifyUrl;
    }

    public String getNotificationKey() {
        return notificationKey;
    }

    public void setNotificationKey(String notificationKey) {
        this.notificationKey = notificationKey;
    }

    public boolean isVerifyStatusOnNotification() {
        return verifyStatusOnNotification;
    }

    public void setVerifyStatusOnNotification(boolean verifyStatusOnNotification) {
        this.verifyStatusOnNotification = verifyStatusOnNotification;
    }

    public boolean isAutoCapture() {
        return autoCapture;
    }

    public void setAutoCapture(boolean autoCapture) {
        this.autoCapture = autoCapture;
    }

    public Webhook getWebhook() {
        return webhook;
    }

    public Http getHttp() {
        return http;
    }

    public static class Webhook {

        /** Register the built-in webhook endpoint. */
        private boolean enabled = true;

        /** Path of the built-in webhook endpoint. */
        private String path = "/api/octo/callback";

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getPath() {
            return path;
        }

        public void setPath(String path) {
            this.path = path;
        }
    }

    public static class Http {

        private Duration connectTimeout = Duration.ofSeconds(10);

        private Duration requestTimeout = Duration.ofSeconds(30);

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getRequestTimeout() {
            return requestTimeout;
        }

        public void setRequestTimeout(Duration requestTimeout) {
            this.requestTimeout = requestTimeout;
        }
    }
}
```

`OctoAutoConfiguration.java`:
```java
package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.OctoClient;
import io.github.davlatov284.octo.model.Language;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.util.Locale;

/**
 * Auto-configures an {@link OctoClient} from {@code octo.*} properties and an
 * {@link OctoWebhookProcessor} when the application defines an
 * {@link OctoPaymentHandler} bean.
 */
@AutoConfiguration
@EnableConfigurationProperties(OctoProperties.class)
public class OctoAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public OctoClient octoClient(OctoProperties p) {
        if (p.getShopId() == null) {
            throw new IllegalStateException(
                    "Missing required property 'octo.shop-id' (your shop ID from merchant.octo.uz)");
        }
        if (p.getSecret() == null || p.getSecret().isBlank()) {
            throw new IllegalStateException(
                    "Missing required property 'octo.secret' (your secret key from merchant.octo.uz)");
        }
        OctoClient.Builder b = OctoClient.builder()
                .shopId(p.getShopId())
                .secret(p.getSecret())
                .testMode(p.isTest())
                .baseUrl(p.getBaseUrl())
                .defaultAutoCapture(p.isAutoCapture())
                .verifyStatusOnNotification(p.isVerifyStatusOnNotification())
                .connectTimeout(p.getHttp().getConnectTimeout())
                .requestTimeout(p.getHttp().getRequestTimeout());
        if (p.getLanguage() != null) {
            b.language(Language.valueOf(p.getLanguage().toUpperCase(Locale.ROOT)));
        }
        if (p.getReturnUrl() != null) {
            b.defaultReturnUrl(p.getReturnUrl());
        }
        if (p.getNotifyUrl() != null) {
            b.defaultNotifyUrl(p.getNotifyUrl());
        }
        if (p.getNotificationKey() != null) {
            b.notificationKey(p.getNotificationKey());
        }
        return b.build();
    }

    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(OctoPaymentHandler.class)
    public OctoWebhookProcessor octoWebhookProcessor(OctoClient client, OctoPaymentHandler handler) {
        return client.webhookProcessor(handler);
    }
}
```

`org.springframework.boot.autoconfigure.AutoConfiguration.imports` (one line per autoconfig; the second class arrives in Task 18 — add both lines NOW so Task 18 only adds the class):
```text
io.github.davlatov284.octo.spring.OctoAutoConfiguration
io.github.davlatov284.octo.spring.OctoWebhookAutoConfiguration
```

NOTE: with the imports line present before the class exists, the starter module will fail to start contexts that hit `OctoWebhookAutoConfiguration`. To keep Task 17 green on its own, create a minimal placeholder now (fully replaced in Task 18):

`OctoWebhookAutoConfiguration.java` (placeholder version):
```java
package io.github.davlatov284.octo.spring;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;

/** Webhook endpoint auto-configuration — completed in the controller task. */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class OctoWebhookAutoConfiguration {
}
```

- [ ] **Step 4: Run test to verify it passes**

Run: `mvn -q -pl octo-spring-boot-starter test -Dtest=OctoAutoConfigurationTest`
Expected: PASS (requires `mvn -q -pl octo-core install` first if reactor resolution fails; from the root, `mvn -q test` builds both in order)

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(starter): octo.* properties binding and OctoClient auto-configuration"
```

---

### Task 18: Starter — OctoWebhookController + MockMvc tests

**Files:**
- Create: `octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/OctoWebhookController.java`
- Modify: `octo-spring-boot-starter/src/main/java/io/github/davlatov284/octo/spring/OctoWebhookAutoConfiguration.java` (replace placeholder)
- Test: `octo-spring-boot-starter/src/test/java/io/github/davlatov284/octo/spring/OctoWebhookControllerTest.java`
- Test: `octo-spring-boot-starter/src/test/java/io/github/davlatov284/octo/spring/OctoWebhookControllerNoHandlerTest.java`
- Test: `octo-spring-boot-starter/src/test/java/io/github/davlatov284/octo/spring/TestApplication.java`

- [ ] **Step 1: Write the failing tests**

`TestApplication.java` (test sources):
```java
package io.github.davlatov284.octo.spring;

import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class TestApplication {
}
```

`OctoWebhookControllerTest.java`:
```java
package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.webhook.CaptureEvent;
import io.github.davlatov284.octo.webhook.CaptureDecision;
import io.github.davlatov284.octo.webhook.CardBoundEvent;
import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.PaymentEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = {TestApplication.class, OctoWebhookControllerTest.HandlerConfig.class},
        properties = {
                "octo.shop-id=123",
                "octo.secret=s3cret",
                "octo.verify-status-on-notification=false"
        })
@AutoConfigureMockMvc
class OctoWebhookControllerTest {

    static final String CAPTURE_JSON = """
            {"octo_secret":"s3cret","octo_payment_UUID":"0800a75f-1f50-4da8-9225-ae43028cbad1",
             "accept_status":"capture","final_amount":437278.66}""";

    static final String TOKEN_JSON = """
            {"shop_transaction_id":"d87f4hd8d76f4h58d","pan":"4276380012341025","exp":"2006",
             "cardHolderName":"BOB MARLEY","card_token":"sdf9g87sd6f9g876sdf9g876sdf98g","status":"active"}""";

    static final String STATUS_JSON = """
            {"shop_transaction_id":"7339d5be-871b-45d8-ab07-dbbd51364c2f",
             "octo_payment_UUID":"4556a13e-f763-4b91-9387-92395fd51ccf","status":"succeeded",
             "signature":"64F35398F22FE63FE780583F8BEEDE170094CE5D","hash_key":"x",
             "currency":"UZS","card_vendor":"Visa"}""";

    static class RecordingHandler implements OctoPaymentHandler {
        PaymentEvent succeeded;
        CaptureEvent capture;
        CardBoundEvent bound;

        @Override
        public void onPaymentSucceeded(PaymentEvent e) {
            succeeded = e;
        }

        @Override
        public CaptureDecision onCaptureRequired(CaptureEvent e) {
            capture = e;
            return CaptureDecision.capture();
        }

        @Override
        public void onCardBound(CardBoundEvent e) {
            bound = e;
        }
    }

    @TestConfiguration
    static class HandlerConfig {
        @Bean
        RecordingHandler octoPaymentHandler() {
            return new RecordingHandler();
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    RecordingHandler handler;

    @Test
    void captureCallbackAnsweredWithDecision() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content(CAPTURE_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("application/json"))
                .andExpect(jsonPath("$.accept_status").value("capture"));
        assertThat(handler.capture).isNotNull();
    }

    @Test
    void captureCallbackWrongSecretIs403() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json")
                        .content(CAPTURE_JSON.replace("s3cret", "WRONG")))
                .andExpect(status().isForbidden());
    }

    @Test
    void tokenCallbackAnsweredWithSuccess() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content(TOKEN_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("success"));
        assertThat(handler.bound).isNotNull();
        assertThat(handler.bound.cardToken()).isEqualTo("sdf9g87sd6f9g876sdf9g876sdf98g");
    }

    @Test
    void statusNotificationDispatched() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content(STATUS_JSON))
                .andExpect(status().isOk());
        assertThat(handler.succeeded).isNotNull();
        assertThat(handler.succeeded.paymentUuid()).isEqualTo("4556a13e-f763-4b91-9387-92395fd51ccf");
    }

    @Test
    void garbageIs400() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content("{\"x\":1}"))
                .andExpect(status().isBadRequest());
    }
}
```

`OctoWebhookControllerNoHandlerTest.java`:
```java
package io.github.davlatov284.octo.spring;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = TestApplication.class,
        properties = {"octo.shop-id=123", "octo.secret=s3cret"})
@AutoConfigureMockMvc
class OctoWebhookControllerNoHandlerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void answers501WithoutHandlerBean() throws Exception {
        mvc.perform(post("/api/octo/callback").contentType("application/json").content("{}"))
                .andExpect(status().is(501));
    }
}
```

Also add a custom-path test class:

`OctoWebhookControllerCustomPathTest.java` (same package):
```java
package io.github.davlatov284.octo.spring;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(classes = TestApplication.class,
        properties = {"octo.shop-id=123", "octo.secret=s3cret", "octo.webhook.path=/custom/octo"})
@AutoConfigureMockMvc
class OctoWebhookControllerCustomPathTest {

    @Autowired
    MockMvc mvc;

    @Test
    void mapsToConfiguredPath() throws Exception {
        mvc.perform(post("/custom/octo").contentType("application/json").content("{}"))
                .andExpect(status().is(501)); // no handler bean here; 501 proves the mapping works
        mvc.perform(post("/api/octo/callback").contentType("application/json").content("{}"))
                .andExpect(status().isNotFound());
    }
}
```

- [ ] **Step 2: Run tests to verify they fail**

Run: `mvn -q -pl octo-spring-boot-starter test -Dtest='OctoWebhookController*'`
Expected: FAIL (404s — controller doesn't exist)

- [ ] **Step 3: Implement**

`OctoWebhookController.java`:
```java
package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import io.github.davlatov284.octo.webhook.WebhookResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives all OCTO callbacks on a single POST endpoint
 * ({@code octo.webhook.path}, default {@code /api/octo/callback}) and delegates
 * to the {@link OctoWebhookProcessor}. Set this URL as {@code notify_url} /
 * {@code bind_notify_url} in the OCTO merchant cabinet.
 */
@RestController
public class OctoWebhookController {

    private final ObjectProvider<OctoWebhookProcessor> processor;

    public OctoWebhookController(ObjectProvider<OctoWebhookProcessor> processor) {
        this.processor = processor;
    }

    @PostMapping("${octo.webhook.path:/api/octo/callback}")
    public ResponseEntity<String> handle(@RequestBody String body) {
        OctoWebhookProcessor p = processor.getIfAvailable();
        if (p == null) {
            return ResponseEntity.status(501)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("{\"error\":\"No OctoPaymentHandler bean registered — implement io.github.davlatov284.octo.webhook.OctoPaymentHandler\"}");
        }
        WebhookResponse r = p.process(body);
        return ResponseEntity.status(r.status())
                .contentType(MediaType.APPLICATION_JSON)
                .body(r.body());
    }
}
```

Replace the placeholder `OctoWebhookAutoConfiguration.java`:
```java
package io.github.davlatov284.octo.spring;

import io.github.davlatov284.octo.webhook.OctoPaymentHandler;
import io.github.davlatov284.octo.webhook.OctoWebhookProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.DispatcherServlet;

/**
 * Registers the built-in webhook endpoint in servlet web applications.
 * Disable with {@code octo.webhook.enabled=false} if you prefer to wire the
 * {@link OctoWebhookProcessor} into your own controller.
 */
@AutoConfiguration(after = OctoAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass(DispatcherServlet.class)
@ConditionalOnProperty(prefix = "octo.webhook", name = "enabled", havingValue = "true", matchIfMissing = true)
public class OctoWebhookAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OctoWebhookAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean
    public OctoWebhookController octoWebhookController(ObjectProvider<OctoWebhookProcessor> processor,
                                                       OctoProperties properties) {
        if (processor.getIfAvailable() == null) {
            log.warn("OCTO webhook endpoint {} is active but no OctoPaymentHandler bean exists — "
                    + "callbacks will be answered with 501. Implement OctoPaymentHandler to receive payment events.",
                    properties.getWebhook().getPath());
        }
        return new OctoWebhookController(processor);
    }
}
```

- [ ] **Step 4: Run tests to verify they pass**

Run: `mvn -q -pl octo-spring-boot-starter test`
Expected: ALL PASS

- [ ] **Step 5: Commit**

```bash
git add -A && git commit -m "feat(starter): auto-configured webhook endpoint with 3-shape dispatch"
```

---

### Task 19: Full build + Javadoc verification

**Files:**
- Possibly modify: any file with Javadoc gaps

- [ ] **Step 1: Full clean build**

Run: `mvn -q clean install`
Expected: BUILD SUCCESS, all tests green in both modules

- [ ] **Step 2: Javadoc build (catches broken/missing docs)**

Run: `mvn -q javadoc:jar -DskipTests`
Expected: BUILD SUCCESS for both modules. Fix any errors (doclint is off, so only real syntax errors fail — still skim the output for warnings on public API and fix missing `@param`/`@return` on `OctoClient`, `PaymentsApi`, `CardsApi`, `FiscalApi`, `OctoPaymentHandler`, `OctoWebhookProcessor`).

- [ ] **Step 3: Commit (if fixes were made)**

```bash
git add -A && git commit -m "docs: javadoc completeness pass"
```

---

### Task 20: README.md (English)

**Files:**
- Create: `README.md`

- [ ] **Step 1: Write README.md**

Beginner-friendly English, structure mirrors the Click README style. MUST contain these sections, in order, with real code (copy from the implemented API — verify signatures against the source as you write):

1. **Title + one-paragraph pitch** — "OCTO Integration for Java/Spring Boot. You do not need to understand the raw OCTO API..." Language switcher line at the very top: `[🇬🇧 English](README.md) | [🇺🇿 O'zbekcha](README.uz.md)`
2. **What is OCTO?** — UZ payment provider (Uzcard/Humo/Visa/MC), hosted-page vs host-to-host, one-stage vs two-stage in plain words (numbered flow like the Click README).
3. **Modules** — table: `octo-core` (any Java 21 app) vs `octo-spring-boot-starter` (Spring Boot 3).
4. **Installation** — Maven Central coordinates for both modules + gradle snippet.
5. **Quick start (Spring Boot)** — application.yml minimal config; create payment in a service (`octo.payments().create(...)` + redirect to `payUrl()`); implement `OctoPaymentHandler` `@Component` example with `onPaymentSucceeded` + `onCaptureRequired`.
6. **Quick start (plain Java)** — `OctoClient.builder()` + `webhookProcessor(handler).process(body)` in any framework.
7. **Configuration reference** — table of EVERY `octo.*` property with type, default, description (copy from `OctoProperties`).
8. **Recipes** — sub-sections with complete code: one-stage payment; two-stage (hold → capture/cancel, incl. partial capture); status check; refund (full + partial); fiscalization basket; tokenization (bind → onCardBound → payWithToken); host-to-host card payment with OTP chain (with PCI DSS warning); blocking a token; fiscal receipt QR.
9. **Webhook deep dive** — 3 callback types table (marker fields, what the library answers, which handler method fires); idempotency warning; signature verification setup (`notification-key`, note that formula must be confirmed with OCTO support).
10. **Error handling** — exception hierarchy table; `OctoError` codes table; `DeclineReason` usage; no-auto-retry rationale + safe-retry pattern using `status()`.
11. **Testing your integration** — `test: true` flag, no public sandbox, point WireMock at `baseUrl` like the library's own tests.
12. **FAQ** — at least: "Do I need PCI DSS?" (no for hosted page), "Why is there no payment status 'failed'?" (docs quirk, UNKNOWN fallback), "Two-stage hold expiry?" (30-min vs 7/30-day doc contradiction — confirm with OCTO, capture promptly), "Can I use my own webhook controller?" (`octo.webhook.enabled=false` + inject `OctoWebhookProcessor`).
13. **License** — MIT.

- [ ] **Step 2: Verify every code snippet compiles conceptually**

Cross-check each snippet's method names/signatures against the actual source files (e.g. `payments().create`, `CreatePaymentRequest.builder().amount(BigDecimal, Currency)`, `CaptureDecision.capture(BigDecimal)`). Fix mismatches in the README, not the code.

- [ ] **Step 3: Commit**

```bash
git add README.md && git commit -m "docs: English README with full integration guide"
```

---

### Task 21: README.uz.md (Uzbek)

**Files:**
- Create: `README.uz.md`

- [ ] **Step 1: Write README.uz.md**

Full Uzbek (latin script) translation of README.md — same section structure, same code snippets (code, identifiers, yml keys stay English; comments inside snippets translated to Uzbek). Language switcher at top: `[🇬🇧 English](README.md) | [🇺🇿 O'zbekcha](README.uz.md)`.

Terminology to use consistently:
- payment → to'lov; refund → qaytarish (refund); two-stage → ikki bosqichli; hold → ushlab turish (hold); capture → yechib olish (capture); webhook/callback → webhook (xabarnoma); card token → karta tokeni; merchant → merchant (do'kon); secret key → maxfiy kalit; fiscal receipt → fiskal chek.

Keep technical terms that have no natural Uzbek equivalent in English with an Uzbek gloss on first use.

- [ ] **Step 2: Cross-check structure**

Both READMEs must have the same number of sections and the same code blocks (diff the extracted code blocks if unsure: `grep -n '```' README.md | wc -l` equals the same count in README.uz.md).

- [ ] **Step 3: Commit**

```bash
git add README.uz.md && git commit -m "docs: Uzbek README (full mirror of English guide)"
```

---

### Task 22: MEDIUM_POST.md (Uzbek)

**Files:**
- Create: `MEDIUM_POST.md`

- [ ] **Step 1: Write MEDIUM_POST.md**

Publishable Medium article in Uzbek (latin script). Code snippets and identifiers in English. Target length 1200–2000 words. Required structure:

1. **Sarlavha** (title): e.g. "OCTO to'lov tizimini Java/Spring Boot loyihangizga 10 daqiqada ulang"
2. **Muammo** (hook) — payment integration pain in Uzbekistan: raw API docs, OTP chains, callback turlari, imzo tekshirish, har bir loyihada qayta yozish.
3. **OCTO nima?** — short intro, kim uchun.
4. **Kutubxona nima qiladi?** — table or list: what the library handles invisibly (credentials, init_time, UUIDlar, envelope, 3 xil callback, signature, status re-check, API quirklar — peyedTime, YYMM, paymentUUID...).
5. **Oldin/keyin** (before/after) — raw HTTP + manual JSON vs 5-qator `octo.payments().create(...)` comparison.
6. **To'liq integratsiya** — walkthrough: dependency qo'shish → application.yml → to'lov yaratish → webhook handler → test rejimi. Real code from README.
7. **Ikki bosqichli to'lovlar va tokenizatsiya** — short section showing `twoStage()` + `onCaptureRequired` and bind/payWithToken.
8. **Xulosa + havolalar** — GitHub repo, Maven Central coordinates, README.uz.md link.

- [ ] **Step 2: Commit**

```bash
git add MEDIUM_POST.md && git commit -m "docs: Uzbek Medium post draft"
```

---

### Task 23: Final review + release readiness

- [ ] **Step 1: Spec coverage check**

Open `docs/superpowers/specs/2026-06-12-octo-payment-library-design.md` and verify every spec section maps to shipped code/docs:
- §4.2–4.4 API methods ↔ `PaymentsApi`/`CardsApi`/`FiscalApi` (all 13 endpoints)
- §4.5 webhook contract ↔ `webhook` package
- §4.6 exceptions ↔ `exception` package + `DeclineReason`
- §5 starter ↔ properties/autoconfig/controller
- §8 quirks table ↔ each quirk has either code or a test proving absorption
- §7 docs ↔ README.md + README.uz.md + MEDIUM_POST.md present

- [ ] **Step 2: Full build from clean**

Run: `mvn -q clean install`
Expected: BUILD SUCCESS

- [ ] **Step 3: Smoke-check the published artifact names**

Run: `ls ~/.m2/repository/io/github/davlatov284/octo-core/0.1.0/ ~/.m2/repository/io/github/davlatov284/octo-spring-boot-starter/0.1.0/`
Expected: jars + poms present

- [ ] **Step 4: Final commit + tag**

```bash
git add -A && git commit -m "chore: v0.1.0 release readiness" --allow-empty
git tag v0.1.0
```

---

## Post-plan notes for the executor

- **Publishing to Maven Central** is NOT part of this plan (needs the user's GPG key + Sonatype token): `mvn clean deploy -P release` when the user is ready. The parent pom is already configured.
- **Known doc ambiguities** are encoded as code comments + README FAQ (sha1 formula, hold expiry, exp format). Do not "fix" them silently; they're deliberate.
- **No Lombok anywhere** — plain Java, records where possible.
- WireMock must be the `org.wiremock:wiremock-jetty12` artifact (Boot 3.4 BOM pins Jetty 12; the default `wiremock` artifact requires Jetty 11 and fails with "no suitable HttpServerFactory"). Applied in Task 6.

## Deviation log (review-driven changes that supersede the verbatim blocks above)

1. **Transport envelope classification (Task 6 review, commit 60a9c8d):** `checkEnvelope` is HTTP-status-aware. Only a body with NUMERIC `error` counts as an OCTO envelope. Genuine non-zero error envelope → OctoApiException regardless of HTTP status. Foreign JSON / non-JSON / success-envelope-on-failure-status → classified by status: 5xx/429 → OctoNetworkException (transient; verify state before retry), other non-2xx (and 2xx-foreign-JSON) → OctoApiException(-1). Client uses `Redirect.NEVER`. Transport test = 18 tests.
2. **OctoJson numeric helpers (same commit):** decimal/longValue/intValue tolerate string-encoded numbers; unparseable text → null (never fabricate 0).
3. **PaymentStatus (Task 3 review, commit 5e5284b):** FAILED + PENDING constants added (set_accept/two-stage docs); blocks above already updated.
4. **CardExpiry (Task 4 review, commit 09f9506):** Locale.ROOT serialization; blocks updated.
5. **BasketItem (Task 5 review, commit fee6641):** count>0, price>=0 guards; blocks updated.
13. **Starter test topology (Task 18 follow-up):** TestApplication moved to io.github.davlatov284.octo.spring.app — in the plan's layout @SpringBootApplication component-scanned the @RestController directly, silently bypassing the octo.webhook.enabled @ConditionalOnProperty gate (the new OctoWebhookDisabledTest caught 501-instead-of-404). Real user apps never scan the starter package; tests now mirror that. Starter = 12 tests.
12. **Webhook processor security (Task 16 review, commit c6f8efd):** constructor WARN when notificationKey blank AND verifyStatusOnNotification off (status callbacks then unauthenticated — forge-succeeded risk documented in class+builder javadocs); token-injection caveat promoted to PUBLIC onCardBound/CardBoundEvent javadoc (cross-check shopTransactionId vs own pending binds); constant-time compares (MessageDigest.isEqual) for capture-secret echo AND SignatureVerifier; emptyBodyIs400 test. ProcessorTest = 13 tests.
11. **Webhook parser (Task 13 review, commit 7b254b5):** TokenCallback.toString() overridden — masks PAN first6******last4, redacts expiry/cardHolderName (OCTO token callback carries FULL PAN; record auto-toString = PCI log leak). Javadoc corrected: token callbacks arrive on bind_notify_url, not notify_url (library defaults both to one endpoint). NotificationParserTest = 6 tests. CARRY-FORWARD for Task 16: token callbacks are UNAUTHENTICATED by OCTO design — processor must treat them accordingly; Task 18: body-size limits are the web layer's job.
10. **Tokenization (Task 11 review, commit 46f1a6c):** BindCardRequest mints shop_transaction_id at build() (crash-safe recovery, mirrors 6b); bind() enforces return_url (spec-required, mirrors 6c); guards on bind/confirmBindOtp/blockToken; cvc2 deliberately OMITTED for bind when absent (§2.10 optional) — diverges from payWithCard's always-send, pinned by test bindOmitsCvc2WhenAbsent. CardsApiTokenizationTest = 10 tests.
9. **CardsApi pay/OTP (Task 10 review, commit f92cff0):** input guards on all 5 methods (requireNonBlank parity with PaymentsApi); cvc2 ALWAYS sent ("" when absent — OCTO examples always include it); PaymentConfirmation.id is nullable Long (no -1 sentinel feeding confirmOtp). CardsApiPayTest = 11 tests.
8. **OctoClient (Task 9 review, commit 6d3b305):** OctoConfig.toString() overridden — redacts secret/notificationKey (record default printed credentials → log-leak risk). Builder validation hardened: shopId>0, baseUrl non-blank http(s), timeouts positive non-null — all OctoValidationException. OctoClientTest = 7 tests.
7. **Payment lifecycle (Task 8 review, commit 1423c3f):** RefundResult gains `shopRefundId` as first component — `fromJson(JsonNode, String shopRefundId)` echoes the idempotency key sent (OCTO doesn't return it; minted-then-lost key = double-refund risk). Money-op pre-flight guards: capture requires positive finalAmount (spec REQUIRED), partial cancel positive, refund positive amount, blank-identifier rejection via requireNonBlank. PaymentsApiLifecycleTest = 9 tests.
6. **Payment creation (Task 7 review, commit 6f4848f):** (a) OctoJson.MAPPER enables StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN and transport serializes via new `OctoJson.write(JsonNode)` — `ObjectNode.toString()` ignores mapper features, so amounts like 1e7 would hit the wire as `1.0E+7`; (b) shop_transaction_id auto-UUID minted in CreatePaymentRequest.build() (readable BEFORE send → crash-safe status() recovery), not in create(); (c) notify_url required: create() throws OctoValidationException when neither request nor defaultNotifyUrl set (OCTO spec marks it required). Tests updated accordingly (PaymentsApiCreateTest 7 tests).
- `NotificationParserTest`'s fixtures are reused by `OctoWebhookProcessorTest` — keep them package-visible `static final`.

