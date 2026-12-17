package com.dics.auth;

import com.dics.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class GoogleOAuthService {

    private static final long STATE_TTL_SECONDS = 600;

    private final AuthService authService;
    private final ObjectMapper objectMapper;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String authorizationUri;
    private final String tokenUri;
    private final RestClient restClient = RestClient.create();
    private final Map<String, StateEntry> pendingStates = new ConcurrentHashMap<>();

    public GoogleOAuthService(AuthService authService,
                              ObjectMapper objectMapper,
                              @Value("${app.google.client-id:}") String clientId,
                              @Value("${app.google.client-secret:}") String clientSecret,
                              @Value("${app.google.redirect-uri:http://localhost:8080/api/auth/google/callback}") String redirectUri,
                              @Value("${app.google.authorization-uri:https://accounts.google.com/o/oauth2/v2/auth}") String authorizationUri,
                              @Value("${app.google.token-uri:https://oauth2.googleapis.com/token}") String tokenUri) {
        this.authService = authService;
        this.objectMapper = objectMapper;
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.authorizationUri = authorizationUri;
        this.tokenUri = tokenUri;
    }

    public record GoogleLoginResult(String appToken, String returnTo) {
    }

    public String authorizationUrl(String requestedReturnTo) {
        requireConfigured();
        Instant now = Instant.now();
        pendingStates.entrySet().removeIf(entry -> entry.getValue().expiresAt().isBefore(now));
        String state = UUID.randomUUID().toString();
        String returnTo = safeReturnTo(requestedReturnTo);
        pendingStates.put(state, new StateEntry(returnTo, now.plusSeconds(STATE_TTL_SECONDS)));

        return UriComponentsBuilder.fromUriString(authorizationUri)
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", "openid email profile")
                .queryParam("access_type", "offline")
                .queryParam("prompt", "consent")
                .queryParam("state", state)
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUriString();
    }

    public GoogleLoginResult handleCallback(String code, String state) {
        requireConfigured();
        StateEntry entry = state == null ? null : pendingStates.remove(state);
        if (entry == null || entry.expiresAt().isBefore(Instant.now())) {
            throw ApiException.badRequest("Google sign-in state is invalid or expired");
        }
        if (code == null || code.isBlank()) {
            throw ApiException.badRequest("Google sign-in code is missing");
        }

        JsonNode tokenResponse = exchangeCode(code);
        String idToken = tokenResponse.path("id_token").asText(null);
        if (idToken == null || idToken.isBlank()) {
            throw ApiException.badRequest("Google did not return an identity token");
        }
        GoogleProfile profile = verifyIdToken(idToken);

        String accessToken = tokenResponse.path("access_token").asText(null);
        String refreshToken = tokenResponse.path("refresh_token").asText(null);
        long expiresIn = tokenResponse.path("expires_in").asLong(0);
        Instant expiresAt = expiresIn > 0 ? Instant.now().plusSeconds(expiresIn) : null;

        AuthService.AuthResult result = authService.googleLogin(
                profile.subject(), profile.email(), profile.fullName(),
                accessToken, refreshToken, expiresAt);
        return new GoogleLoginResult(result.accessToken(), entry.returnTo());
    }

    private JsonNode exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");
        try {
            return restClient.post()
                    .uri(tokenUri)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("Google sign-in could not be completed");
        }
    }

    /**
     * The token was received directly from Google's HTTPS token endpoint, so its
     * provenance is established by that exchange. Claims are still checked for
     * issuer, audience, expiry and verified email before creating a local user.
     */
    private GoogleProfile verifyIdToken(String idToken) {
        try {
            String[] parts = idToken.split("\\.");
            if (parts.length != 3) throw new IllegalArgumentException("Malformed ID token");
            JsonNode claims = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[1]));
            String issuer = claims.path("iss").asText();
            if (!"accounts.google.com".equals(issuer) && !"https://accounts.google.com".equals(issuer)) {
                throw new IllegalArgumentException("Unexpected issuer");
            }
            if (!clientId.equals(claims.path("aud").asText())) {
                throw new IllegalArgumentException("Unexpected audience");
            }
            if (claims.path("exp").asLong(0) <= Instant.now().getEpochSecond()) {
                throw new IllegalArgumentException("ID token expired");
            }
            JsonNode verified = claims.path("email_verified");
            boolean emailVerified = verified.isBoolean() ? verified.asBoolean() : verified.asInt(0) == 1;
            String email = claims.path("email").asText(null);
            String subject = claims.path("sub").asText(null);
            if (!emailVerified || email == null || subject == null) {
                throw new IllegalArgumentException("Google email is not verified");
            }
            String name = claims.path("name").asText(email);
            return new GoogleProfile(subject, email, name);
        } catch (Exception ex) {
            throw ApiException.badRequest("Google identity token is invalid");
        }
    }

    private void requireConfigured() {
        if (clientId == null || clientId.isBlank() || clientSecret == null || clientSecret.isBlank()) {
            throw ApiException.badRequest("Google sign-in is not configured");
        }
    }

    private String safeReturnTo(String returnTo) {
        if (returnTo == null || returnTo.isBlank()) return "/workspace";
        return returnTo.startsWith("/") && !returnTo.startsWith("//") ? returnTo : "/workspace";
    }

    private record StateEntry(String returnTo, Instant expiresAt) {
    }

    private record GoogleProfile(String subject, String email, String fullName) {
    }
}
