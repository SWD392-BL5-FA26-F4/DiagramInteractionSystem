package com.dics.auth;

import com.dics.common.ApiException;
import com.dics.entity.AuthProvider;
import com.dics.entity.User;
import com.dics.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Service
public class AuthService {

    public record AuthResult(String accessToken, User user) {
    }

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @Transactional
    public AuthResult register(String fullName, String email, String password) {
        String normalizedEmail = normalize(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw ApiException.conflict("Email already registered");
        }
        User user = new User(fullName, normalizedEmail, passwordEncoder.encode(password));
        User saved = userRepository.save(user);
        return new AuthResult(jwtService.generateToken(saved.getId()), saved);
    }

    @Transactional(readOnly = true)
    public AuthResult login(String email, String password) {
        String normalizedEmail = normalize(email);
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        if (user.getPasswordHash() == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid email or password");
        }
        return new AuthResult(jwtService.generateToken(user.getId()), user);
    }

    @Transactional
    public AuthResult googleLogin(String googleSubject, String email, String fullName,
                                  String accessToken, String refreshToken, Instant tokenExpiresAt) {
        if (googleSubject == null || googleSubject.isBlank() || email == null || email.isBlank()) {
            throw ApiException.unauthorized("Google account did not provide a verified email");
        }
        String normalizedEmail = normalize(email);
        User user = userRepository.findByGoogleSubject(googleSubject).orElse(null);
        if (user == null) {
            user = userRepository.findByEmail(normalizedEmail).orElse(null);
        }
        if (user == null) {
            user = new User(fullName, normalizedEmail, null);
            user.setAuthProvider(AuthProvider.GOOGLE);
        } else if (user.getGoogleSubject() != null && !user.getGoogleSubject().equals(googleSubject)) {
            throw ApiException.conflict("This email is already linked to a different Google account");
        }

        user.setGoogleSubject(googleSubject);
        if (accessToken != null && !accessToken.isBlank()) {
            user.setGoogleAccessToken(accessToken);
        }
        if (refreshToken != null && !refreshToken.isBlank()) {
            user.setGoogleRefreshToken(refreshToken);
        }
        user.setGoogleTokenExpiresAt(tokenExpiresAt);
        User saved = userRepository.save(user);
        return new AuthResult(jwtService.generateToken(saved.getId()), saved);
    }

    private String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
