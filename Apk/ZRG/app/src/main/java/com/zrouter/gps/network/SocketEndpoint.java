package com.zrouter.gps.network;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

public final class SocketEndpoint {
    private SocketEndpoint() {
    }

    public static URI parseEndpoint(String value) throws URISyntaxException {
        String endpoint = value == null ? "" : value.trim();
        URI uri = new URI(endpoint);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost();
        boolean localDevelopmentHttp = "http".equals(scheme) && isPrivateDevelopmentHost(host);
        if (!(("https".equals(scheme)) || localDevelopmentHttp)
                || host == null
                || uri.getUserInfo() != null
                || uri.getFragment() != null
                || uri.getPort() > 65535) {
            throw new IllegalArgumentException(
                    "Usa HTTPS para servidores remotos o HTTP con una IP privada de desarrollo."
            );
        }
        return uri;
    }

    private static boolean isPrivateDevelopmentHost(String host) {
        if (host == null) {
            return false;
        }
        String[] octets = host.split("\\.");
        if (octets.length != 4) {
            return "localhost".equalsIgnoreCase(host);
        }
        int[] address = new int[4];
        for (int index = 0; index < octets.length; index++) {
            try {
                address[index] = Integer.parseInt(octets[index]);
            } catch (NumberFormatException exception) {
                return false;
            }
            if (address[index] < 0 || address[index] > 255) {
                return false;
            }
        }
        return address[0] == 10
                || address[0] == 127
                || (address[0] == 172 && address[1] >= 16 && address[1] <= 31)
                || (address[0] == 192 && address[1] == 168);
    }
}
