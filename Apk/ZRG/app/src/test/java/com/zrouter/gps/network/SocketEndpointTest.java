package com.zrouter.gps.network;

import org.junit.Test;

import java.net.URI;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SocketEndpointTest {
    @Test
    public void acceptsSecureHttpsSocketIoEndpoint() throws Exception {
        URI endpoint = SocketEndpoint.parseEndpoint(" https://gps.example.test/fleet?region=north ");

        assertEquals("https", endpoint.getScheme());
        assertEquals("gps.example.test", endpoint.getHost());
        assertEquals("/fleet", endpoint.getPath());
        assertEquals("region=north", endpoint.getQuery());
    }

    @Test
    public void acceptsPrivateHttpEndpointForDevelopment() throws Exception {
        URI endpoint = SocketEndpoint.parseEndpoint("http://192.168.1.103:8080");

        assertEquals("http", endpoint.getScheme());
        assertEquals("192.168.1.103", endpoint.getHost());
        assertEquals(8080, endpoint.getPort());
    }

    @Test
    public void rejectsRemoteHttpOrMalformedEndpoint() throws Exception {
        for (String endpoint : new String[]{
                "",
                "http://gps.example.test",
                "http://8.8.8.8",
                "ws://gps.example.test/ws",
                "wss://gps.example.test",
                "https://user:password@gps.example.test",
                "https:///missing-host",
                "https://gps.example.test/#fragment",
                "https://gps.example.test:99999"
        }) {
            boolean rejected = false;
            try {
                SocketEndpoint.parseEndpoint(endpoint);
            } catch (IllegalArgumentException | java.net.URISyntaxException expected) {
                rejected = true;
            }
            assertTrue("Expected an invalid endpoint to be rejected: " + endpoint, rejected);
        }
    }
}
