package com.urlshortener.service;

import com.urlshortener.config.AppProperties;
import com.urlshortener.exception.UnsafeUrlException;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class SafeBrowsingServiceTest {

    @SuppressWarnings("unchecked")
    @Test
    void throwsWhenGoogleSafeBrowsingReportsThreat() throws Exception {
        AppProperties props = new AppProperties();
        props.getSafeBrowsing().setEnabled(true);
        props.getSafeBrowsing().setApiKey("test-key");

        HttpClient httpClient = Mockito.mock(HttpClient.class);
        HttpResponse<String> response = Mockito.mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("""
                {"matches":[{"threatType":"MALWARE","platformType":"ANY_PLATFORM"}]}
                """);
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        SafeBrowsingService service = new SafeBrowsingService(props, httpClient);
        assertThrows(UnsafeUrlException.class, () -> service.assertUrlIsSafe("http://malware.testing.google.test"));
    }

    @SuppressWarnings("unchecked")
    @Test
    void passesWhenNoMatchesReturned() throws Exception {
        AppProperties props = new AppProperties();
        props.getSafeBrowsing().setEnabled(true);
        props.getSafeBrowsing().setApiKey("test-key");

        HttpClient httpClient = Mockito.mock(HttpClient.class);
        HttpResponse<String> response = Mockito.mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{}");
        when(httpClient.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(response);

        SafeBrowsingService service = new SafeBrowsingService(props, httpClient);
        assertDoesNotThrow(() -> service.assertUrlIsSafe("https://example.com"));
    }

    @Test
    void skipsRemoteCallWhenApiKeyIsBlank() {
        AppProperties props = new AppProperties();
        props.getSafeBrowsing().setEnabled(true);
        props.getSafeBrowsing().setApiKey("");

        HttpClient httpClient = Mockito.mock(HttpClient.class);
        SafeBrowsingService service = new SafeBrowsingService(props, httpClient);

        assertDoesNotThrow(() -> service.assertUrlIsSafe("https://example.com"));
        Mockito.verifyNoInteractions(httpClient);
    }
}
