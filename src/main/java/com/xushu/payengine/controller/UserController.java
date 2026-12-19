package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
import com.xushu.payengine.dto.RegisterRequest;
import com.xushu.payengine.dto.RegisterResponse;
import com.xushu.payengine.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;

    @PostMapping("/register")
    public Result<RegisterResponse> register(@RequestBody RegisterRequest request) {
        return Result.success(userService.register(request));
    }
}
