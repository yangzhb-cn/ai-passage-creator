package com.yzb.controller;

import com.yzb.common.BaseResponse;
import com.yzb.common.ResultUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * @author yangzhibin
 * @date 2026/5/2 16:56
 * @description
 */
@RestController
public class HealthController {

    @GetMapping("/api/health")
    public BaseResponse<String> health() {
        return ResultUtils.success("ok");
    }
}
