package com.xushu.payengine.service;

import com.xushu.payengine.dto.SettleBatchDetailResponse;
import com.xushu.payengine.dto.SettleBatchRequest;
import com.xushu.payengine.dto.SettleBatchResponse;

public interface SettleService {
    SettleBatchResponse createBatch(SettleBatchRequest request);

    SettleBatchResponse execute(String batchNo);

    SettleBatchDetailResponse getBatch(String batchNo);
}
