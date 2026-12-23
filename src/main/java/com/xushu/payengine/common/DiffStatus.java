package com.xushu.payengine.common;

public enum DiffStatus {

    PENDING(1, "待处理"),
    PROCESSED(2, "已处理"),
    IGNORED(3, "已忽略");

    private final int code;
    private final String message;

    DiffStatus(int code, String message) {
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