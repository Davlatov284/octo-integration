package io.github.davlatov284.octo.internal;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.StreamWriteFeature;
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
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false)
            .enable(StreamWriteFeature.WRITE_BIGDECIMAL_AS_PLAIN.mappedFeature());

    private OctoJson() {
    }

    public static ObjectNode newObject() {
        return MAPPER.createObjectNode();
    }

    /**
     * Serialize a node using the configured {@link #MAPPER}. Unlike
     * {@code node.toString()} (which uses Jackson's internal default mapper),
     * this honours {@code WRITE_BIGDECIMAL_AS_PLAIN}, so BigDecimal amounts go
     * on the wire as plain decimals (e.g. {@code 10000000}) rather than
     * scientific notation ({@code 1.0E+7}).
     */
    public static String write(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(node);
        } catch (JsonProcessingException e) {
            throw new OctoValidationException("Failed to serialize request body: " + e.getMessage(), e);
        }
    }

    public static JsonNode read(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            throw new OctoValidationException("Malformed JSON: " + e.getMessage(), e);
        }
    }

    /** Field as text, or null when missing/null. */
    public static String text(JsonNode node, String field) {
        JsonNode v = node.path(field);
        return v.isMissingNode() || v.isNull() ? null : v.asText();
    }

    /** Field as BigDecimal; tolerates string-encoded numbers; null when missing/null/unparseable. */
    public static BigDecimal decimal(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (v.isNumber()) {
            return v.decimalValue();
        }
        if (v.isTextual()) {
            try {
                return new BigDecimal(v.asText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** Field as Long; tolerates string-encoded numbers ("819"); null when missing/null/unparseable. */
    public static Long longValue(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (v.isNumber()) {
            return v.asLong();
        }
        if (v.isTextual()) {
            try {
                return Long.parseLong(v.asText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    /** Field as Integer; tolerates string-encoded numbers; null when missing/null/unparseable. */
    public static Integer intValue(JsonNode node, String field) {
        JsonNode v = node.path(field);
        if (v.isNumber()) {
            return v.asInt();
        }
        if (v.isTextual()) {
            try {
                return Integer.parseInt(v.asText().trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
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
