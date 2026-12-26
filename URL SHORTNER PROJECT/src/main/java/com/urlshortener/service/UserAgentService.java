package com.urlshortener.service;

import org.springframework.stereotype.Service;
import ua_parser.Client;
import ua_parser.Parser;

import java.util.Locale;

@Service
public class UserAgentService {

    private final Parser parser = new Parser();

    public ParsedUserAgent parse(String userAgentHeader) {
        if (userAgentHeader == null || userAgentHeader.isBlank()) {
            return new ParsedUserAgent("Unknown", "Unknown", "Unknown");
        }

        String lower = userAgentHeader.toLowerCase(Locale.ROOT);
        Client client = parser.parse(userAgentHeader);

        String browser = client.userAgent != null && client.userAgent.family != null
                ? client.userAgent.family : "Unknown";
        String os = client.os != null && client.os.family != null
                ? client.os.family : "Unknown";
        String deviceFamily = client.device != null && client.device.family != null
                ? client.device.family : "Other";

        String deviceType = classifyDevice(lower, deviceFamily, browser);
        return new ParsedUserAgent(deviceType, truncate(browser, 80), truncate(os, 80));
    }

    private String classifyDevice(String lowerUa, String deviceFamily, String browser) {
        String lowerFamily = deviceFamily.toLowerCase(Locale.ROOT);
        String lowerBrowser = browser.toLowerCase(Locale.ROOT);

        if (lowerFamily.contains("spider") || lowerUa.contains("bot") || lowerUa.contains("crawler")
                || lowerUa.contains("spider") || lowerBrowser.contains("bot")) {
            return "Bot";
        }
        if (lowerUa.contains("ipad") || lowerUa.contains("tablet") || lowerFamily.contains("tablet")
                || lowerFamily.contains("ipad") || lowerFamily.contains("kindle")) {
            return "Tablet";
        }
        if (lowerUa.contains("mobile") || lowerUa.contains("iphone") || lowerUa.contains("android")
                || lowerFamily.contains("iphone") || lowerFamily.contains("smartphone")) {
            return "Mobile";
        }
        return "Desktop";
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return "Unknown";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    public record ParsedUserAgent(String deviceType, String browser, String os) {
    }
}
