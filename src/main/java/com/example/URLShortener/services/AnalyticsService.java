package com.example.URLShortener.services;

import com.example.URLShortener.dto.AnalyticsResponse;
import com.example.URLShortener.models.ClickEvent;
import com.example.URLShortener.models.URL;
import com.example.URLShortener.repository.ClickEventRepository;
import com.example.URLShortener.repository.UrlRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final ClickEventRepository clickEventRepository;
    private final UrlRepository urlRepository;
    private static final DateTimeFormatter FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Transactional
    public void recordClick(String shortUrl, HttpServletRequest request) {
        String ipAddress = request.getHeader("X-Forwarded-For");
        if (ipAddress == null || ipAddress.isEmpty() || "unknown".equalsIgnoreCase(ipAddress)) {
            ipAddress = request.getRemoteAddr();
        }

        String userAgent = request.getHeader("User-Agent");

        ClickEvent event = ClickEvent.builder()
                .shortUrl(shortUrl)
                .ipAddress(ipAddress)
                .userAgent(userAgent)
                .clickedAt(LocalDateTime.now())
                .build();

        clickEventRepository.save(event);
    }

    public AnalyticsResponse getStats(String shortUrl) {
        long totalClicks = clickEventRepository.countByShortUrl(shortUrl);
        Optional<URL> url = urlRepository.findByShortUrl(shortUrl);

        List<ClickEvent> recentEvents = clickEventRepository.findByShortUrlOrderByClickedAtDesc(shortUrl);
        List<AnalyticsResponse.ClickDetails> details = recentEvents.stream()
                .limit(50) // only show last 50 clicks in UI for performance
                .map(e -> AnalyticsResponse.ClickDetails.builder()
                        .ipAddress(e.getIpAddress())
                        .userAgent(e.getUserAgent())
                        .clickedAt(e.getClickedAt().format(FORMATTER))
                        .build())
                .collect(Collectors.toList());

        return AnalyticsResponse.builder()
                .shortUrl(shortUrl)
                .totalClicks(totalClicks)
                .recentClicks(details)
                .insights(buildInsights(totalClicks, url, LocalDateTime.now()))
                .build();
    }

    private List<String> buildInsights(long totalClicks, Optional<URL> url, LocalDateTime now) {
        List<String> insights = new ArrayList<>();

        if (totalClicks > 0) {
            String clickLabel = totalClicks == 1 ? " click." : " clicks.";
            insights.add("Getting attention: Your link has received " + totalClicks + clickLabel);
        } else if (totalClicks == 0) {
            insights.add("Not discovered yet: Share your link to get its first click.");
        }

        url.ifPresent(link -> {
            LocalDateTime expiresAt = link.getExpiresAt();
            if (expiresAt == null) {
                insights.add("No expiry set: This link has no scheduled expiration.");
            } else if (!expiresAt.isBefore(now) && !expiresAt.isAfter(now.plusDays(3))) {
                insights.add("Expiring soon: This link expires within the next 3 days.");
            }
        });

        return insights;
    }
}
