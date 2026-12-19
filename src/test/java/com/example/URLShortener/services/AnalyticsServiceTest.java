package com.example.URLShortener.services;

import com.example.URLShortener.dto.AnalyticsResponse;
import com.example.URLShortener.models.ClickEvent;
import com.example.URLShortener.models.URL;
import com.example.URLShortener.repository.ClickEventRepository;
import com.example.URLShortener.repository.UrlRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AnalyticsServiceTest {

    private ClickEventRepository clickEventRepository;
    private UrlRepository urlRepository;
    private AnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        clickEventRepository = mock(ClickEventRepository.class);
        urlRepository = mock(UrlRepository.class);
        analyticsService = new AnalyticsService(clickEventRepository, urlRepository);
    }

    @Test
    void recordClick_usesXForwardedFor_whenPresent() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Forwarded-For")).thenReturn("192.168.1.1");
        when(request.getHeader("User-Agent")).thenReturn("Mozilla/5.0");

        analyticsService.recordClick("abcd", request);

        ArgumentCaptor<ClickEvent> eventCaptor = ArgumentCaptor.forClass(ClickEvent.class);
        verify(clickEventRepository).save(eventCaptor.capture());

        ClickEvent saved = eventCaptor.getValue();
        assertThat(saved.getShortUrl()).isEqualTo("abcd");
        assertThat(saved.getIpAddress()).isEqualTo("192.168.1.1");
        assertThat(saved.getUserAgent()).isEqualTo("Mozilla/5.0");
        assertThat(saved.getClickedAt()).isNotNull();
    }

    @Test
    void recordClick_usesRemoteAddr_whenXForwardedForIsMissing() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Forwarded-For")).thenReturn(null);
        when(request.getRemoteAddr()).thenReturn("10.0.0.5");
        when(request.getHeader("User-Agent")).thenReturn("Chrome");

        analyticsService.recordClick("1234", request);

        ArgumentCaptor<ClickEvent> eventCaptor = ArgumentCaptor.forClass(ClickEvent.class);
        verify(clickEventRepository).save(eventCaptor.capture());

        ClickEvent saved = eventCaptor.getValue();
        assertThat(saved.getIpAddress()).isEqualTo("10.0.0.5");
        assertThat(saved.getUserAgent()).isEqualTo("Chrome");
    }

    @Test
    void getStats_returnsFormattedStats() {
        when(clickEventRepository.countByShortUrl("xyz")).thenReturn(150L);

        ClickEvent event1 = ClickEvent.builder()
                .ipAddress("1.1.1.1")
                .userAgent("Safari")
                .clickedAt(LocalDateTime.of(2026, 3, 23, 10, 30, 0))
                .build();

        ClickEvent event2 = ClickEvent.builder()
                .ipAddress("2.2.2.2")
                .userAgent("Firefox")
                .clickedAt(LocalDateTime.of(2026, 3, 23, 11, 45, 30))
                .build();

        when(clickEventRepository.findByShortUrlOrderByClickedAtDesc("xyz"))
                .thenReturn(List.of(event1, event2));

        AnalyticsResponse response = analyticsService.getStats("xyz");

        assertThat(response.getShortUrl()).isEqualTo("xyz");
        assertThat(response.getTotalClicks()).isEqualTo(150L);
        assertThat(response.getRecentClicks()).hasSize(2);

        assertThat(response.getRecentClicks().get(0).getIpAddress()).isEqualTo("1.1.1.1");
        assertThat(response.getRecentClicks().get(0).getClickedAt()).isEqualTo("2026-03-23 10:30:00");
    }

    @Test
    void getStats_showsGettingAttentionWhenClicksExist() {
        AnalyticsResponse response = getStats("pulse", 1, URL.builder().shortUrl("pulse").build());

        assertThat(response.getInsights())
                .contains("Getting attention: Your link has received 1 click.")
                .doesNotContain("Not discovered yet");
    }

    @Test
    void getStats_showsNotDiscoveredYetWhenThereAreNoClicks() {
        AnalyticsResponse response = getStats("pulse", 0, URL.builder().shortUrl("pulse").build());

        assertThat(response.getInsights())
                .contains("Not discovered yet: Share your link to get its first click.")
                .doesNotContain("Getting attention");
    }

    @Test
    void getStats_showsNoExpirySetForLinkWithoutExpiry() {
        AnalyticsResponse response = getStats("pulse", 0, URL.builder().shortUrl("pulse").expiresAt(null).build());

        assertThat(response.getInsights())
                .contains("No expiry set: This link has no scheduled expiration.")
                .doesNotContain("Expiring soon");
    }

    @Test
    void getStats_showsExpiringSoonForExpiryWithinThreeDays() {
        URL url = URL.builder()
                .shortUrl("pulse")
                .expiresAt(LocalDateTime.now().plusDays(3))
                .build();

        AnalyticsResponse response = getStats("pulse", 1, url);

        assertThat(response.getInsights())
                .contains("Expiring soon: This link expires within the next 3 days.")
                .doesNotContain("No expiry set");
    }

    @Test
    void getStats_doesNotShowExpiringSoonForPastOrMoreDistantExpiry() {
        URL pastExpiry = URL.builder()
                .shortUrl("past")
                .expiresAt(LocalDateTime.now().minusMinutes(1))
                .build();
        URL distantExpiry = URL.builder()
                .shortUrl("future")
                .expiresAt(LocalDateTime.now().plusDays(4))
                .build();

        AnalyticsResponse pastResponse = getStats("past", 0, pastExpiry);
        AnalyticsResponse futureResponse = getStats("future", 0, distantExpiry);

        assertThat(pastResponse.getInsights()).doesNotContain("Expiring soon");
        assertThat(futureResponse.getInsights()).doesNotContain("Expiring soon");
    }

    @Test
    void getStats_doesNotClaimNoExpiryWhenUrlIsNotFound() {
        when(clickEventRepository.countByShortUrl("missing")).thenReturn(0L);
        when(clickEventRepository.findByShortUrlOrderByClickedAtDesc("missing")).thenReturn(List.of());
        when(urlRepository.findByShortUrl("missing")).thenReturn(Optional.empty());

        AnalyticsResponse response = analyticsService.getStats("missing");

        assertThat(response.getInsights())
                .contains("Not discovered yet: Share your link to get its first click.")
                .doesNotContain("No expiry set");
    }

    private AnalyticsResponse getStats(String shortUrl, long totalClicks, URL url) {
        when(clickEventRepository.countByShortUrl(shortUrl)).thenReturn(totalClicks);
        when(clickEventRepository.findByShortUrlOrderByClickedAtDesc(shortUrl)).thenReturn(List.of());
        when(urlRepository.findByShortUrl(shortUrl)).thenReturn(Optional.of(url));

        return analyticsService.getStats(shortUrl);
    }
}
