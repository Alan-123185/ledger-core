package com.xushu.payengine.service;

import com.xushu.payengine.dto.RechargeRequest;
import com.xushu.payengine.dto.RechargeResponse;

public interface RechargeService {
    RechargeResponse recharge(RechargeRequest request);
}
