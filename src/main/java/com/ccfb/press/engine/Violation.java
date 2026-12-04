package com.ccfb.press.engine;

/**
 * 一条约束违例。{@code code} 为稳定的机器可读码,{@code page} 为相关版号(可空)。
 */
public record Violation(String code, String message, Integer page) {

    public Violation(String code, String message) {
        this(code, message, null);
    }

    @Override
    public String toString() {
        return "[" + code + "]" + (page != null ? " P" + page : "") + " " + message;
    }
}
