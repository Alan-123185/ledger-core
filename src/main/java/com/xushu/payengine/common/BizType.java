package com.xushu.payengine.common;

public enum BizType {

    RECHARGE(1, "充值"),
    PAY(2, "消费支付"),
    SETTLE(3, "结算");

    private final int code;
    private final String message;

    BizType(int code, String message) {
        this.code = code;
        this.message = message;
    }

    public int getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }
}
