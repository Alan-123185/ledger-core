package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
import com.xushu.payengine.dto.SettleBatchDetailResponse;
import com.xushu.payengine.dto.SettleBatchRequest;
import com.xushu.payengine.dto.SettleBatchResponse;
import com.xushu.payengine.service.SettleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settle/batches")
@RequiredArgsConstructor
public class SettleController {

    private final SettleService settleService;

    @PostMapping
    public Result<SettleBatchResponse> createBatch(@RequestBody SettleBatchRequest request) {
        return Result.success(settleService.createBatch(request));
    }

    @PostMapping("/{batchNo}/execute")
    public Result<SettleBatchResponse> execute(@PathVariable String batchNo) {
        return Result.success(settleService.execute(batchNo));
    }

    @GetMapping("/{batchNo}")
    public Result<SettleBatchDetailResponse> getBatch(@PathVariable String batchNo) {
        return Result.success(settleService.getBatch(batchNo));
    }
}
