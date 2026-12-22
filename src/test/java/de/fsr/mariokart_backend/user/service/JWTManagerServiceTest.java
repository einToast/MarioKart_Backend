package de.fsr.mariokart_backend.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import de.fsr.mariokart_backend.user.UserProperties;
import de.fsr.mariokart_backend.user.model.User;

@ExtendWith(MockitoExtension.class)
@Tag("unit")
class JWTManagerServiceTest {

    private static final String KEY = "12345678901234567890123456789012";
    private static final String HS256_HEADER = "{\"alg\":\"HS256\"}";

    @Mock
    private UserProperties userProperties;

    @InjectMocks
    private JWTManagerService service;

    @Test
    void generateAndValidateJwtWorks() {
        String base64Key = Base64.getEncoder().encodeToString("12345678901234567890123456789012".getBytes());
        when(userProperties.getSecretKey()).thenReturn(base64Key);
        when(userProperties.getExpiresAfter()).thenReturn(8);

        User user = new User("admin", true);
        String token = service.generateJWT(user);

        assertThat(token).isNotBlank();
        assertThat(service.validateJWT(token)).isTrue();
        assertThat(service.getSubjectFromToken(token)).isEqualTo("admin");
    }

    @Test
    void validateReturnsFalseForInvalidToken() {
        String base64Key = Base64.getEncoder().encodeToString("12345678901234567890123456789012".getBytes());
        when(userProperties.getSecretKey()).thenReturn(base64Key);

        assertThat(service.validateJWT("invalid.token.value")).isFalse();
    }

    @Test
    void getSubjectReturnsNullForInvalidToken() {
        String base64Key = Base64.getEncoder().encodeToString("12345678901234567890123456789012".getBytes());
        when(userProperties.getSecretKey()).thenReturn(base64Key);

        assertThat(service.getSubjectFromToken("invalid.token.value")).isNull();
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        useKey();

        String token = signedToken(HS256_HEADER, KEY, Instant.now().minusSeconds(5));

        assertThat(service.validateJWT(token)).isFalse();
        assertThat(service.getSubjectFromToken(token)).isNull();
    }

    @Test
    void tokenWithoutTypeHeaderIsAccepted() throws Exception {
        useKey();

        assertThat(service.getSubjectFromToken(signedToken(HS256_HEADER, KEY, Instant.now().plusSeconds(60))))
                .isEqualTo("admin");
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        useKey();

        String token = signedToken(HS256_HEADER, "abcdefghijklmnopqrstuvwxyz123456", Instant.now().plusSeconds(60));

        assertThat(service.validateJWT(token)).isFalse();
    }

    @Test
    void unsignedTokenIsRejected() throws Exception {
        useKey();

        String token = signedToken("{\"alg\":\"none\"}", KEY, Instant.now().plusSeconds(60));

        assertThat(service.validateJWT(token)).isFalse();
        assertThat(service.validateJWT(token.substring(0, token.lastIndexOf('.') + 1))).isFalse();
    }

    private void useKey() {
        when(userProperties.getSecretKey()).thenReturn(Base64.getEncoder().encodeToString(KEY.getBytes()));
    }

    private static String signedToken(String header, String key, Instant expiresAt) throws Exception {
        String claims = "{\"sub\":\"admin\",\"iss\":\"CodeJava\",\"iat\":%d,\"exp\":%d}"
                .formatted(expiresAt.minusSeconds(3600).getEpochSecond(), expiresAt.getEpochSecond());
        String content = encode(header.getBytes(StandardCharsets.UTF_8)) + "."
                + encode(claims.getBytes(StandardCharsets.UTF_8));
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return content + "." + encode(mac.doFinal(content.getBytes(StandardCharsets.UTF_8)));
    }

    private static String encode(byte[] value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value);
    }
}
