package com.yzb.exception;

import lombok.Getter;

/**
 * @author yangzhibin
 * @date 2026/5/2 18:33
 * @description 业务异常
 */
@Getter
public class BusinessException extends RuntimeException {
    private final int code;

    public BusinessException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    public BusinessException(ErrorCode errorCode, String message) {
        super(message);
        this.code = errorCode.getCode();
    }
}
