package com.urlshortener.controller;

import com.urlshortener.entity.ShortUrl;
import com.urlshortener.exception.ShortUrlNotFoundException;
import com.urlshortener.repository.ShortUrlRepository;
import com.urlshortener.service.QrCodeService;
import com.urlshortener.service.ShortUrlService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

import java.time.Duration;

@Controller
public class QrCodeController {

    private final ShortUrlRepository shortUrlRepository;
    private final ShortUrlService shortUrlService;
    private final QrCodeService qrCodeService;

    public QrCodeController(ShortUrlRepository shortUrlRepository,
                            ShortUrlService shortUrlService,
                            QrCodeService qrCodeService) {
        this.shortUrlRepository = shortUrlRepository;
        this.shortUrlService = shortUrlService;
        this.qrCodeService = qrCodeService;
    }

    @GetMapping("/qr/{shortCode}")
    public ResponseEntity<byte[]> viewQr(@PathVariable String shortCode,
                                         @RequestParam(defaultValue = "300") int size,
                                         HttpServletRequest request) {
        byte[] png = generateQrBytes(shortCode, size, request);
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(png);
    }

    @GetMapping("/qr/{shortCode}/download")
    public ResponseEntity<byte[]> downloadQr(@PathVariable String shortCode,
                                             @RequestParam(defaultValue = "400") int size,
                                             HttpServletRequest request) {
        byte[] png = generateQrBytes(shortCode, size, request);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setContentDisposition(
                ContentDisposition.attachment().filename("qr-" + shortCode + ".png").build()
        );
        return ResponseEntity.ok().headers(headers).body(png);
    }

    private byte[] generateQrBytes(String shortCode, int size, HttpServletRequest request) {
        ShortUrl shortUrl = shortUrlRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ShortUrlNotFoundException(shortCode));
        String fullUrl = shortUrlService.buildFullShortUrl(shortUrl.getShortCode(), request);
        return qrCodeService.generatePng(fullUrl, size);
    }
}
