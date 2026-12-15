package com.dics.auth;

import com.dics.common.ApiResponse;
import com.dics.dto.AuthDtos;
import com.dics.dto.UserDtos;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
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
}
