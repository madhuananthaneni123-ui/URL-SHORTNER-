package com.urlshortener.controller;

import com.urlshortener.entity.ShortUrl;
import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.ShortUrlService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class RedirectController {

    private final ShortUrlService shortUrlService;
    private final AnalyticsService analyticsService;

    public RedirectController(ShortUrlService shortUrlService, AnalyticsService analyticsService) {
        this.shortUrlService = shortUrlService;
        this.analyticsService = analyticsService;
    }

    @GetMapping("/{shortCode:[a-zA-Z0-9_-]+}")
    public String redirect(@PathVariable String shortCode,
                           HttpServletRequest request,
                           Model model) {
        ShortUrl shortUrl = shortUrlService.resolveActiveUrl(shortCode);
        if (shortUrl.isPasswordProtected()) {
            model.addAttribute("shortCode", shortUrl.getShortCode());
            model.addAttribute("title", shortUrl.getTitle());
            return "password-prompt";
        }
        analyticsService.recordClick(shortUrl, request);
        return "redirect:" + shortUrl.getOriginalUrl();
    }

    @PostMapping("/{shortCode:[a-zA-Z0-9_-]+}/unlock")
    public String unlock(@PathVariable String shortCode,
                         @RequestParam("password") String password,
                         HttpServletRequest request,
                         Model model) {
        ShortUrl shortUrl = shortUrlService.resolveActiveUrl(shortCode);
        if (!shortUrlService.verifyPassword(shortUrl, password)) {
            model.addAttribute("shortCode", shortUrl.getShortCode());
            model.addAttribute("title", shortUrl.getTitle());
            model.addAttribute("errorMessage", "Incorrect password. Please try again.");
            return "password-prompt";
        }
        analyticsService.recordClick(shortUrl, request);
        return "redirect:" + shortUrl.getOriginalUrl();
    }
}
