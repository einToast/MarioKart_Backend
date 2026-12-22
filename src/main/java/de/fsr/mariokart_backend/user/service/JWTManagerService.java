package de.fsr.mariokart_backend.user.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;

import com.nimbusds.jose.jwk.source.ImmutableSecret;

import de.fsr.mariokart_backend.user.UserProperties;
import de.fsr.mariokart_backend.user.model.User;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@AllArgsConstructor
public class JWTManagerService {

    private final UserProperties userProperties;

    private SecretKey signingKey() {
        String base64 = userProperties.getSecretKey();

        if (base64 == null || base64.isBlank()) {
            throw new IllegalStateException("SECRET_KEY not set");
        }

        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(base64.strip());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("SECRET_KEY is not valid Base64", ex);
        }

        // HS256: mindestens 256 Bit = 32 Bytes
        if (keyBytes.length < 32) {
            throw new IllegalStateException("SECRET_KEY too short, must be at least 32 bytes");
        }

        return new SecretKeySpec(keyBytes, "HmacSHA256");
    }

    public String generateJWT(User user) {
        Instant issuedAt = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(user.getUsername())
                .issuer("CodeJava")
                .issuedAt(issuedAt)
                .expiresAt(issuedAt.plus(Duration.ofHours(userProperties.getExpiresAfter())))
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        return new NimbusJwtEncoder(new ImmutableSecret<>(signingKey()))
                .encode(JwtEncoderParameters.from(header, claims))
                .getTokenValue();
    }

    public boolean validateJWT(String token) {
        return parseJWTClaims(token).isPresent();
    }

    public String getSubjectFromToken(String token) {
        return parseJWTClaims(token).map(Jwt::getSubject).orElse(null);
    }

    private Optional<Jwt> parseJWTClaims(String token) {
        try {
            NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(signingKey())
                    .macAlgorithm(MacAlgorithm.HS256)
                    .build();
            decoder.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
            return Optional.of(decoder.decode(token));
        } catch (JwtException | IllegalArgumentException ex) {
            log.warn("JWT invalid: {}", ex.getMessage());
        }
        return Optional.empty();
    }
}