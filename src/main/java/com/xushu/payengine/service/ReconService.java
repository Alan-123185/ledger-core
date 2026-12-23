package com.xushu.payengine.service;

import com.xushu.payengine.dto.ReconDiffResponse;
import com.xushu.payengine.dto.ReconRunRequest;
import com.xushu.payengine.dto.ReconRunResponse;

import java.time.LocalDate;
import java.util.List;

public interface ReconService {
    ReconRunResponse run(ReconRunRequest request);

    List<ReconDiffResponse> listDiffs(LocalDate reconDate);
}
