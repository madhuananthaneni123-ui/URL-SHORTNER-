package com.urlshortener.controller;

import com.urlshortener.config.AppProperties;
import com.urlshortener.dto.AnalyticsResponse;
import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.entity.User;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UnsafeUrlException;
import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.ShortUrlService;
import com.urlshortener.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Controller
public class DashboardController {

    private final ShortUrlService shortUrlService;
    private final AnalyticsService analyticsService;
    private final UserService userService;
    private final AppProperties appProperties;
    private final Clock clock;

    public DashboardController(ShortUrlService shortUrlService,
                               AnalyticsService analyticsService,
                               UserService userService,
                               AppProperties appProperties,
                               Clock clock) {
        this.shortUrlService = shortUrlService;
        this.analyticsService = analyticsService;
        this.userService = userService;
        this.appProperties = appProperties;
        this.clock = clock;
    }

    @GetMapping("/dashboard")
    public String dashboard(Authentication authentication, Model model) {
        User owner = userService.getByUsername(authentication.getName());
        populateDashboardModel(owner, model);
        if (!model.containsAttribute("createUrlRequest")) {
            model.addAttribute("createUrlRequest", new CreateUrlRequest());
        }
        return "dashboard";
    }

    @PostMapping("/links")
    public String createLink(@Valid @ModelAttribute("createUrlRequest") CreateUrlRequest request,
                             BindingResult bindingResult,
                             Authentication authentication,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        User owner = userService.getByUsername(authentication.getName());
        if (bindingResult.hasErrors()) {
            populateDashboardModel(owner, model);
            return "dashboard";
        }
        try {
            ShortUrl created = shortUrlService.createShortUrl(request, owner);
            String fullShortUrl = shortUrlService.buildFullShortUrl(created.getShortCode());
            redirectAttributes.addFlashAttribute("successMessage",
                    "Short link created successfully!");
            redirectAttributes.addFlashAttribute("createdShortCode", created.getShortCode());
            redirectAttributes.addFlashAttribute("createdShortUrl", fullShortUrl);
            return "redirect:/dashboard";
        } catch (InvalidUrlException | AliasAlreadyExistsException | UnsafeUrlException ex) {
            populateDashboardModel(owner, model);
            model.addAttribute("errorMessage", ex.getMessage());
            return "dashboard";
        }
    }

    @PostMapping("/links/{id}/delete")
    public String deleteLink(@PathVariable Long id,
                             Authentication authentication,
                             RedirectAttributes redirectAttributes) {
        User owner = userService.getByUsername(authentication.getName());
        shortUrlService.deleteOwnedUrl(id, owner);
        redirectAttributes.addFlashAttribute("successMessage", "Link deleted successfully.");
        return "redirect:/dashboard";
    }

    @GetMapping("/links/{shortCode}/analytics")
    public String analyticsPage(@PathVariable String shortCode,
                                @RequestParam(defaultValue = "14") int days,
                                Authentication authentication,
                                Model model) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl shortUrl = shortUrlService.getOwnedByShortCode(shortCode, owner);
        AnalyticsResponse analytics = analyticsService.getAnalytics(shortUrl, days);

        model.addAttribute("link", shortUrl);
        model.addAttribute("analytics", analytics);
        model.addAttribute("selectedDays", Math.max(7, Math.min(days, 90)));
        model.addAttribute("fullShortUrl", shortUrlService.buildFullShortUrl(shortUrl.getShortCode()));
        model.addAttribute("isExpired", shortUrl.isExpired(LocalDateTime.now(clock)));
        return "analytics";
    }

    @GetMapping("/api/links/{shortCode}/analytics")
    @ResponseBody
    public ResponseEntity<AnalyticsResponse> analyticsApi(@PathVariable String shortCode,
                                                          @RequestParam(defaultValue = "14") int days,
                                                          Authentication authentication) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl shortUrl = shortUrlService.getOwnedByShortCode(shortCode, owner);
        return ResponseEntity.ok(analyticsService.getAnalytics(shortUrl, days));
    }

    private void populateDashboardModel(User owner, Model model) {
        List<ShortUrl> links = shortUrlService.getUserUrls(owner);
        LocalDateTime now = LocalDateTime.now(clock);
        long totalClicks = links.stream().mapToLong(ShortUrl::getClickCount).sum();
        long protectedCount = links.stream().filter(ShortUrl::isPasswordProtected).count();
        long activeCount = links.stream().filter(l -> !l.isExpired(now)).count();

        model.addAttribute("links", links);
        model.addAttribute("now", now);
        model.addAttribute("baseUrl", appProperties.getBaseUrl());
        model.addAttribute("totalLinks", links.size());
        model.addAttribute("totalClicks", totalClicks);
        model.addAttribute("protectedCount", protectedCount);
        model.addAttribute("activeCount", activeCount);
        model.addAttribute("safeBrowsingConfigured",
                appProperties.getSafeBrowsing().isEnabled()
                        && appProperties.getSafeBrowsing().getApiKey() != null
                        && !appProperties.getSafeBrowsing().getApiKey().isBlank());
    }
}
