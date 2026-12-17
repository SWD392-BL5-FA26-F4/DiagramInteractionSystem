package com.dics.auth;

import com.dics.common.ApiResponse;
import com.dics.common.ApiException;
import com.dics.service.PasswordResetService;
import com.dics.dto.AuthDtos;
import com.dics.dto.UserDtos;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final GoogleOAuthService googleOAuthService;
    private final PasswordResetService passwordResetService;
    private final String frontendUrl;

    public AuthController(AuthService authService,
                          GoogleOAuthService googleOAuthService,
                          PasswordResetService passwordResetService,
                          @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.authService = authService;
        this.googleOAuthService = googleOAuthService;
        this.passwordResetService = passwordResetService;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    @PostMapping("/register")
    public ApiResponse<AuthDtos.AuthResponseDto> register(@Valid @RequestBody AuthDtos.RegisterRequest req) {
        AuthService.AuthResult result = authService.register(req.fullName(), req.email(), req.password());
        return ApiResponse.ok(new AuthDtos.AuthResponseDto(result.accessToken(), UserDtos.UserDto.from(result.user())));
    }

    @PostMapping("/login")
    public ApiResponse<AuthDtos.AuthResponseDto> login(@Valid @RequestBody AuthDtos.LoginRequest req) {
        AuthService.AuthResult result = authService.login(req.email(), req.password());
        return ApiResponse.ok(new AuthDtos.AuthResponseDto(result.accessToken(), UserDtos.UserDto.from(result.user())));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        return ApiResponse.ok(null);
    }

    @GetMapping("/google/start")
    public ResponseEntity<Void> googleStart(@RequestParam(required = false) String returnTo) {
        return redirect(googleOAuthService.authorizationUrl(returnTo));
    }

    @GetMapping("/google/callback")
    public ResponseEntity<Void> googleCallback(@RequestParam(required = false) String code,
                                               @RequestParam(required = false) String state,
                                               @RequestParam(required = false) String error) {
        if (error != null && !error.isBlank()) {
            return redirect(frontendCallback(null, null, "Google sign-in was cancelled"));
        }
        try {
            GoogleOAuthService.GoogleLoginResult result = googleOAuthService.handleCallback(code, state);
            return redirect(frontendCallback(result.appToken(), result.returnTo(), null));
        } catch (ApiException ex) {
            return redirect(frontendCallback(null, null, ex.getMessage()));
        } catch (RuntimeException ex) {
            return redirect(frontendCallback(null, null, "Google sign-in failed"));
        }
    }

    @PostMapping("/password/forgot")
    public ApiResponse<Void> forgotPassword(@Valid @RequestBody AuthDtos.ForgotPasswordRequest req) {
        passwordResetService.requestCode(req.email());
        return ApiResponse.ok(null, "Password reset code sent");
    }

    @PostMapping("/password/reset")
    public ApiResponse<Void> resetPassword(@Valid @RequestBody AuthDtos.ResetPasswordRequest req) {
        passwordResetService.resetPassword(req.email(), req.code(), req.newPassword());
        return ApiResponse.ok(null, "Password updated");
    }

    private URI frontendCallback(String token, String returnTo, String error) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(frontendUrl)
                .path("/oauth/callback");
        if (token != null) builder.queryParam("token", token);
        if (returnTo != null) builder.queryParam("returnTo", returnTo);
        if (error != null) builder.queryParam("error", error);
        return builder.build().encode().toUri();
    }

    private ResponseEntity<Void> redirect(String location) {
        return ResponseEntity.status(302).location(URI.create(location)).build();
    }

    private ResponseEntity<Void> redirect(URI location) {
        return ResponseEntity.status(302).location(location).build();
    }
}
