package com.dics.user;

import com.dics.common.ApiResponse;
import com.dics.dto.UserDtos;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/me")
    public ApiResponse<UserDtos.UserDto> me(@AuthenticationPrincipal String userId) {
        return ApiResponse.ok(userService.getMe(userId));
    }

    @PatchMapping("/me")
    public ApiResponse<UserDtos.UserDto> updateMe(@AuthenticationPrincipal String userId,
                                                  @RequestBody UserDtos.UpdateMeRequest req) {
        String fullName = req != null ? req.fullName() : null;
        return ApiResponse.ok(userService.updateMe(userId, fullName));
    }

    @GetMapping("/search")
    public ApiResponse<List<UserDtos.UserDto>> search(@RequestParam(value = "q", defaultValue = "") String q) {
        return ApiResponse.ok(userService.searchUsers(q));
    }
}
