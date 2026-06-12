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
