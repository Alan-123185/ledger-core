package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RechargeResponse;
import com.xushu.payengine.service.RechargeService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/recharges")
@RequiredArgsConstructor
public class RechargeController {

    private final RechargeService rechargeService;

    @PostMapping
    public Result<RechargeResponse> recharge(@RequestBody RechargeRequest request) {
        return Result.success(rechargeService.recharge(request));
    }
}
