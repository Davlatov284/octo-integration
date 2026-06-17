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

    /** Identity document type. */
    public DocType docType() {
        return docType;
    }

    /** Document series and number. */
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
