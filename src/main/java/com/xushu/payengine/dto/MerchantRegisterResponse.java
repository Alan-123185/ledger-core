package com.xushu.payengine.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * 商户注册响应
 */
@Getter
@Setter
public class MerchantRegisterResponse {
    private Long merchantId;
    private String merchantNo;
    private String availableAccountNo;
    private String pendingAccountNo;

    public MerchantRegisterResponse() {
    }

    public MerchantRegisterResponse(Long merchantId, String merchantNo, String availableAccountNo, String pendingAccountNo) {
        this.merchantId = merchantId;
        this.merchantNo = merchantNo;
        this.availableAccountNo = availableAccountNo;
        this.pendingAccountNo = pendingAccountNo;
    }
}
