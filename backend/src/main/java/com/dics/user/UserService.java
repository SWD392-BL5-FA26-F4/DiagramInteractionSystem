package com.dics.user;

import com.dics.common.ApiException;
import com.dics.dto.UserDtos;
import com.dics.entity.User;
import com.dics.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserDtos.UserDto getMe(String userId) {
        User user = requireUser(userId);
        return UserDtos.UserDto.from(user);
    }

    @Transactional
    public UserDtos.UserDto updateMe(String userId, String fullName) {
        User user = requireUser(userId);
        if (fullName != null && !fullName.isBlank()) {
            user.setFullName(fullName.trim());
        }
        User saved = userRepository.save(user);
        return UserDtos.UserDto.from(saved);
    }

    @Transactional(readOnly = true)
    public List<UserDtos.UserDto> searchUsers(String query) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String q = query.trim();
        Map<String, User> byId = new LinkedHashMap<>();
        for (User u : userRepository.findByEmailContainingIgnoreCase(q)) {
            byId.put(u.getId(), u);
        }
        if (byId.size() < 20) {
            for (User u : userRepository.findAll()) {
                if (u.getFullName() != null && u.getFullName().toLowerCase().contains(q.toLowerCase())) {
                    byId.put(u.getId(), u);
                }
                if (byId.size() >= 20) {
                    break;
                }
            }
        }
        List<UserDtos.UserDto> result = new ArrayList<>();
        for (User u : byId.values()) {
            result.add(UserDtos.UserDto.from(u));
            if (result.size() >= 20) {
                break;
            }
        }
        return result;
    }

    private User requireUser(String userId) {
        if (userId == null || userId.isBlank()) {
            throw ApiException.unauthorized("Authentication required");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> ApiException.notFound("User not found"));
    }
}
