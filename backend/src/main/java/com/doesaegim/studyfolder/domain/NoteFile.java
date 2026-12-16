package com.doesaegim.studyfolder.domain;

import java.util.List;

/**
 * 메모리 색인의 파일 한 줄.
 *
 * @param relativePath 학습 폴더 기준 상대 경로, 구분자 '/'
 * @param id           형식에 맞는 id일 때만 값이 있다. FOREIGN_ID, id 없음, 읽을 수 없으면 null
 * @param conceptName  파일 이름에서 .md를 뺀 값(NFC). 모든 파일에 있다
 * @param hash         파일 원본 바이트 전체의 SHA-256. 읽기에 실패한 파일은 null
 */
public record NoteFile(
        String relativePath,
        NoteState state,
        String id,
        String conceptName,
        List<String> tags,
        byte[] hash,
        String errorMessage) {
}
