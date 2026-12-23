package com.xushu.payengine.common;

public enum SettleOrderStatus {

    PENDING(1, "待结算"),
    SUCCESS(2, "成功"),
    FAILED(3, "失败");

    private final int code;
    private final String message;

    SettleOrderStatus(int code, String message) {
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