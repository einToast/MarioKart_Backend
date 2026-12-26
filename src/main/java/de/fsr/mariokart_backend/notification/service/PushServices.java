package de.fsr.mariokart_backend.notification.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PushServices {

    private static final List<String> DOMAINS = List.of(
            "fcm.googleapis.com",
            "jmt17.google.com",
            "push.services.mozilla.com",
            "push.apple.com",
            "notify.windows.com");

    static boolean contains(String endpoint) {
        if (endpoint == null || !endpoint.startsWith("https://")) {
            return false;
        }

        String host = hostOf(endpoint);
        for (String domain : DOMAINS) {
            boolean isDomain = host.equals(domain);
            boolean isSubdomain = host.endsWith("." + domain);
            if (isDomain || isSubdomain) {
                return true;
            }
        }
        return false;
    }

    private static String hostOf(String endpoint) {
        try {
            String host = new URI(endpoint).getHost();
            return host == null ? "" : host;
        } catch (URISyntaxException _) {
            return "";
        }
    }
}
