package com.xushu.payengine.common;

public enum Direction {

    DEBIT(1, "借"),
    CREDIT(2, "贷");

    private final int code;
    private final String message;

    Direction(int code, String message) {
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
