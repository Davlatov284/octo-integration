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
                .followRedirects(HttpClient.Redirect.NEVER)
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
                .POST(HttpRequest.BodyPublishers.ofString(OctoJson.write(body)))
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
        int status = response.statusCode();
        JsonNode root = null;
        try {
            root = OctoJson.read(response.body());
        } catch (RuntimeException ignored) {
            // not JSON — classified by HTTP status below
        }
        JsonNode errorNode = root == null ? null : root.get("error");
        boolean octoEnvelope = errorNode != null && errorNode.isNumber();
        if (octoEnvelope && errorNode.asInt() != 0) {
            // genuine OCTO error envelope is definitive regardless of HTTP status
            String message = OctoJson.text(root, "errMessage");
            if (message == null) {
                message = OctoJson.text(root, "errorMessage"); // deprecated duplicate
            }
            log.debug("OCTO API {} answered error {}: {}", path, errorNode.asInt(), message);
            throw new OctoApiException(errorNode.asInt(), message,
                    root.path("apiMessageForDevelopers").asText(""),
                    OctoJson.text(root, "errDescription"));
        }
        if (octoEnvelope && status / 100 == 2) {
            return root;
        }
        // No genuine OCTO envelope (or success envelope on a failure status): classify by HTTP status.
        String summary = "HTTP " + status + " from " + path + ": " + abbreviate(response.body());
        if (status / 100 == 5 || status == 429 || status == 408) {
            // transient upstream failure — request may or may not have reached OCTO; caller must
            // verify state (payments().status(...)) before retrying
            throw new OctoNetworkException(summary, null);
        }
        throw new OctoApiException(-1, summary, "");
    }

    private static String abbreviate(String body) {
        if (body == null) {
            return "";
        }
        return body.length() <= 200 ? body : body.substring(0, 200) + "…";
    }
}
