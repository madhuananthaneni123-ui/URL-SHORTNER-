package com.urlshortener.service;

import com.urlshortener.exception.InvalidUrlException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class UrlValidationServiceTest {

    private final UrlValidationService service = new UrlValidationService();

    @Test
    void acceptsValidHttpAndHttpsUrls() {
        assertEquals("https://example.com/path?a=1", service.validateAndNormalize("  https://example.com/path?a=1  "));
        assertEquals("http://sub.domain.org/test", service.validateAndNormalize("http://sub.domain.org/test"));
    }

    @Test
    void rejectsDangerousOrInvalidSchemes() {
        assertThrows(InvalidUrlException.class, () -> service.validateAndNormalize("javascript:alert(1)"));
        assertThrows(InvalidUrlException.class, () -> service.validateAndNormalize("ftp://example.com/file"));
        assertThrows(InvalidUrlException.class, () -> service.validateAndNormalize("example.com"));
        assertThrows(InvalidUrlException.class, () -> service.validateAndNormalize("   "));
        assertThrows(InvalidUrlException.class, () -> service.validateAndNormalize("https://"));
    }
}
