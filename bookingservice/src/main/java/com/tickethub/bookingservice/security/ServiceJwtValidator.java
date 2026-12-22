
package com.tickethub.bookingservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;

@Slf4j
@Component
public class ServiceJwtValidator {

    private final SecretKey secretKey;

    public ServiceJwtValidator(
            @Value("${service.jwt.secret}") String secret) {

        this.secretKey = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(secret)
        );
    }

    public Claims extractClaims(String token) {

        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public boolean isTokenValid(String token) {

        try {
            Claims claims = extractClaims(token);
            log.info("Service JWT subject: {}", claims.getSubject());
            log.info("Service JWT role: {}", claims.get("role", String.class));
            log.info("Service JWT expiration: {}", claims.getExpiration());
            return "payment-service".equals(claims.getSubject())
                    && "SERVICE_PAYMENT".equals(
                    claims.get("role", String.class))
                    && claims.getExpiration() != null
                    && claims.getExpiration().after(new java.util.Date());

        } catch (Exception ex) {
            log.error("Service JWT validation failed: {}", ex.getMessage(), ex);
            return false;
        }
    }
}
