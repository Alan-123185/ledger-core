package com.xushu.payengine.common;

public enum SettleBatchStatus {

    PENDING(1, "待结算"),
    PROCESSING(2, "结算中"),
    DONE(3, "已完成"),
    FAILED(4, "失败");

    private final int code;
    private final String message;

    SettleBatchStatus(int code, String message) {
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