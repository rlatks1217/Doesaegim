package com.doesaegim.studyfolder.dto;

import java.util.List;

/** 등록 화면에 미리 채울 값 (데이터 설계 8절). */
public record RegisterFormResponse(
        String path,
        String conceptName,
        List<String> tags,
        List<String> tagSuggestions,
        String hash) {
}
