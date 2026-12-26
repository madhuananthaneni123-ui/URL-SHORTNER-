package com.urlshortener;

import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.dto.RegisterRequest;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.entity.User;
import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.ShortUrlService;
import com.urlshortener.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@TestPropertySource(locations = "classpath:application-test.properties")
@Transactional
class UrlShortenerIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private ShortUrlService shortUrlService;

    @Autowired
    private AnalyticsService analyticsService;

    @Test
    void endToEndRegisterCreateTrackAndAnalyticsFlow() {
        RegisterRequest reg = new RegisterRequest();
        reg.setUsername("tester");
        reg.setEmail("tester@example.com");
        reg.setPassword("password123");
        reg.setConfirmPassword("password123");
        User user = userService.register(reg);
        assertNotNull(user.getId());

        CreateUrlRequest create = new CreateUrlRequest();
        create.setOriginalUrl("https://www.wikipedia.org");
        create.setTitle("Wikipedia");
        ShortUrl created = shortUrlService.createShortUrl(create, user);
        assertNotNull(created.getShortCode());
        assertFalse(created.getShortCode().startsWith("tmp_"));
        assertFalse(created.isCustomAlias());

        MockHttpServletRequest clickRequest = new MockHttpServletRequest();
        clickRequest.setRemoteAddr("127.0.0.1");
        clickRequest.addHeader("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36");
        clickRequest.addHeader("Referer", "https://news.ycombinator.com");

        analyticsService.recordClick(created, clickRequest);

        var analytics = analyticsService.getAnalytics(created, 7);
        assertEquals(7, analytics.clicksByDate().labels().size());
        assertEquals(1, analytics.recentClicks().size());
        assertEquals("Desktop", analytics.recentClicks().get(0).deviceType());
        assertEquals("Local", analytics.recentClicks().get(0).country());
    }
}
