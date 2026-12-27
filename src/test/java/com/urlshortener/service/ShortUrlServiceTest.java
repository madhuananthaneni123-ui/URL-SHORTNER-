package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.dto.UpdateUrlRequest;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.entity.User;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.ShortUrlExpiredException;
import com.urlshortener.repository.ShortUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ShortUrlServiceTest {

    @Mock
    private ShortUrlRepository shortUrlRepository;

    @Mock
    private SafeBrowsingService safeBrowsingService;

    private ShortUrlService service;
    private PasswordEncoder passwordEncoder;
    private Clock fixedClock;
    private User owner;

    @BeforeEach
    void setUp() {
        passwordEncoder = new BCryptPasswordEncoder();
        fixedClock = Clock.fixed(Instant.parse("2026-12-26T10:00:00Z"), ZoneOffset.UTC);
        AppProperties props = new AppProperties();
        props.setBaseUrl("http://localhost:8089");
        service = new ShortUrlService(
                shortUrlRepository,
                new Base62Encoder(),
                new UrlValidationService(),
                safeBrowsingService,
                passwordEncoder,
                new BaseUrlResolver(props),
                fixedClock
        );
        owner = new User("alice", "alice@example.com", "hashed");
        owner.setId(1L);
    }

    @Test
    void createsCustomAliasWithBcryptPasswordHash() {
        CreateUrlRequest request = new CreateUrlRequest();
        request.setOriginalUrl("https://spring.io/projects/spring-boot");
        request.setCustomAlias("spring-boot");
        request.setPassword("secret123");
        request.setExpiresAt(LocalDateTime.of(2027, 1, 1, 12, 0));

        when(shortUrlRepository.existsByShortCode("spring-boot")).thenReturn(false);
        when(shortUrlRepository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        ShortUrl result = service.createShortUrl(request, owner);

        assertEquals("spring-boot", result.getShortCode());
        assertTrue(result.isCustomAlias());
        assertTrue(result.isPasswordProtected());
        assertNotEquals("secret123", result.getPasswordHash());
        assertTrue(service.verifyPassword(result, "secret123"));
        assertFalse(service.verifyPassword(result, "wrong"));
        verify(safeBrowsingService).assertUrlIsSafe("https://spring.io/projects/spring-boot");
    }

    @Test
    void updatesDestinationTitleExpiryAndPassword() {
        ShortUrl existing = new ShortUrl();
        existing.setId(10L);
        existing.setShortCode("my-link");
        existing.setOriginalUrl("https://old.example.com");
        existing.setOwner(owner);
        existing.setPasswordHash(passwordEncoder.encode("oldpass"));
        existing.setExpiresAt(LocalDateTime.of(2027, 1, 10, 0, 0));

        when(shortUrlRepository.findByIdAndOwner(10L, owner)).thenReturn(Optional.of(existing));
        when(shortUrlRepository.save(any(ShortUrl.class))).thenAnswer(inv -> inv.getArgument(0));

        UpdateUrlRequest update = new UpdateUrlRequest();
        update.setOriginalUrl("https://new.example.com/page");
        update.setTitle("Updated Title");
        update.setClearExpiry(true);
        update.setRemovePassword(true);

        ShortUrl result = service.updateOwnedUrl(10L, update, owner);

        assertEquals("https://new.example.com/page", result.getOriginalUrl());
        assertEquals("Updated Title", result.getTitle());
        assertNull(result.getExpiresAt());
        assertFalse(result.isPasswordProtected());
        verify(safeBrowsingService).assertUrlIsSafe("https://new.example.com/page");
    }

    @Test
    void filtersBySearchQueryAndStatusWithPagination() {
        ShortUrl active = new ShortUrl();
        active.setShortCode("alpha");
        active.setTitle("Spring Docs");
        active.setOriginalUrl("https://spring.io");

        ShortUrl expired = new ShortUrl();
        expired.setShortCode("beta");
        expired.setTitle("Old Promo");
        expired.setOriginalUrl("https://promo.example.com");
        expired.setExpiresAt(LocalDateTime.of(2026, 12, 20, 0, 0));

        ShortUrl locked = new ShortUrl();
        locked.setShortCode("gamma");
        locked.setTitle("Secret Deck");
        locked.setOriginalUrl("https://docs.example.com/deck");
        locked.setPasswordHash("hashed");
        locked.setCustomAlias(true);

        List<ShortUrl> all = List.of(active, expired, locked);

        Page<ShortUrl> byQuery = service.filterUserUrls(all, "spring", "all", 0, 10);
        assertEquals(1, byQuery.getTotalElements());
        assertEquals("alpha", byQuery.getContent().get(0).getShortCode());

        Page<ShortUrl> expiredOnly = service.filterUserUrls(all, "", "expired", 0, 10);
        assertEquals(1, expiredOnly.getTotalElements());
        assertEquals("beta", expiredOnly.getContent().get(0).getShortCode());

        Page<ShortUrl> lockedOnly = service.filterUserUrls(all, "", "locked", 0, 10);
        assertEquals(1, lockedOnly.getTotalElements());
        assertEquals("gamma", lockedOnly.getContent().get(0).getShortCode());
    }

    @Test
    void rejectsReservedAndDuplicateAliases() {
        CreateUrlRequest reserved = new CreateUrlRequest();
        reserved.setOriginalUrl("https://example.com");
        reserved.setCustomAlias("dashboard");
        assertThrows(AliasAlreadyExistsException.class, () -> service.createShortUrl(reserved, owner));

        CreateUrlRequest duplicate = new CreateUrlRequest();
        duplicate.setOriginalUrl("https://example.com");
        duplicate.setCustomAlias("taken-alias");
        when(shortUrlRepository.existsByShortCode("taken-alias")).thenReturn(true);
        assertThrows(AliasAlreadyExistsException.class, () -> service.createShortUrl(duplicate, owner));
    }

    @Test
    void rejectsPastExpiryDate() {
        CreateUrlRequest request = new CreateUrlRequest();
        request.setOriginalUrl("https://example.com");
        request.setExpiresAt(LocalDateTime.of(2026, 12, 25, 10, 0));

        assertThrows(InvalidUrlException.class, () -> service.createShortUrl(request, owner));
    }

    @Test
    void resolveActiveUrlThrowsWhenExpired() {
        ShortUrl expired = new ShortUrl();
        expired.setShortCode("old1");
        expired.setExpiresAt(LocalDateTime.of(2026, 12, 26, 9, 59));
        when(shortUrlRepository.findByShortCode("old1")).thenReturn(Optional.of(expired));

        assertThrows(ShortUrlExpiredException.class, () -> service.resolveActiveUrl("old1"));
    }
}
