package com.personalfinance.controller;

import com.personalfinance.pojo.response.CurrentUserResponse;
import com.personalfinance.security.AuthenticatedUser;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class UserController {
    private final AuthenticatedUser authenticatedUser;

    public UserController(AuthenticatedUser authenticatedUser) {
        this.authenticatedUser = authenticatedUser;
    }

    @GetMapping("/api/v1/users/me")
    public CurrentUserResponse me() {
        var user = authenticatedUser.current();
        return new CurrentUserResponse(user.getId(), user.getDisplayName(), user.getEmail());
    }
}
