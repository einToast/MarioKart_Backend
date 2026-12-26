package de.fsr.mariokart_backend.notification.service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.interaso.webpush.VapidKeys;
import com.interaso.webpush.WebPush;

import de.fsr.mariokart_backend.notification.model.PushSubscription;
import jakarta.annotation.PostConstruct;

@Service
public class NotificationSendService {

    private static final Pattern PUSH_SERVICE_ENDPOINT = Pattern.compile("https://(?:"
            + "fcm\\.googleapis\\.com"
            + "|jmt17\\.google\\.com"
            + "|(?:[a-z0-9-]+\\.)+push\\.services\\.mozilla\\.com"
            + "|(?:[a-z0-9-]+\\.)+push\\.apple\\.com"
            + "|(?:[a-z0-9-]+\\.)+notify\\.windows\\.com"
            + ")/\\S*");

    private final HttpClient httpClient;

    private WebPush webPush;

    @Value("${vapid.public.key}")
    private String publicKey;

    @Value("${vapid.private.key}")
    private String privateKey;

    public NotificationSendService() {
        this(HttpClient.newHttpClient());
    }

    NotificationSendService(HttpClient httpClient) {
        this.httpClient = httpClient;
    }

    @PostConstruct
    public void init() {
        this.webPush = new WebPush(
                toVapidSubject(System.getenv("VAPID_CONTACT_EMAIL")),
                VapidKeys.fromUncompressedBytes(publicKey, privateKey));
    }

    public int sendNotification(PushSubscription subscription, String payload)
            throws IOException, InterruptedException {
        String endpoint = subscription.getEndpoint();
        if (endpoint == null || !PUSH_SERVICE_ENDPOINT.matcher(endpoint).matches()) {
            throw new IllegalArgumentException("Unsupported push service");
        }

        byte[] body = webPush.getBody(
                payload.getBytes(StandardCharsets.UTF_8),
                decodeKey(subscription.getP256dh()),
                decodeKey(subscription.getAuth()));

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(endpoint))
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
