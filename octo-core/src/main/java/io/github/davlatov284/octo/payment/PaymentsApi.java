package io.github.davlatov284.octo.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.davlatov284.octo.exception.OctoValidationException;
import io.github.davlatov284.octo.internal.OctoConfig;
import io.github.davlatov284.octo.internal.OctoHttpTransport;
import io.github.davlatov284.octo.model.BasketItem;
import io.github.davlatov284.octo.model.PaymentMethod;

import java.math.BigDecimal;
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
        b.put("shop_transaction_id", r.shopTransactionId());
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
        String notifyUrl = r.notifyUrl() != null ? r.notifyUrl() : config.defaultNotifyUrl();
        if (notifyUrl == null || notifyUrl.isBlank()) {
            throw new OctoValidationException(
                    "notify_url is required by OCTO: set CreatePaymentRequest.notifyUrl(...) or OctoClient defaultNotifyUrl(...)");
        }
        b.put("notify_url", notifyUrl);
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

    /**
     * Checks the current status of a transaction by your shop_transaction_id.
     * (OCTO has no dedicated endpoint — a 3-field prepare_payment call returns
     * the existing transaction instead of creating one.) Safe to retry.
     */
    public PaymentStatusInfo status(String shopTransactionId) {
        requireNonBlank(shopTransactionId, "shopTransactionId");
        ObjectNode b = io.github.davlatov284.octo.internal.OctoJson.newObject();
        b.put("shop_transaction_id", shopTransactionId);
        JsonNode data = transport.postData("/prepare_payment", b, true);
        return PaymentStatusInfo.fromJson(data);
    }

    /**
     * Captures a held two-stage payment. {@code finalAmount} may be less than
     * the held amount — OCTO automatically refunds the difference.
     *
     * @throws io.github.davlatov284.octo.exception.OctoValidationException when finalAmount is null or not positive (OCTO requires final_amount for capture)
     */
    public CaptureResult capture(String paymentUuid, BigDecimal finalAmount) {
        if (finalAmount == null || finalAmount.signum() <= 0) {
            throw new OctoValidationException("capture: finalAmount is required by OCTO and must be positive");
        }
        return setAccept(paymentUuid, "capture", finalAmount);
    }

    /** Cancels a held two-stage payment in full (releases the hold). */
    public CaptureResult cancel(String paymentUuid) {
        return setAccept(paymentUuid, "cancel", null);
    }

    /** Partially cancels a held two-stage payment ({@code finalAmount} = amount to keep). */
    public CaptureResult cancel(String paymentUuid, BigDecimal finalAmount) {
        if (finalAmount == null || finalAmount.signum() <= 0) {
            throw new OctoValidationException("cancel: partial finalAmount must be positive");
        }
        return setAccept(paymentUuid, "cancel", finalAmount);
    }

    private CaptureResult setAccept(String paymentUuid, String acceptStatus, BigDecimal finalAmount) {
        requireNonBlank(paymentUuid, "paymentUuid");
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
        requireNonBlank(paymentUuid, "paymentUuid");
        requireNonBlank(shopRefundId, "shopRefundId");
        if (amount == null || amount.signum() <= 0) {
            throw new OctoValidationException("refund: amount must be positive");
        }
        ObjectNode b = io.github.davlatov284.octo.internal.OctoJson.newObject();
        b.put("shop_refund_id", shopRefundId);
        b.put("octo_payment_UUID", paymentUuid);
        b.put("amount", amount);
        JsonNode data = transport.postData("/refund", b, true);
        return RefundResult.fromJson(data, shopRefundId);
    }

    private static void requireNonBlank(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new OctoValidationException(name + " must not be blank");
        }
    }

    private static void putFirstNonNull(ObjectNode node, String field, String preferred, String fallback) {
        String value = preferred != null ? preferred : fallback;
        if (value != null) {
            node.put(field, value);
        }
    }
}
