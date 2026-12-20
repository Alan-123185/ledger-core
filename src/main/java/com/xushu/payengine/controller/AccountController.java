package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
import com.xushu.payengine.dto.BalanceResponse;
import com.xushu.payengine.dto.EntryQueryResponse;
import com.xushu.payengine.dto.PageResponse;
import com.xushu.payengine.service.AccountQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/accounts")
@RequiredArgsConstructor
public class AccountController {

    private final AccountQueryService accountQueryService;

    @GetMapping("/{accountNo}/balance")
    public Result<BalanceResponse> getBalance(@PathVariable String accountNo) {
        return Result.success(accountQueryService.getBalance(accountNo));
    }

    @GetMapping("/{accountNo}/entries")
    public Result<PageResponse<EntryQueryResponse>> listEntries(
            @PathVariable String accountNo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return Result.success(accountQueryService.listEntries(accountNo, page, size));
    }
}
