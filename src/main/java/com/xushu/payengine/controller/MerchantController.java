package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
import com.xushu.payengine.dto.MerchantRegisterRequest;
import com.xushu.payengine.dto.MerchantRegisterResponse;
import com.xushu.payengine.service.MerchantService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/merchants")
@RequiredArgsConstructor
public class MerchantController {

    private final MerchantService merchantService;

    @PostMapping("/register")
    public Result<MerchantRegisterResponse> register(@RequestBody MerchantRegisterRequest request) {
        return Result.success(merchantService.register(request));
    }
}
