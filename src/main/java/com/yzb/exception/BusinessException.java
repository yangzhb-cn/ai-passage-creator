package com.yzb.exception;

/**
 * @author yangzhibin
 * @date 2026/5/2 18:33
 * @description
 */public class BusinessException extends RuntimeException {
  public BusinessException(String message) {
    super(message);
  }
}
