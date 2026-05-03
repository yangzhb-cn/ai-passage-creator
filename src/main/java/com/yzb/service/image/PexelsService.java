package com.yzb.service.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.yzb.config.PexelsConfig;
import com.yzb.exception.ErrorCode;
import com.yzb.exception.ThrowUtils;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.stereotype.Service;

import java.io.IOException;

/**
 * @author yangzhibin
 * @date 2026/5/4 03:23
 * @description Pexels 图片检索服务。
 */
@Service
public class PexelsService {

    private static final String PEXELS_SEARCH_URL = "https://api.pexels.com/v1/search";

    private final PexelsConfig pexelsConfig;
    private final ObjectMapper objectMapper;
    private final OkHttpClient httpClient = new OkHttpClient();

    public PexelsService(PexelsConfig pexelsConfig, ObjectMapper objectMapper) {
        this.pexelsConfig = pexelsConfig;
        this.objectMapper = objectMapper;
    }

    /**
     * 根据英文关键词搜索一张横图。
     */
    public String searchImage(String keywords) {
        ThrowUtils.throwIf(keywords == null || keywords.isBlank(),
                ErrorCode.PARAMS_ERROR,
                "keywords 不能为空");

        ThrowUtils.throwIf(pexelsConfig.getApiKey() == null || pexelsConfig.getApiKey().isBlank(),
                ErrorCode.OPERATION_ERROR,
                "Pexels API Key 未配置");

        HttpUrl url = HttpUrl.parse(PEXELS_SEARCH_URL).newBuilder()
                .addQueryParameter("query", keywords)
                .addQueryParameter("per_page", "1")
                .addQueryParameter("orientation", "landscape")
                .build();

        Request request = new Request.Builder()
                .url(url)
                .addHeader("Authorization", pexelsConfig.getApiKey())
                .build();

        try (Response response = httpClient.newCall(request).execute()) {
            ThrowUtils.throwIf(!response.isSuccessful(),
                    ErrorCode.OPERATION_ERROR,
                    "Pexels API 调用失败：" + response.code());

            String body = response.body().string();
            JsonNode root = objectMapper.readTree(body);
            JsonNode photos = root.get("photos");

            if (photos == null || photos.isEmpty()) {
                return null;
            }

            return photos.get(0).get("src").get("large").asText();
        } catch (IOException e) {
            throw new IllegalStateException("Pexels API 调用异常", e);
        }
    }
}
