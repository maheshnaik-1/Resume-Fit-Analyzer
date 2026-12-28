package com.resumeanalyzer.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

@ConfigurationProperties(prefix = "app.security")
public class JwtProperties {

    private String jwtSecret = "";
    private String issuer = "resume-fit-analyzer";
    private long accessTokenTtlSeconds = 900L;
    private long refreshTokenTtlDays = 7L;
    private long refreshGraceSeconds = 10L;
    private String cookieName = "rfa_refresh";
    private String cookiePath = "/api/auth";
    private String cookieSameSite = "Lax";
    private boolean cookieSecure = true;
    private String allowedOrigins = "http://localhost:5173,http://127.0.0.1:5173";
    private boolean allowEphemeralDevSecret = false;

    public String getJwtSecret() {
        return jwtSecret;
    }

    public void setJwtSecret(String jwtSecret) {
        this.jwtSecret = jwtSecret;
    }

    public String getIssuer() {
        return issuer;
    }

    public void setIssuer(String issuer) {
        this.issuer = issuer;
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }

    public void setAccessTokenTtlSeconds(long accessTokenTtlSeconds) {
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    public long getRefreshTokenTtlDays() {
        return refreshTokenTtlDays;
    }

    public void setRefreshTokenTtlDays(long refreshTokenTtlDays) {
        this.refreshTokenTtlDays = refreshTokenTtlDays;
    }

    public long getRefreshGraceSeconds() {
        return refreshGraceSeconds;
    }

    public void setRefreshGraceSeconds(long refreshGraceSeconds) {
        this.refreshGraceSeconds = refreshGraceSeconds;
    }

    public String getCookieName() {
        return cookieName;
    }

    public void setCookieName(String cookieName) {
        this.cookieName = cookieName;
    }

    public String getCookiePath() {
        return cookiePath;
    }

    public void setCookiePath(String cookiePath) {
        this.cookiePath = cookiePath;
    }

    public String getCookieSameSite() {
        return cookieSameSite;
    }

    public void setCookieSameSite(String cookieSameSite) {
        this.cookieSameSite = cookieSameSite;
    }

    public boolean isCookieSecure() {
        return cookieSecure;
    }

    public void setCookieSecure(boolean cookieSecure) {
        this.cookieSecure = cookieSecure;
    }

    public String getAllowedOrigins() {
        return allowedOrigins;
    }

    public void setAllowedOrigins(String allowedOrigins) {
        this.allowedOrigins = allowedOrigins;
    }

    public boolean isAllowEphemeralDevSecret() {
        return allowEphemeralDevSecret;
    }

    public void setAllowEphemeralDevSecret(boolean allowEphemeralDevSecret) {
        this.allowEphemeralDevSecret = allowEphemeralDevSecret;
    }

    public List<String> getAllowedOriginList() {
        if (allowedOrigins == null || allowedOrigins.isBlank()) {
            return List.of();
        }
        return Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .map(s -> s.endsWith("/") ? s.substring(0, s.length() - 1) : s)
                .filter(s -> !s.isEmpty())
                .toList();
    }
}
