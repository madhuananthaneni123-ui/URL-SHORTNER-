package com.urlshortener.dto;

import java.util.List;

public record ChartSeriesDto(List<String> labels, List<Long> values) {
}
