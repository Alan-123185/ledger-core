package com.xushu.payengine.common;

public enum AccountType {

    USER_BALANCE(1, "用户余额"),
    MERCHANT_AVAILABLE(2, "商户可用"),
    MERCHANT_PENDING(3, "商户待结算"),
    RESERVE(4, "备付金"),
    FEE_INCOME(5, "手续费收入");

    private final int code;
    private final String message;

    AccountType(int code, String message) {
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
