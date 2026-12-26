package com.urlshortener.repository;

import com.urlshortener.entity.ClickEvent;
import com.urlshortener.entity.ShortUrl;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

public interface ClickEventRepository extends JpaRepository<ClickEvent, Long> {

    List<ClickEvent> findByShortUrlAndClickedAtGreaterThanEqualOrderByClickedAtAsc(
            ShortUrl shortUrl, LocalDateTime since);

    List<ClickEvent> findTop25ByShortUrlOrderByClickedAtDesc(ShortUrl shortUrl);

    @Query("SELECT c.deviceType, COUNT(c) FROM ClickEvent c WHERE c.shortUrl = :shortUrl GROUP BY c.deviceType ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByDevice(@Param("shortUrl") ShortUrl shortUrl);

    @Query("SELECT c.country, COUNT(c) FROM ClickEvent c WHERE c.shortUrl = :shortUrl GROUP BY c.country ORDER BY COUNT(c) DESC")
    List<Object[]> countClicksByCountry(@Param("shortUrl") ShortUrl shortUrl);
}
