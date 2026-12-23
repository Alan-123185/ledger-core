package com.xushu.payengine.common;

public enum DiffType {

    UNBALANCED(1, "账本不平"),
    BIZ_NO_VOUCHER(2, "业务无凭证"),
    VOUCHER_NO_BIZ(3, "凭证无业务"),
    BALANCE_MISMATCH(4, "余额不一致"),
    OTHER(5, "其他");

    private final int code;
    private final String message;

    DiffType(int code, String message) {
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