package com.urlshortener.service;

import com.urlshortener.dto.AnalyticsResponse;
import com.urlshortener.dto.AnalyticsResponse.RecentClickDto;
import com.urlshortener.dto.ChartSeriesDto;
import com.urlshortener.entity.ClickEvent;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.repository.ClickEventRepository;
import com.urlshortener.repository.ShortUrlRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class AnalyticsService {

    private static final int DEFAULT_DAYS = 14;
    private static final int MAX_TOP_REFERRERS = 8;
    private static final DateTimeFormatter DATE_LABEL_FMT = DateTimeFormatter.ofPattern("MMM dd");
    private static final DateTimeFormatter TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final DateTimeFormatter CSV_TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ClickEventRepository clickEventRepository;
    private final ShortUrlRepository shortUrlRepository;
    private final UserAgentService userAgentService;
    private final GeoIpService geoIpService;
    private final ShortUrlService shortUrlService;
    private final Clock clock;

    public AnalyticsService(ClickEventRepository clickEventRepository,
                            ShortUrlRepository shortUrlRepository,
                            UserAgentService userAgentService,
                            GeoIpService geoIpService,
                            ShortUrlService shortUrlService,
                            Clock clock) {
        this.clickEventRepository = clickEventRepository;
        this.shortUrlRepository = shortUrlRepository;
        this.userAgentService = userAgentService;
        this.geoIpService = geoIpService;
        this.shortUrlService = shortUrlService;
        this.clock = clock;
    }

    @Transactional
    public void recordClick(ShortUrl shortUrl, HttpServletRequest request) {
        String ipAddress = extractClientIp(request);
        String userAgent = request.getHeader("User-Agent");
        String referer = request.getHeader("Referer");

        UserAgentService.ParsedUserAgent parsed = userAgentService.parse(userAgent);
        String country = geoIpService.resolveCountry(ipAddress);

        ClickEvent event = new ClickEvent();
        event.setShortUrl(shortUrl);
        event.setClickedAt(LocalDateTime.now(clock));
        event.setIpAddress(truncate(ipAddress, 64));
        event.setCountry(truncate(country, 100));
        event.setDeviceType(parsed.deviceType());
        event.setBrowser(parsed.browser());
        event.setOs(parsed.os());
        event.setUserAgent(truncate(userAgent, 512));
        event.setReferer(truncate(referer, 512));

        clickEventRepository.save(event);
        shortUrlRepository.incrementClickCount(shortUrl.getId());
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(ShortUrl shortUrl, int days) {
        return getAnalytics(shortUrl, days, null);
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(ShortUrl shortUrl, int days, HttpServletRequest request) {
        int safeDays = Math.max(7, Math.min(days, 90));
        LocalDateTime now = LocalDateTime.now(clock);
        LocalDate today = now.toLocalDate();
        LocalDate startDate = today.minusDays(safeDays - 1L);
        LocalDateTime since = startDate.atStartOfDay();

        // Seed every day in the window with 0 so Chart.js shows a continuous timeline.
        Map<LocalDate, Long> dateCounts = new LinkedHashMap<>();
        for (int i = 0; i < safeDays; i++) {
            dateCounts.put(startDate.plusDays(i), 0L);
        }

        List<ClickEvent> periodClicks = clickEventRepository
                .findByShortUrlAndClickedAtGreaterThanEqualOrderByClickedAtAsc(shortUrl, since);
        for (ClickEvent click : periodClicks) {
            LocalDate clickDate = click.getClickedAt().toLocalDate();
            dateCounts.computeIfPresent(clickDate, (d, count) -> count + 1);
        }

        List<String> dateLabels = new ArrayList<>();
        List<Long> dateValues = new ArrayList<>();
        for (Map.Entry<LocalDate, Long> entry : dateCounts.entrySet()) {
            dateLabels.add(entry.getKey().format(DATE_LABEL_FMT));
            dateValues.add(entry.getValue());
        }

        long clicksLast7Days = clickEventRepository.countClicksSince(
                shortUrl, today.minusDays(6L).atStartOfDay());

        ChartSeriesDto deviceSeries = toChartSeries(clickEventRepository.countClicksByDevice(shortUrl));
        ChartSeriesDto countrySeries = toChartSeries(clickEventRepository.countClicksByCountry(shortUrl));
        ChartSeriesDto referrerSeries = buildTopReferrers(clickEventRepository.findAllReferers(shortUrl));

        List<RecentClickDto> recentClicks = clickEventRepository
                .findTop25ByShortUrlOrderByClickedAtDesc(shortUrl)
                .stream()
                .map(c -> new RecentClickDto(
                        c.getClickedAt().format(TIMESTAMP_FMT),
                        c.getCountry(),
                        c.getDeviceType(),
                        c.getBrowser(),
                        c.getOs(),
                        c.getReferer() == null || c.getReferer().isBlank() ? "Direct" : c.getReferer()
                ))
                .toList();

        String fullShortUrl = request != null
                ? shortUrlService.buildFullShortUrl(shortUrl.getShortCode(), request)
                : shortUrlService.buildFullShortUrl(shortUrl.getShortCode());

        return new AnalyticsResponse(
                shortUrl.getShortCode(),
                fullShortUrl,
                shortUrl.getOriginalUrl(),
                shortUrl.getClickCount(),
                clicksLast7Days,
                determineHealthStatus(shortUrl, now),
                new ChartSeriesDto(dateLabels, dateValues),
                deviceSeries,
                countrySeries,
                referrerSeries,
                recentClicks
        );
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(ShortUrl shortUrl) {
        return getAnalytics(shortUrl, DEFAULT_DAYS, null);
    }

    @Transactional(readOnly = true)
    public String exportClicksCsv(ShortUrl shortUrl) {
        List<ClickEvent> events = clickEventRepository.findAllByShortUrlOrderByClickedAtDesc(shortUrl);
        StringBuilder csv = new StringBuilder();
        csv.append("Clicked At (UTC),Country,Device,Browser,OS,Referrer\n");
        for (ClickEvent event : events) {
            csv.append(escapeCsv(event.getClickedAt().format(CSV_TIMESTAMP_FMT))).append(',')
                    .append(escapeCsv(event.getCountry())).append(',')
                    .append(escapeCsv(event.getDeviceType())).append(',')
                    .append(escapeCsv(event.getBrowser())).append(',')
                    .append(escapeCsv(event.getOs())).append(',')
                    .append(escapeCsv(event.getReferer() == null || event.getReferer().isBlank()
                            ? "Direct" : event.getReferer()))
                    .append('\n');
        }
        return csv.toString();
    }

    private ChartSeriesDto buildTopReferrers(List<String> rawReferers) {
        Map<String, Long> counts = new HashMap<>();
        for (String raw : rawReferers) {
            String host = normalizeReferer(raw);
            counts.merge(host, 1L, Long::sum);
        }

        List<Map.Entry<String, Long>> top = counts.entrySet().stream()
                .sorted(Map.Entry.<String, Long>comparingByValue(Comparator.reverseOrder())
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(MAX_TOP_REFERRERS)
                .toList();

        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        for (Map.Entry<String, Long> entry : top) {
            labels.add(entry.getKey());
            values.add(entry.getValue());
        }
        return new ChartSeriesDto(labels, values);
    }

    private String normalizeReferer(String raw) {
        if (raw == null || raw.isBlank()) {
            return "Direct";
        }
        try {
            URI uri = URI.create(raw.trim());
            String host = uri.getHost();
            if (host != null && !host.isBlank()) {
                String lower = host.toLowerCase(Locale.ROOT);
                return lower.startsWith("www.") ? lower.substring(4) : lower;
            }
        } catch (IllegalArgumentException ignored) {
            // Fall through to truncated raw value
        }
        return truncate(raw.trim(), 60);
    }

    private String determineHealthStatus(ShortUrl shortUrl, LocalDateTime now) {
        if (shortUrl.isExpired(now)) {
            return "Expired";
        }
        if (shortUrl.getExpiresAt() != null && shortUrl.getExpiresAt().isBefore(now.plusHours(48))) {
            return "Expiring Soon";
        }
        return "Healthy";
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        // Protect spreadsheet users against CSV formula injection.
        String safe = value;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
                safe = "'" + safe;
            }
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private ChartSeriesDto toChartSeries(List<Object[]> rows) {
        List<String> labels = new ArrayList<>();
        List<Long> values = new ArrayList<>();
        for (Object[] row : rows) {
            labels.add(row[0] == null ? "Unknown" : String.valueOf(row[0]));
            values.add(((Number) row[1]).longValue());
        }
        return new ChartSeriesDto(labels, values);
    }

    private String extractClientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp.trim();
        }
        return request.getRemoteAddr();
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
