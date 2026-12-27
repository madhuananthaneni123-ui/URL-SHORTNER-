package com.urlshortener.controller;

import com.urlshortener.dto.AnalyticsResponse;
import com.urlshortener.dto.CreateUrlRequest;
import com.urlshortener.dto.UpdateUrlRequest;
import com.urlshortener.entity.ShortUrl;
import com.urlshortener.entity.User;
import com.urlshortener.exception.AliasAlreadyExistsException;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UnsafeUrlException;
import com.urlshortener.service.AnalyticsService;
import com.urlshortener.service.GeoIpService;
import com.urlshortener.service.SafeBrowsingService;
import com.urlshortener.service.ShortUrlService;
import com.urlshortener.service.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Controller
public class DashboardController {

    private static final int DEFAULT_PAGE_SIZE = 10;

    private final ShortUrlService shortUrlService;
    private final AnalyticsService analyticsService;
    private final UserService userService;
    private final SafeBrowsingService safeBrowsingService;
    private final GeoIpService geoIpService;
    private final Clock clock;

    public DashboardController(ShortUrlService shortUrlService,
                               AnalyticsService analyticsService,
                               UserService userService,
                               SafeBrowsingService safeBrowsingService,
                               GeoIpService geoIpService,
                               Clock clock) {
        this.shortUrlService = shortUrlService;
        this.analyticsService = analyticsService;
        this.userService = userService;
        this.safeBrowsingService = safeBrowsingService;
        this.geoIpService = geoIpService;
        this.clock = clock;
    }

    @GetMapping("/dashboard")
    public String dashboard(@RequestParam(defaultValue = "") String q,
                            @RequestParam(defaultValue = "all") String status,
                            @RequestParam(defaultValue = "0") int page,
                            @RequestParam(defaultValue = "10") int size,
                            Authentication authentication,
                            HttpServletRequest request,
                            Model model) {
        User owner = userService.getByUsername(authentication.getName());
        populateDashboardModel(owner, q, status, page, size, request, model);
        if (!model.containsAttribute("createUrlRequest")) {
            model.addAttribute("createUrlRequest", new CreateUrlRequest());
        }
        return "dashboard";
    }

    @PostMapping("/links")
    public String createLink(@Valid @ModelAttribute("createUrlRequest") CreateUrlRequest createRequest,
                             BindingResult bindingResult,
                             Authentication authentication,
                             HttpServletRequest httpRequest,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        User owner = userService.getByUsername(authentication.getName());
        if (bindingResult.hasErrors()) {
            populateDashboardModel(owner, "", "all", 0, DEFAULT_PAGE_SIZE, httpRequest, model);
            return "dashboard";
        }
        try {
            ShortUrl created = shortUrlService.createShortUrl(createRequest, owner);
            String fullShortUrl = shortUrlService.buildFullShortUrl(created.getShortCode(), httpRequest);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Short link created successfully!");
            redirectAttributes.addFlashAttribute("createdShortCode", created.getShortCode());
            redirectAttributes.addFlashAttribute("createdShortUrl", fullShortUrl);
            return "redirect:/dashboard";
        } catch (InvalidUrlException | AliasAlreadyExistsException | UnsafeUrlException ex) {
            populateDashboardModel(owner, "", "all", 0, DEFAULT_PAGE_SIZE, httpRequest, model);
            model.addAttribute("errorMessage", ex.getMessage());
            return "dashboard";
        }
    }

    @GetMapping("/links/{id}/edit")
    public String editLinkPage(@PathVariable Long id,
                               Authentication authentication,
                               HttpServletRequest httpRequest,
                               Model model) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl shortUrl = shortUrlService.getOwnedById(id, owner);

        UpdateUrlRequest form = new UpdateUrlRequest();
        form.setOriginalUrl(shortUrl.getOriginalUrl());
        form.setTitle(shortUrl.getTitle());
        form.setExpiresAt(shortUrl.getExpiresAt());

        model.addAttribute("link", shortUrl);
        model.addAttribute("updateUrlRequest", form);
        model.addAttribute("fullShortUrl", shortUrlService.buildFullShortUrl(shortUrl.getShortCode(), httpRequest));
        model.addAttribute("isExpired", shortUrl.isExpired(LocalDateTime.now(clock)));
        return "edit-link";
    }

    @PostMapping("/links/{id}/edit")
    public String updateLink(@PathVariable Long id,
                             @Valid @ModelAttribute("updateUrlRequest") UpdateUrlRequest form,
                             BindingResult bindingResult,
                             Authentication authentication,
                             HttpServletRequest httpRequest,
                             Model model,
                             RedirectAttributes redirectAttributes) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl existing = shortUrlService.getOwnedById(id, owner);

        if (bindingResult.hasErrors()) {
            model.addAttribute("link", existing);
            model.addAttribute("fullShortUrl", shortUrlService.buildFullShortUrl(existing.getShortCode(), httpRequest));
            model.addAttribute("isExpired", existing.isExpired(LocalDateTime.now(clock)));
            return "edit-link";
        }
        try {
            shortUrlService.updateOwnedUrl(id, form, owner);
            redirectAttributes.addFlashAttribute("successMessage",
                    "Link '/" + existing.getShortCode() + "' updated successfully.");
            return "redirect:/dashboard";
        } catch (InvalidUrlException | UnsafeUrlException ex) {
            model.addAttribute("link", existing);
            model.addAttribute("fullShortUrl", shortUrlService.buildFullShortUrl(existing.getShortCode(), httpRequest));
            model.addAttribute("isExpired", existing.isExpired(LocalDateTime.now(clock)));
            model.addAttribute("errorMessage", ex.getMessage());
            return "edit-link";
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
                                HttpServletRequest httpRequest,
                                Model model) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl shortUrl = shortUrlService.getOwnedByShortCode(shortCode, owner);
        AnalyticsResponse analytics = analyticsService.getAnalytics(shortUrl, days, httpRequest);

        model.addAttribute("link", shortUrl);
        model.addAttribute("analytics", analytics);
        model.addAttribute("selectedDays", Math.max(7, Math.min(days, 90)));
        model.addAttribute("fullShortUrl", analytics.shortUrl());
        model.addAttribute("isExpired", shortUrl.isExpired(LocalDateTime.now(clock)));
        model.addAttribute("safeBrowsingConfigured", safeBrowsingService.isConfigured());
        model.addAttribute("geoIpConfigured", geoIpService.isConfigured());
        return "analytics";
    }

    @GetMapping("/links/{shortCode}/analytics/export.csv")
    public ResponseEntity<byte[]> exportAnalyticsCsv(@PathVariable String shortCode,
                                                     Authentication authentication) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl shortUrl = shortUrlService.getOwnedByShortCode(shortCode, owner);
        String csv = analyticsService.exportClicksCsv(shortUrl);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(new MediaType("text", "csv", StandardCharsets.UTF_8));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename("analytics-" + shortUrl.getShortCode() + ".csv").build()
        );
        return ResponseEntity.ok().headers(headers).body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/api/links/{shortCode}/analytics")
    @ResponseBody
    public ResponseEntity<AnalyticsResponse> analyticsApi(@PathVariable String shortCode,
                                                          @RequestParam(defaultValue = "14") int days,
                                                          Authentication authentication,
                                                          HttpServletRequest httpRequest) {
        User owner = userService.getByUsername(authentication.getName());
        ShortUrl shortUrl = shortUrlService.getOwnedByShortCode(shortCode, owner);
        return ResponseEntity.ok(analyticsService.getAnalytics(shortUrl, days, httpRequest));
    }

    private void populateDashboardModel(User owner,
                                        String query,
                                        String status,
                                        int page,
                                        int size,
                                        HttpServletRequest request,
                                        Model model) {
        List<ShortUrl> allLinks = shortUrlService.getUserUrls(owner);
        Page<ShortUrl> linkPage = shortUrlService.filterUserUrls(allLinks, query, status, page, size);
        LocalDateTime now = LocalDateTime.now(clock);

        long totalClicks = allLinks.stream().mapToLong(ShortUrl::getClickCount).sum();
        long protectedCount = allLinks.stream().filter(ShortUrl::isPasswordProtected).count();
        long activeCount = allLinks.stream().filter(l -> !l.isExpired(now)).count();

        model.addAttribute("links", linkPage.getContent());
        model.addAttribute("linkPage", linkPage);
        model.addAttribute("searchQuery", query == null ? "" : query.trim());
        model.addAttribute("filterStatus", status == null ? "all" : status.trim().toLowerCase());
        model.addAttribute("now", now);
        model.addAttribute("baseUrl", shortUrlService.resolveBaseUrl(request));
        model.addAttribute("totalLinks", allLinks.size());
        model.addAttribute("filteredCount", linkPage.getTotalElements());
        model.addAttribute("totalClicks", totalClicks);
        model.addAttribute("protectedCount", protectedCount);
        model.addAttribute("activeCount", activeCount);
        model.addAttribute("safeBrowsingConfigured", safeBrowsingService.isConfigured());
        model.addAttribute("geoIpConfigured", geoIpService.isConfigured());
    }
}
