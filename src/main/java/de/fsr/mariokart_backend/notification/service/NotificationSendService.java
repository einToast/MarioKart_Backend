package de.fsr.mariokart_backend.notification.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.interaso.webpush.VapidKeys;
import com.interaso.webpush.WebPush;

import de.fsr.mariokart_backend.notification.model.PushSubscription;
import jakarta.annotation.PostConstruct;

@Service
public class NotificationSendService {

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    private HttpClient httpClient;

    private WebPush webPush;

    @Value("${vapid.public.key}")
    private String publicKey;

    @Value("${vapid.private.key}")
    private String privateKey;

    @PostConstruct
    public void init() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(CONNECT_TIMEOUT)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
        this.webPush = new WebPush(
                toVapidSubject(System.getenv("VAPID_CONTACT_EMAIL")),
                VapidKeys.fromUncompressedBytes(publicKey, privateKey));
    }

    public int sendNotification(PushSubscription subscription, String payload)
            throws IOException, InterruptedException {
        String endpoint = subscription.getEndpoint();
        if (!PushServices.contains(endpoint)) {
            throw new IllegalArgumentException("Unsupported push service");
        }

        byte[] body = webPush.getBody(
                payload.getBytes(StandardCharsets.UTF_8),
                decodeKey(subscription.getP256dh()),
                decodeKey(subscription.getAuth()));

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(endpoint))
                .timeout(REQUEST_TIMEOUT)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body));
        webPush.getHeaders(endpoint, null, null, null).forEach(request::header);

        return httpClient.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    public static boolean isDelivered(int statusCode) {
        return statusCode >= 200 && statusCode < 300;
    }

    public static boolean isSubscriptionGone(int statusCode) {
        return statusCode == 404 || statusCode == 410;
    }

    static String toVapidSubject(String contact) {
        if (contact == null || contact.isBlank()) {
            return "mailto:example@yourdomain.org";
        }
        if (contact.startsWith("mailto:") || contact.startsWith("https://")) {
            return contact;
        }
        return "mailto:" + contact;
    }

    private static byte[] decodeKey(String key) {
        return Base64.getUrlDecoder().decode(key.replace('+', '-').replace('/', '_'));
    }

}
