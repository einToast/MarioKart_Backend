package de.fsr.mariokart_backend.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.util.Arrays;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import com.interaso.webpush.VapidKeys;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpServer;

import de.fsr.mariokart_backend.notification.model.PushSubscription;

@Tag("unit")
class NotificationSendServiceTest {

    private static final String PUBLIC_KEY = "BGENDEGNHWKtakXmUiiZpqmxHgtK0wYMdsEv5ORs80JfFBP8GiZytnUNKKhUAXVain3cpkBa0UEK7GxdhMXTYWM";
    private static final String PRIVATE_KEY = "85iW_EmRLSZ89oolit5SPJYGzmXhqNXKXYRAeoJLdls";

    private final AtomicReference<Headers> receivedHeaders = new AtomicReference<>();
    private final byte[] clientKey = VapidKeys.generate().getApplicationServerKey();
    private final byte[] clientAuth = new byte[16];

    private NotificationSendService service;
    private HttpServer pushServer;
    private volatile int responseStatus = 201;

    @BeforeEach
    void setUp() throws Exception {
        Arrays.fill(clientAuth, (byte) 0xFF);

        service = new NotificationSendService();
        ReflectionTestUtils.setField(service, "publicKey", PUBLIC_KEY);
        ReflectionTestUtils.setField(service, "privateKey", PRIVATE_KEY);
        service.init();

        pushServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        pushServer.createContext("/", exchange -> {
            receivedHeaders.set(exchange.getRequestHeaders());
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(responseStatus, -1);
            exchange.close();
        });
        pushServer.start();
    }

    @AfterEach
    void tearDown() {
        pushServer.stop(0);
    }

    @Test
    void sendNotificationAcceptsStandardBase64KeysFromFrontend() throws Exception {
        PushSubscription subscription = subscription(Base64.getEncoder());
        assertThat(subscription.getAuth()).contains("/").endsWith("=");

        assertThat(service.sendNotification(subscription, "{\"title\":\"Hello\"}")).isEqualTo(201);
        assertThat(receivedHeaders.get().getFirst("Content-Encoding")).isEqualTo("aes128gcm");
        assertThat(receivedHeaders.get().getFirst("Authorization")).startsWith("vapid t=").endsWith("k=" + PUBLIC_KEY);
    }

    @Test
    void sendNotificationAcceptsUrlSafeBase64Keys() throws Exception {
        assertThat(service.sendNotification(subscription(Base64.getUrlEncoder().withoutPadding()), "{}")).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(ints = { 403, 404, 410 })
    void sendNotificationReturnsStatusOfPushService(int status) throws Exception {
        responseStatus = status;

        assertThat(service.sendNotification(subscription(Base64.getEncoder()), "{}")).isEqualTo(status);
    }

    @Test
    void sendNotificationThrowsForInvalidSubscriptionKeyData() {
        PushSubscription subscription = subscription(Base64.getEncoder());
        subscription.setP256dh("AQAB");
        subscription.setAuth("AQAB");

        assertThatThrownBy(() -> service.sendNotification(subscription, "{\"title\":\"Hello\"}"))
                .isInstanceOf(RuntimeException.class);
        assertThat(receivedHeaders.get()).isNull();
    }

    @ParameterizedTest
    @CsvSource({
            "mailto:admin@example.org, mailto:admin@example.org",
            "https://example.org, https://example.org",
            "admin@example.org, mailto:admin@example.org"
    })
    void vapidSubjectAlwaysHasSupportedScheme(String contact, String expected) {
        assertThat(NotificationSendService.toVapidSubject(contact)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullAndEmptySource
    void vapidSubjectFallsBackWhenContactIsMissing(String contact) {
        assertThat(NotificationSendService.toVapidSubject(contact)).startsWith("mailto:");
    }

    private PushSubscription subscription(Base64.Encoder encoder) {
        PushSubscription subscription = new PushSubscription();
        subscription.setEndpoint("http://127.0.0.1:" + pushServer.getAddress().getPort() + "/push");
        subscription.setP256dh(encoder.encodeToString(clientKey));
        subscription.setAuth(encoder.encodeToString(clientAuth));
        return subscription;
    }
}
