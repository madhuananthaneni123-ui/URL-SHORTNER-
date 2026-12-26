package com.urlshortener.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserAgentServiceTest {

    private final UserAgentService service = new UserAgentService();

    @Test
    void parsesDesktopMobileTabletAndUnknown() {
        var desktop = service.parse("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36");
        assertEquals("Desktop", desktop.deviceType());
        assertEquals("Chrome", desktop.browser());

        var mobile = service.parse("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 Mobile/15E148 Safari/604.1");
        assertEquals("Mobile", mobile.deviceType());

        var tablet = service.parse("Mozilla/5.0 (iPad; CPU OS 16_0 like Mac OS X) AppleWebKit/605.1.15 Safari/604.1");
        assertEquals("Tablet", tablet.deviceType());

        var bot = service.parse("Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)");
        assertEquals("Bot", bot.deviceType());

        var unknown = service.parse(null);
        assertEquals("Unknown", unknown.deviceType());
    }
}
