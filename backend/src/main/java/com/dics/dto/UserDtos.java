package com.dics.dto;

import com.dics.entity.User;

public final class UserDtos {

    private UserDtos() {
    }

    public record UserDto(String userId, String fullName, String email, String createdAt) {

        public static UserDto from(User user) {
            if (user == null) {
                return null;
            }
            return new UserDto(
                    user.getId(),
                    user.getFullName(),
                    user.getEmail(),
                    user.getCreatedAt() != null ? user.getCreatedAt().toString() : null);
        }
    }

    public record UpdateMeRequest(String fullName) {
    }
}
