package com.dliciasfastfood.security;

import java.time.Instant;
import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@org.springframework.stereotype.Component
public class TokenUtils {

    private static final Duration TOKEN_VALIDITY = Duration.ofDays(1);
    private final javax.crypto.SecretKey signingKey;

    public TokenUtils(@org.springframework.beans.factory.annotation.Value("${app.auth.jwt-secret:}") String secret, org.springframework.core.env.Environment environment) {
        if (environment.matchesProfiles("prod") && secret.isBlank()) {
            throw new IllegalArgumentException("JWT_SECRET es obligatorio en producción");
        }
        signingKey = secret.isBlank()
                ? Keys.secretKeyFor(io.jsonwebtoken.SignatureAlgorithm.HS256)
                : Keys.hmacShaKeyFor(java.util.Base64.getDecoder().decode(secret));
    }

    public String generarToken(String nombre, String usuarioLogin, String rol, Integer idEmpleado) {
        long expiration = Instant.now().plus(TOKEN_VALIDITY).getEpochSecond();

        Map<String, Object> extra = new HashMap<>();
        extra.put("nombre", nombre);
        extra.put("rol", rol);
        extra.put("idEmpleado", idEmpleado);

        return Jwts.builder()
                .setSubject(usuarioLogin)
                .claim(Claims.EXPIRATION, expiration)
                .addClaims(extra)
                .signWith(signingKey)
                .compact();
    }

    public UsernamePasswordAuthenticationToken validarToken(String token) {
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(signingKey)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();

            String usuarioLogin = claims.getSubject();
            String rol = (String) claims.get("rol");

            if (rol != null) {
                var authentication = new UsernamePasswordAuthenticationToken(
                        usuarioLogin, null, List.of(new SimpleGrantedAuthority(rol)));
                authentication.setDetails(claims.get("idEmpleado", Integer.class));
                return authentication;
            } else {
                return new UsernamePasswordAuthenticationToken(usuarioLogin, null, Collections.emptyList());
            }
        } catch (Exception ex) {
            return null;
        }
    }
}
