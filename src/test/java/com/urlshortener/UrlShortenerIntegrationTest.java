package com.urlshortener;

import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.dto.RegisterRequest;
import com.urlshortener.dto.UpdateUrlRequest;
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
    void endToEndRegisterCreateEditTrackExportAndAnalyticsFlow() {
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

        UpdateUrlRequest edit = new UpdateUrlRequest();
        edit.setOriginalUrl("https://en.wikipedia.org/wiki/URL_shortening");
        edit.setTitle("Wikipedia URL Shortening");
        edit.setNewPassword("linkpass");
        ShortUrl updated = shortUrlService.updateOwnedUrl(created.getId(), edit, user);
        assertEquals("Wikipedia URL Shortening", updated.getTitle());
        assertTrue(updated.isPasswordProtected());
        assertTrue(shortUrlService.verifyPassword(updated, "linkpass"));

        MockHttpServletRequest clickRequest = new MockHttpServletRequest();
        clickRequest.setRemoteAddr("127.0.0.1");
        clickRequest.setScheme("http");
        clickRequest.setServerName("192.168.10.35");
        clickRequest.setServerPort(8089);
        clickRequest.addHeader("User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0.0.0 Safari/537.36");
        clickRequest.addHeader("Referer", "https://www.news.ycombinator.com/item?id=123");

        analyticsService.recordClick(updated, clickRequest);

        var analytics = analyticsService.getAnalytics(updated, 7, clickRequest);
        assertEquals(7, analytics.clicksByDate().labels().size());
        assertEquals(1, analytics.clicksLast7Days());
        assertEquals("Healthy", analytics.healthStatus());
        assertEquals(1, analytics.topReferrers().labels().size());
        assertEquals("news.ycombinator.com", analytics.topReferrers().labels().get(0));
        assertEquals(1, analytics.recentClicks().size());
        assertEquals("Desktop", analytics.recentClicks().get(0).deviceType());
        assertEquals("Local", analytics.recentClicks().get(0).country());

        String csv = analyticsService.exportClicksCsv(updated);
        assertTrue(csv.startsWith("Clicked At (UTC),Country,Device,Browser,OS,Referrer\n"));
        assertTrue(csv.contains("\"Desktop\""));
        assertTrue(csv.contains("news.ycombinator.com"));
    }
}
