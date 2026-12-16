package com.example.booking.common;

/**
 * 自定义异常
 * 禁止异常，请求本身是合法的，但当前身份不被允许做这件事
 */
public class ForbiddenException extends RuntimeException {

    public ForbiddenException(String message) {
        super(message);
    }
}
