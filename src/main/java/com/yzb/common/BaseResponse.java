package com.yzb.common;

import com.yzb.exception.ErrorCode;
import lombok.Data;

import java.io.Serializable;
/**
 * @author yangzhibin
 * @date 2026/5/2 18:25
 * @description 通用响应类
 */
@Data
public class BaseResponse<T> implements Serializable {

    private int code;

    private T data;

    private String message;

    public BaseResponse(int code, T data, String message) {
        this.code = code;
        this.data = data;
        this.message = message;
    }

    public BaseResponse(int code, T data) {
        this(code, data, "");
    }

    public BaseResponse(ErrorCode errorCode) {
        this(errorCode.getCode(), null, errorCode.getMessage());
    }
}

