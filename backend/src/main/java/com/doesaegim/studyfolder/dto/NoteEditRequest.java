package com.doesaegim.studyfolder.dto;

import java.util.List;

/**
 * PUT /api/study-folder/file 요청. hash는 파일을 열 때 받은 값이다.
 * body가 null이면 본문을, tags가 null이면 태그를 건드리지 않는다.
 */
public record NoteEditRequest(String path, String hash, String body, List<String> tags) {
}
