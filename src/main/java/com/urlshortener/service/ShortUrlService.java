package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.entity.User;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.ShortUrlExpiredException;
import com.urlshortener.exception.ShortUrlNotFoundException;
import com.urlshortener.repository.ShortUrlRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class ShortUrlService {

    private static final Set<String> RESERVED_ALIASES = Set.of(
            "login", "logout", "register", "signup", "signin", "dashboard",
            "links", "api", "qr", "error", "css", "js", "images", "img",
            "static", "assets", "admin", "health", "actuator", "favicon.ico"
    );

    private final ShortUrlRepository shortUrlRepository;
    private final Base62Encoder base62Encoder;
    private final UrlValidationService urlValidationService;
    private final SafeBrowsingService safeBrowsingService;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties appProperties;
    private final Clock clock;

    public ShortUrlService(ShortUrlRepository shortUrlRepository,
                           Base62Encoder base62Encoder,
                           UrlValidationService urlValidationService,
                           SafeBrowsingService safeBrowsingService,
                           PasswordEncoder passwordEncoder,
                           AppProperties appProperties,
                           Clock clock) {
        this.shortUrlRepository = shortUrlRepository;
        this.base62Encoder = base62Encoder;
        this.urlValidationService = urlValidationService;
        this.safeBrowsingService = safeBrowsingService;
        this.passwordEncoder = passwordEncoder;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    @Transactional
    public ShortUrl createShortUrl(CreateUrlRequest request, User owner) {
        String normalizedUrl = urlValidationService.validateAndNormalize(request.getOriginalUrl());
        safeBrowsingService.assertUrlIsSafe(normalizedUrl);

        LocalDateTime now = LocalDateTime.now(clock);
        if (request.getExpiresAt() != null && !request.getExpiresAt().isAfter(now)) {
            throw new InvalidUrlException("Expiry date must be in the future.");
        }

        ShortUrl entity = new ShortUrl();
        entity.setOriginalUrl(normalizedUrl);
        entity.setOwner(owner);
        entity.setTitle(trimToNull(request.getTitle()));
        entity.setExpiresAt(request.getExpiresAt());

        String rawPassword = request.getPassword();
        if (rawPassword != null && !rawPassword.isBlank()) {
            entity.setPasswordHash(passwordEncoder.encode(rawPassword));
        }

        String alias = trimToNull(request.getCustomAlias());
        if (alias != null) {
            if (isReserved(alias) || shortUrlRepository.existsByShortCode(alias)) {
                throw new AliasAlreadyExistsException(alias);
            }
            entity.setShortCode(alias);
            entity.setCustomAlias(true);
            return shortUrlRepository.save(entity);
        }

        // Save with a temporary unique placeholder to obtain the auto-incremented ID for Base62 encoding.
        entity.setShortCode("tmp_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20));
        entity.setCustomAlias(false);
        ShortUrl saved = shortUrlRepository.saveAndFlush(entity);

        long candidateSeed = saved.getId();
        String generated = base62Encoder.encodeFromId(candidateSeed);
        while (isReserved(generated) || shortUrlRepository.existsByShortCode(generated)) {
            candidateSeed++;
            generated = base62Encoder.encodeFromId(candidateSeed);
        }
        saved.setShortCode(generated);
        return shortUrlRepository.save(saved);
    }

    @Transactional(readOnly = true)
    public List<ShortUrl> getUserUrls(User owner) {
        return shortUrlRepository.findAllByOwnerOrderByCreatedAtDesc(owner);
    }

    @Transactional(readOnly = true)
    public ShortUrl getOwnedByShortCode(String shortCode, User owner) {
        return shortUrlRepository.findByShortCodeAndOwner(shortCode, owner)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
    }

    @Transactional
    public void deleteOwnedUrl(Long id, User owner) {
        ShortUrl shortUrl = shortUrlRepository.findByIdAndOwner(id, owner)
                .orElseThrow(() -> new ShortUrlNotFoundException(String.valueOf(id)));
        shortUrlRepository.delete(shortUrl);
    }

    @Transactional(readOnly = true)
    public ShortUrl resolveActiveUrl(String shortCode) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        if (shortUrl.isExpired(LocalDateTime.now(clock))) {
            throw new ShortUrlExpiredException(shortCode);
        }
        return shortUrl;
    }

    public boolean verifyPassword(ShortUrl shortUrl, String candidatePassword) {
        if (!shortUrl.isPasswordProtected()) {
            return true;
        }
        if (candidatePassword == null || candidatePassword.isEmpty()) {
            return false;
        }
        return passwordEncoder.matches(candidatePassword, shortUrl.getPasswordHash());
    }

    public String buildFullShortUrl(String shortCode) {
        return appProperties.getBaseUrl() + "/" + shortCode;
    }

    private boolean isReserved(String alias) {
        return RESERVED_ALIASES.contains(alias.toLowerCase(Locale.ROOT));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
