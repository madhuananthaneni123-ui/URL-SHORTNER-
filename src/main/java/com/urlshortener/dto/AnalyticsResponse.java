package com.urlshortener.dto;

import java.util.List;

public record AnalyticsResponse(
        String shortCode,
        String shortUrl,
        String originalUrl,
        long totalClicks,
        long clicksLast7Days,
        String healthStatus,
        ChartSeriesDto clicksByDate,
        ChartSeriesDto clicksByDevice,
        ChartSeriesDto clicksByCountry,
        ChartSeriesDto topReferrers,
        List<RecentClickDto> recentClicks
) {
    public record RecentClickDto(
            String clickedAt,
            String country,
            String deviceType,
            String browser,
            String os,
            String referer
    ) {
    }
}
