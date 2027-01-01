package de.fsr.mariokart_backend.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Arrays;
import java.util.Base64;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.interaso.webpush.VapidKeys;

import de.fsr.mariokart_backend.notification.model.PushSubscription;

@ExtendWith(MockitoExtension.class)
@Tag("unit")
class NotificationSendServiceTest {

    private static final String PUBLIC_KEY = "BGENDEGNHWKtakXmUiiZpqmxHgtK0wYMdsEv5ORs80JfFBP8GiZytnUNKKhUAXVain3cpkBa0UEK7GxdhMXTYWM";
    private static final String PRIVATE_KEY = "85iW_EmRLSZ89oolit5SPJYGzmXhqNXKXYRAeoJLdls";
    private static final String ENDPOINT = "https://fcm.googleapis.com/fcm/send/abc:123";

    private final byte[] clientKey = VapidKeys.generate().getApplicationServerKey();
    private final byte[] clientAuth = new byte[16];

    @Mock
    private HttpClient httpClient;

    @Mock
    private HttpResponse<Void> response;

    @Captor
    private ArgumentCaptor<HttpRequest> request;

    private NotificationSendService service;

    @BeforeEach
    void setUp() throws Exception {
        Arrays.fill(clientAuth, (byte) 0xFF);

        service = new NotificationSendService();
        ReflectionTestUtils.setField(service, "publicKey", PUBLIC_KEY);
        ReflectionTestUtils.setField(service, "privateKey", PRIVATE_KEY);
        service.init();
        ReflectionTestUtils.setField(service, "httpClient", httpClient);

        lenient().when(httpClient.send(any(), any(HttpResponse.BodyHandler.class))).thenReturn(response);
        lenient().when(response.statusCode()).thenReturn(201);
    }

    @Test
    void sendNotificationAcceptsStandardBase64KeysFromFrontend() throws Exception {
        PushSubscription subscription = subscription(ENDPOINT, Base64.getEncoder());
        assertThat(subscription.getAuth()).contains("/").endsWith("=");

        assertThat(service.sendNotification(subscription, "{\"title\":\"Hello\"}")).isEqualTo(201);

        verify(httpClient).send(request.capture(), any());
        assertThat(request.getValue().uri()).hasToString(ENDPOINT);
        assertThat(request.getValue().method()).isEqualTo("POST");
        assertThat(request.getValue().headers().firstValue("Content-Encoding")).contains("aes128gcm");
        assertThat(request.getValue().headers().firstValue("Authorization").orElseThrow())
                .startsWith("vapid t=").endsWith("k=" + PUBLIC_KEY);
        assertThat(request.getValue().bodyPublisher().orElseThrow().contentLength()).isPositive();
    }

    @Test
    void sendNotificationAcceptsUrlSafeBase64Keys() throws Exception {
        PushSubscription subscription = subscription(ENDPOINT, Base64.getUrlEncoder().withoutPadding());

        assertThat(service.sendNotification(subscription, "{}")).isEqualTo(201);
    }

    @ParameterizedTest
    @ValueSource(ints = { 403, 404, 410 })
    void sendNotificationReturnsStatusOfPushService(int status) throws Exception {
        when(response.statusCode()).thenReturn(status);

        assertThat(service.sendNotification(subscription(ENDPOINT, Base64.getEncoder()), "{}")).isEqualTo(status);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://fcm.googleapis.com/fcm/send/abc",
            "https://fcm.googleapis.com/wp/abc",
            "https://fcm.googleapis.com/preprod/wp/abc",
            "https://updates.push.services.mozilla.com/wpush/v2/abc",
            "https://web.push.apple.com/QAbc-_",
            "https://wns2-par02p.notify.windows.com/w/?token=a%2bb%3d"
    })
    void sendNotificationSupportsBrowserPushServices(String endpoint) throws Exception {
        assertThat(service.sendNotification(subscription(endpoint, Base64.getEncoder()), "{}")).isEqualTo(201);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "http://fcm.googleapis.com/fcm/send/abc",
            "http://localhost:8001/detect",
            "https://169.254.169.254/latest/meta-data",
            "https://postgres:5432/",
            "https://fcm.googleapis.com.example.org/abc",
            "https://fcm.googleapis.com@example.org/abc",
            "https://example.org/https://fcm.googleapis.com/abc",
            "https://examplepush.apple.com/abc",
            "https://example.org#.push.apple.com/abc",
            "https://example.org\\.push.apple.com/abc",
            "https://push.apple.com.example.org/abc",
            "https:///fcm.googleapis.com/abc",
            "https://localhost/abc",
            "https://127.0.0.1/abc",
            "https://[::1]/abc",
            "https://fcm.googleapis.com:8443/abc",
            "https://user@fcm.googleapis.com/abc",
            "https://fcm.googleapis.com/abc#fragment",
            "ftp://fcm.googleapis.com/abc",
            "not a url",
            ""
    })
    void sendNotificationRejectsOtherEndpoints(String endpoint) {
        PushSubscription subscription = subscription(endpoint, Base64.getEncoder());

        assertThatThrownBy(() -> service.sendNotification(subscription, "{}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported push service");
        verifyNoInteractions(httpClient);
    }

    @Test
    void sendNotificationRejectsVeryLongEndpoints() {
        String endpoint = "https://" + "a.".repeat(500_000) + "example.org/";
        PushSubscription subscription = subscription(endpoint, Base64.getEncoder());

        assertThatThrownBy(() -> service.sendNotification(subscription, "{}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported push service");
        verifyNoInteractions(httpClient);
    }

    @Test
    void sendNotificationThrowsForInvalidSubscriptionKeyData() {
        PushSubscription subscription = subscription(ENDPOINT, Base64.getEncoder());
        subscription.setP256dh("AQAB");
        subscription.setAuth("AQAB");

        assertThatThrownBy(() -> service.sendNotification(subscription, "{\"title\":\"Hello\"}"))
                .isInstanceOf(RuntimeException.class);
        verifyNoInteractions(httpClient);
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

    private PushSubscription subscription(String endpoint, Base64.Encoder encoder) {
        PushSubscription subscription = new PushSubscription();
        subscription.setEndpoint(endpoint);
        subscription.setP256dh(encoder.encodeToString(clientKey));
        subscription.setAuth(encoder.encodeToString(clientAuth));
        return subscription;
    }
}
