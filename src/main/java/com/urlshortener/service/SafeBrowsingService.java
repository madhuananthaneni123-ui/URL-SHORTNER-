package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import com.urlshortener.exception.UnsafeUrlException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Checks target URLs against the Google Safe Browsing Lookup API v4.
 * Note: Google Safe Browsing API is intended for non-commercial use.
 */
@Service
public class SafeBrowsingService {

    private static final Logger log = LoggerFactory.getLogger(SafeBrowsingService.class);
    private static final String SAFE_BROWSING_ENDPOINT =
            "https://safebrowsing.googleapis.com/v4/threatMatches:find?key=";

    private final AppProperties appProperties;
    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;

    public SafeBrowsingService(AppProperties appProperties, HttpClient httpClient) {
        this.appProperties = appProperties;
        this.httpClient = httpClient;
        this.objectMapper = JsonMapper.builder().build();
    }

    public boolean isConfigured() {
        AppProperties.SafeBrowsing config = appProperties.getSafeBrowsing();
        return config.isEnabled() && config.getApiKey() != null && !config.getApiKey().isBlank();
    }

    public void assertUrlIsSafe(String url) {
        AppProperties.SafeBrowsing config = appProperties.getSafeBrowsing();
        if (!config.isEnabled()) {
            return;
        }

        String apiKey = config.getApiKey();
        if (apiKey == null || apiKey.isBlank()) {
            log.debug("Google Safe Browsing API key is not configured; skipping link safety check for {}", url);
            return;
        }

        try {
            Map<String, Object> payload = Map.of(
                    "client", Map.of(
                            "clientId", "url-shortener-spring-boot",
                            "clientVersion", "1.0.0"
                    ),
                    "threatInfo", Map.of(
                            "threatTypes", List.of(
                                    "MALWARE",
                                    "SOCIAL_ENGINEERING",
                                    "UNWANTED_SOFTWARE",
                                    "POTENTIALLY_HARMFUL_APPLICATION"
                            ),
                            "platformTypes", List.of("ANY_PLATFORM"),
                            "threatEntryTypes", List.of("URL"),
                            "threatEntries", List.of(Map.of("url", url))
                    )
            );

            String requestBody = objectMapper.writeValueAsString(payload);
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(SAFE_BROWSING_ENDPOINT + apiKey.trim()))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(5))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                handleCheckFailure("Google Safe Browsing returned HTTP " + response.statusCode(), null);
                return;
            }

            JsonNode root = objectMapper.readTree(response.body());
            JsonNode matches = root.get("matches");
            if (matches != null && matches.isArray() && !matches.isEmpty()) {
                String threatType = matches.get(0).path("threatType").asString("UNSAFE_CONTENT");
                throw new UnsafeUrlException(
                        "This URL was flagged as unsafe by Google Safe Browsing (" + threatType + ") and cannot be shortened."
                );
            }
        } catch (UnsafeUrlException ex) {
            throw ex;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            handleCheckFailure("Google Safe Browsing request was interrupted.", ex);
        } catch (IOException | RuntimeException ex) {
            handleCheckFailure("Unable to verify URL with Google Safe Browsing: " + ex.getMessage(), ex);
        }
    }

    private void handleCheckFailure(String message, Exception ex) {
        if (appProperties.getSafeBrowsing().isFailClosed()) {
            throw new UnsafeUrlException("Could not verify link safety right now. Please try again later.");
        }
        if (ex != null) {
            log.warn("{} (continuing because fail-closed is disabled)", message, ex);
        } else {
            log.warn("{} (continuing because fail-closed is disabled)", message);
        }
    }
}
