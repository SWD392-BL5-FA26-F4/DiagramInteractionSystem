package com.dics.service;

import com.dics.common.ApiException;
import com.dics.entity.PasswordResetCode;
import com.dics.entity.User;
import com.dics.repository.PasswordResetCodeRepository;
import com.dics.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

@Service
public class PasswordResetService {

    private static final Duration CODE_TTL = Duration.ofMinutes(10);
    private static final int MAX_ATTEMPTS = 5;
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final UserRepository userRepository;
    private final PasswordResetCodeRepository resetCodeRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailNotificationService emailService;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(UserRepository userRepository,
                                PasswordResetCodeRepository resetCodeRepository,
                                PasswordEncoder passwordEncoder,
                                EmailNotificationService emailService) {
        this.userRepository = userRepository;
        this.resetCodeRepository = resetCodeRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    @Transactional
    public void requestCode(String rawEmail) {
        String email = normalize(rawEmail);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> ApiException.notFound("Email is not registered"));

        resetCodeRepository.findFirstByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(user.getId())
                .ifPresent(existing -> existing.setUsedAt(Instant.now()));

        String code = generateCode();
        PasswordResetCode resetCode = new PasswordResetCode(
                user.getId(), email, passwordEncoder.encode(code), Instant.now().plus(CODE_TTL));
        resetCodeRepository.save(resetCode);
        emailService.sendPasswordResetCode(email, code);
    }

    @Transactional(noRollbackFor = ApiException.class)
    public void resetPassword(String rawEmail, String rawCode, String newPassword) {
        String email = normalize(rawEmail);
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> ApiException.notFound("Email is not registered"));
        PasswordResetCode resetCode = resetCodeRepository
                .findFirstByUserIdAndUsedAtIsNullOrderByCreatedAtDesc(user.getId())
                .orElseThrow(() -> ApiException.badRequest("Reset code is invalid or expired"));

        if (resetCode.getExpiresAt().isBefore(Instant.now())) {
            resetCode.setUsedAt(Instant.now());
            throw ApiException.badRequest("Reset code has expired");
        }
        if (resetCode.getAttempts() >= MAX_ATTEMPTS) {
            throw ApiException.badRequest("Too many invalid attempts; request a new code");
        }

        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        if (!passwordEncoder.matches(code, resetCode.getCodeHash())) {
            resetCode.setAttempts(resetCode.getAttempts() + 1);
            resetCodeRepository.save(resetCode);
            throw ApiException.badRequest("Reset code is invalid");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        resetCode.setUsedAt(Instant.now());
        resetCodeRepository.save(resetCode);
    }

    private String generateCode() {
        StringBuilder code = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }

    private String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
