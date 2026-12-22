package com.zrouter.gps.network;

import com.zrouter.gps.BuildConfig;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class MobileTelemetryClientTest {
    @Test
    public void buildsDjangoTokenEndpointFromHttpsServer() throws Exception {
        assertEquals(
                "https://gps.example.test:8443/api/mobile/token/",
                MobileTelemetryClient.buildTokenUrl("https://gps.example.test:8443")
        );
    }

    @Test
    public void buildsTokenEndpointFromConfiguredDjangoServer() throws Exception {
        assertEquals(
                BuildConfig.DJANGO_BASE_URL.replaceAll("/+$", "") + "/api/mobile/token/",
                MobileTelemetryClient.buildTokenUrl(BuildConfig.DJANGO_BASE_URL)
        );
    }

    @Test
    public void tokenRequestUsesJsonForDjangoApi() throws Exception {
        okhttp3.Request request = MobileTelemetryClient.buildTokenRequest(
                "https://gps.example.test",
                "operator@example.test",
                "correct-horse-battery".toCharArray(),
                "device-id"
        );

        assertEquals("application/json", request.header("Accept"));
        assertEquals(
                "https://gps.example.test/api/mobile/token/",
                request.url().toString()
        );
    }

    @Test
    public void buildsTokenApiUrlForLocalHttpDevelopment() throws Exception {
        String endpoint = "http://192.168.1.103:8080";

        assertEquals(
                "http://192.168.1.103:8080/api/mobile/token/",
                MobileTelemetryClient.buildTokenUrl(endpoint)
        );
    }

}
