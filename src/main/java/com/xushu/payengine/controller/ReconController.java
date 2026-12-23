package com.xushu.payengine.controller;

import com.xushu.payengine.common.Result;
import com.xushu.payengine.dto.ReconDiffResponse;
import com.xushu.payengine.dto.ReconRunRequest;
import com.xushu.payengine.dto.ReconRunResponse;
import com.xushu.payengine.service.ReconService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/recon")
@RequiredArgsConstructor
public class ReconController {

    private final ReconService reconService;

    @PostMapping("/run")
    public Result<ReconRunResponse> run(@RequestBody ReconRunRequest request) {
        return Result.success(reconService.run(request));
    }

    @GetMapping("/diffs")
    public Result<List<ReconDiffResponse>> listDiffs(@RequestParam LocalDate reconDate) {
        return Result.success(reconService.listDiffs(reconDate));
    }
}
