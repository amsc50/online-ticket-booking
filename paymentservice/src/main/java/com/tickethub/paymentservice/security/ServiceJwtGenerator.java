
package com.tickethub.paymentservice.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.util.Date;

@Component
public class ServiceJwtGenerator {

    private final SecretKey secretKey;

    public ServiceJwtGenerator(
            @Value("${service.jwt.secret}") String secret) {

        this.secretKey = Keys.hmacShaKeyFor(
                Decoders.BASE64.decode(secret)
        );
    }

    public String generateToken() {

        Date issuedAt = new Date();

        // Service token validity: 5 minutes
        Date expiration = new Date(
                issuedAt.getTime() + 5 * 60 * 1000
        );

        return Jwts.builder()
                .subject("payment-service")
                .claim("role", "SERVICE_PAYMENT")
                .issuedAt(issuedAt)
                .expiration(expiration)
                .signWith(secretKey)
                .compact();
    }
}
