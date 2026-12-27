package com.urlshortener.service;

import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.dto.UpdateUrlRequest;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.entity.User;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.ShortUrlExpiredException;
import com.urlshortener.exception.ShortUrlNotFoundException;
import com.urlshortener.repository.ShortUrlRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
    private final BaseUrlResolver baseUrlResolver;
    private final Clock clock;

    public ShortUrlService(ShortUrlRepository shortUrlRepository,
                           Base62Encoder base62Encoder,
                           UrlValidationService urlValidationService,
                           SafeBrowsingService safeBrowsingService,
                           PasswordEncoder passwordEncoder,
                           BaseUrlResolver baseUrlResolver,
                           Clock clock) {
        this.shortUrlRepository = shortUrlRepository;
        this.base62Encoder = base62Encoder;
        this.urlValidationService = urlValidationService;
        this.safeBrowsingService = safeBrowsingService;
        this.passwordEncoder = passwordEncoder;
        this.baseUrlResolver = baseUrlResolver;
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

    @Transactional
    public ShortUrl updateOwnedUrl(Long id, UpdateUrlRequest request, User owner) {
        ShortUrl entity = shortUrlRepository.findByIdAndOwner(id, owner)
                .orElseThrow(() -> new ShortUrlNotFoundException(String.valueOf(id)));

        String normalizedUrl = urlValidationService.validateAndNormalize(request.getOriginalUrl());
        if (!normalizedUrl.equals(entity.getOriginalUrl())) {
            safeBrowsingService.assertUrlIsSafe(normalizedUrl);
            entity.setOriginalUrl(normalizedUrl);
        }

        entity.setTitle(trimToNull(request.getTitle()));

        if (request.isClearExpiry()) {
            entity.setExpiresAt(null);
        } else if (request.getExpiresAt() != null) {
            LocalDateTime now = LocalDateTime.now(clock);
            boolean unchanged = request.getExpiresAt().equals(entity.getExpiresAt());
            if (!unchanged && !request.getExpiresAt().isAfter(now)) {
                throw new InvalidUrlException("Expiry date must be in the future.");
            }
            entity.setExpiresAt(request.getExpiresAt());
        }

        if (request.isRemovePassword()) {
            entity.setPasswordHash(null);
        } else if (request.getNewPassword() != null && !request.getNewPassword().isBlank()) {
            entity.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        }

        return shortUrlRepository.save(entity);
    }

    @Transactional(readOnly = true)
    public List<ShortUrl> getUserUrls(User owner) {
        return shortUrlRepository.findAllByOwnerOrderByCreatedAtDesc(owner);
    }

    @Transactional(readOnly = true)
    public Page<ShortUrl> filterUserUrls(List<ShortUrl> allLinks,
                                         String query,
                                         String status,
                                         int page,
                                         int size) {
        LocalDateTime now = LocalDateTime.now(clock);
        String needle = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String filterStatus = status == null ? "all" : status.trim().toLowerCase(Locale.ROOT);

        List<ShortUrl> filtered = allLinks.stream()
                .filter(link -> matchesQuery(link, needle))
                .filter(link -> matchesStatus(link, filterStatus, now))
                .toList();

        int safeSize = Math.max(5, Math.min(size, 50));
        int totalPages = Math.max(1, (int) Math.ceil((double) filtered.size() / safeSize));
        int safePage = Math.max(0, Math.min(page, totalPages - 1));
        int fromIndex = safePage * safeSize;
        int toIndex = Math.min(fromIndex + safeSize, filtered.size());

        List<ShortUrl> slice = fromIndex >= filtered.size() ? List.of() : filtered.subList(fromIndex, toIndex);
        return new PageImpl<>(slice, PageRequest.of(safePage, safeSize), filtered.size());
    }

    @Transactional(readOnly = true)
    public ShortUrl getOwnedById(Long id, User owner) {
        return shortUrlRepository.findByIdAndOwner(id, owner)
                .orElseThrow(() -> new ShortUrlNotFoundException(String.valueOf(id)));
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
        return baseUrlResolver.buildShortUrl(shortCode);
    }

    public String buildFullShortUrl(String shortCode, HttpServletRequest request) {
        return baseUrlResolver.buildShortUrl(shortCode, request);
    }

    public String resolveBaseUrl(HttpServletRequest request) {
        return baseUrlResolver.resolveBaseUrl(request);
    }

    private boolean matchesQuery(ShortUrl link, String needle) {
        if (needle.isEmpty()) {
            return true;
        }
        boolean codeMatch = link.getShortCode() != null
                && link.getShortCode().toLowerCase(Locale.ROOT).contains(needle);
        boolean urlMatch = link.getOriginalUrl() != null
                && link.getOriginalUrl().toLowerCase(Locale.ROOT).contains(needle);
        boolean titleMatch = link.getTitle() != null
                && link.getTitle().toLowerCase(Locale.ROOT).contains(needle);
        return codeMatch || urlMatch || titleMatch;
    }

    private boolean matchesStatus(ShortUrl link, String status, LocalDateTime now) {
        return switch (status) {
            case "active" -> !link.isExpired(now);
            case "expired" -> link.isExpired(now);
            case "locked" -> link.isPasswordProtected();
            case "alias" -> link.isCustomAlias();
            default -> true;
        };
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
