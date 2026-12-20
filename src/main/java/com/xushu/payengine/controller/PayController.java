package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
//import com.xushu.payengine.dto.FreezeRequest;
import com.xushu.payengine.dto.PayRequest;
import com.xushu.payengine.dto.PayResponse;
import com.xushu.payengine.service.PayService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pay")
@RequiredArgsConstructor
public class PayController {

    private final PayService payService;

    @PostMapping
    public Result<PayResponse> pay(@RequestBody PayRequest request) {
        return Result.success(payService.pay(request));
    }

//    @PostMapping("/freeze")
//    public Result<Void> freeze(@RequestBody FreezeRequest request) {
//        payService.freeze(request);
//        return Result.success();
//    }
//
//    @PostMapping("/unfreeze")
//    public Result<Void> unfreeze(@RequestBody FreezeRequest request) {
//        payService.unfreeze(request);
//        return Result.success();
//    }
}
