package com.xushu.payengine.service;

import com.xushu.payengine.dto.MerchantRegisterRequest;
import com.xushu.payengine.dto.MerchantRegisterResponse;

public interface MerchantService {
    MerchantRegisterResponse register(MerchantRegisterRequest request);
}
