package com.doesaegim.studyfolder.dto;

import java.util.List;

/** POST /api/study-folder/register 요청. hash는 등록 화면을 열 때 받은 값이다. */
public record RegisterRequest(String path, String hash, List<String> tags) {
}
