package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BaseUrlResolverTest {

    @Test
    void usesConfiguredBaseUrlWhenProvided() {
        AppProperties props = new AppProperties();
        props.setBaseUrl("https://links.example.com/");
        BaseUrlResolver resolver = new BaseUrlResolver(props);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme("http");
        req.setServerName("192.168.10.35");
        req.setServerPort(8089);

        assertEquals("https://links.example.com", resolver.resolveBaseUrl(req));
        assertEquals("https://links.example.com/abc", resolver.buildShortUrl("abc", req));
    }

    @Test
    void autoDetectsLanHostAndPortWhenUnconfigured() {
        AppProperties props = new AppProperties();
        props.setBaseUrl("");
        BaseUrlResolver resolver = new BaseUrlResolver(props);

        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setScheme("http");
        req.setServerName("192.168.10.35");
        req.setServerPort(8089);

        assertEquals("http://192.168.10.35:8089", resolver.resolveBaseUrl(req));
        assertEquals("http://192.168.10.35:8089/xyz", resolver.buildShortUrl("xyz", req));
    }

    @Test
    void honorsReverseProxyForwardedHeadersAndDefaultPorts() {
        AppProperties props = new AppProperties();
        props.setBaseUrl("");
        BaseUrlResolver resolver = new BaseUrlResolver(props);

        MockHttpServletRequest proxied = new MockHttpServletRequest();
        proxied.addHeader("X-Forwarded-Proto", "https");
        proxied.addHeader("X-Forwarded-Host", "short.mycompany.com");
        assertEquals("https://short.mycompany.com", resolver.resolveBaseUrl(proxied));

        MockHttpServletRequest defaultHttps = new MockHttpServletRequest();
        defaultHttps.setScheme("https");
        defaultHttps.setServerName("example.org");
        defaultHttps.setServerPort(443);
        assertEquals("https://example.org", resolver.resolveBaseUrl(defaultHttps));
    }
}
