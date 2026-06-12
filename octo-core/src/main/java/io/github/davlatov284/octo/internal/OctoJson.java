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
