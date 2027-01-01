package de.fsr.mariokart_backend.notification.service;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;
import java.util.Set;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
final class PushServices {

    // requiring exact hostname match
    private static final Set<String> HOSTS = Set.of(
            "fcm.googleapis.com",
            "updates.push.services.mozilla.com");

    // allowing subdomain matches
    private static final Set<String> DOMAINS = Set.of(
            "push.apple.com",
            "notify.windows.com");

    static boolean contains(String endpoint) {
        if (endpoint == null) {
            return false;
        }

        try {
            URI uri = new URI(endpoint);

            if (!"https".equalsIgnoreCase(uri.getScheme())
                    || uri.getUserInfo() != null
                    || uri.getHost() == null
                    || (uri.getPort() != -1 && uri.getPort() != 443)
                    || uri.getRawPath() == null
                    || uri.getRawPath().isEmpty()
                    || uri.getFragment() != null) {
                return false;
            }

            String host = uri.getHost().toLowerCase(Locale.ROOT);

            return HOSTS.contains(host)
                    || DOMAINS.stream().anyMatch(
                            domain -> host.endsWith("." + domain));
        } catch (URISyntaxException _) {
            return false;
        }
    }
}