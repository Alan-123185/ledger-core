package com.xushu.payengine.common;

public enum PayMode {

    WALLET(1, "钱包"),
    DIRECT(2, "直接支付");

    private final int code;
    private final String message;

    PayMode(int code, String message) {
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