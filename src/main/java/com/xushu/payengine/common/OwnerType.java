package com.xushu.payengine.common;

public enum OwnerType {

    USER(1, "用户"),
    MERCHANT(2, "商户"),
    INTERNAL(3, "内部");

    private final int code;
    private final String message;

    OwnerType(int code, String message) {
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
