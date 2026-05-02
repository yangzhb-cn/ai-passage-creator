package com.yzb.controller;

import com.yzb.model.dto.article.ArticleGenerateRequest;
import com.yzb.model.dto.article.ArticleGenerateResponse;
import com.yzb.service.ArticleAgentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * @author yangzhibin
 * @date 2026/5/2 17:13
 * @description
 */

@RestController
@RequestMapping("/api/articles")
public class ArticleController {

    private final ArticleAgentService articleAgentService;

    public ArticleController(ArticleAgentService articleAgentService) {
        this.articleAgentService = articleAgentService;
    }

    @PostMapping("/generate")
    public ResponseEntity<?> generate(@RequestBody ArticleGenerateRequest request) {
        try {
            if (request == null) {
                throw new IllegalArgumentException("请求体不能为空");
            }

            String content = articleAgentService.generateArticle(request.topic());
            return ResponseEntity.ok(new ArticleGenerateResponse(request.topic(), content));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }
}
