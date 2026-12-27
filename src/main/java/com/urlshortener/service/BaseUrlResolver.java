package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Resolves the public base URL for generated short links and QR codes.
 * Uses {@code app.base-url} when explicitly configured; otherwise derives
 * the origin (scheme + host + port) from the incoming HTTP request,
 * honoring standard reverse-proxy headers (X-Forwarded-Proto, X-Forwarded-Host).
 */
@Component
public class BaseUrlResolver {

    private final AppProperties appProperties;

    public BaseUrlResolver(AppProperties appProperties) {
        this.appProperties = appProperties;
    }

    public String resolveBaseUrl(HttpServletRequest request) {
        String configured = appProperties.getBaseUrl();
        if (configured != null && !configured.isBlank()) {
            return stripTrailingSlash(configured.trim());
        }
        if (request == null) {
            return "http://localhost:8089";
        }

        String scheme = firstHeaderToken(request.getHeader("X-Forwarded-Proto"));
        if (scheme == null) {
            scheme = request.getScheme();
        }
        scheme = scheme.toLowerCase(Locale.ROOT);

        String forwardedHost = firstHeaderToken(request.getHeader("X-Forwarded-Host"));
        if (forwardedHost != null) {
            return scheme + "://" + forwardedHost;
        }

        String serverName = request.getServerName();
        int port = request.getServerPort();
        boolean isDefaultPort = ("http".equals(scheme) && port == 80)
                || ("https".equals(scheme) && port == 443);

        if (isDefaultPort || port <= 0) {
            return scheme + "://" + serverName;
        }
        return scheme + "://" + serverName + ":" + port;
    }

    public String buildShortUrl(String shortCode, HttpServletRequest request) {
        return resolveBaseUrl(request) + "/" + shortCode;
    }

    public String buildShortUrl(String shortCode) {
        String configured = appProperties.getBaseUrl();
        String base = (configured != null && !configured.isBlank())
                ? stripTrailingSlash(configured.trim())
                : "http://localhost:8089";
        return base + "/" + shortCode;
    }

    private String firstHeaderToken(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return null;
        }
        String first = headerValue.split(",")[0].trim();
        return first.isEmpty() ? null : first;
    }

    private String stripTrailingSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
