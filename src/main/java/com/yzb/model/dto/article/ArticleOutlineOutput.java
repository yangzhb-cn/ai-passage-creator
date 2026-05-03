package com.yzb.model.dto.article;

import java.util.List;

/**
 * 大纲 Agent 的结构化输出。
 */
public class ArticleOutlineOutput {

    public String selectedMainTitle;

    public String selectedSubTitle;

    public List<OutlineSectionOutput> sections;

    public ArticleOutlineOutput() {
    }
}
