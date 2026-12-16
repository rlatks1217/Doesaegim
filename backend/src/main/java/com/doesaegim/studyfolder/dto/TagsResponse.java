package com.doesaegim.studyfolder.dto;

import java.util.List;

/** GET /api/study-folder/tags 응답. 태그 자동완성 후보(register-form의 tagSuggestions와 같은 값). */
public record TagsResponse(List<String> tags) {
}
