package com.resumeanalyzer.security;

import com.resumeanalyzer.config.JwtProperties;
import com.resumeanalyzer.entity.User;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class JwtTokenService {

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;
    private final AccessTokenRevocationService accessTokenRevocationService;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            JwtProperties properties,
            AccessTokenRevocationService accessTokenRevocationService
    ) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.accessTokenRevocationService = accessTokenRevocationService;
    }

    public IssuedAccessToken issueAccessToken(User user) {
        Instant now = Instant.now();
        long ttlSeconds = properties.getAccessTokenTtlSeconds();
        Instant expiresAt = now.plusSeconds(ttlSeconds);
        long tokenVersion = accessTokenRevocationService.getCurrentVersion(user.getId());

        // Subject is the immutable numeric user ID — never rely on mutable email as identity.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(properties.getIssuer())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(user.getId()))
                .claim("scope", "USER")
                .claim("roles", List.of("USER"))
                .claim(AccessTokenRevocationService.TOKEN_VERSION_CLAIM, tokenVersion)
                .build();

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedAccessToken(token, "Bearer", ttlSeconds);
    }

    public record IssuedAccessToken(String accessToken, String tokenType, long expiresIn) {}
}
