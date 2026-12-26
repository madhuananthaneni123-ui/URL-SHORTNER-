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

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class AnalyticsService {

    private static final int DEFAULT_DAYS = 14;
    private static final DateTimeFormatter DATE_LABEL_FMT = DateTimeFormatter.ofPattern("MMM dd");
    private static final DateTimeFormatter TIMESTAMP_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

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
        int safeDays = Math.max(7, Math.min(days, 90));
        LocalDate today = LocalDate.now(clock);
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

        ChartSeriesDto deviceSeries = toChartSeries(clickEventRepository.countClicksByDevice(shortUrl));
        ChartSeriesDto countrySeries = toChartSeries(clickEventRepository.countClicksByCountry(shortUrl));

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

        return new AnalyticsResponse(
                shortUrl.getShortCode(),
                shortUrlService.buildFullShortUrl(shortUrl.getShortCode()),
                shortUrl.getOriginalUrl(),
                shortUrl.getClickCount(),
                new ChartSeriesDto(dateLabels, dateValues),
                deviceSeries,
                countrySeries,
                recentClicks
        );
    }

    @Transactional(readOnly = true)
    public AnalyticsResponse getAnalytics(ShortUrl shortUrl) {
        return getAnalytics(shortUrl, DEFAULT_DAYS);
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
