package com.doesaegim.studyfolder.dto;

import com.doesaegim.studyfolder.domain.NoteFile;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.file.NoteText;

import java.util.HexFormat;
import java.util.List;

/**
 * 파일 하나의 지금 상태. 앞 7개는 학습 폴더 목록의 파일 항목과 같은 뜻이고, hash는 SHA-256 소문자 16진수 64자다.
 * body는 BOM과 front matter를 뺀 본문 원문이다(줄바꿈 그대로). 본문의 경계를 정할 수 없으면(UNREADABLE) null이고
 * bodyEditable은 false다.
 */
public record NoteFileResponse(
        String path,
        NoteState state,
        String id,
        String conceptName,
        List<String> tags,
        String errorMessage,
        List<String> conflictPaths,
        String hash,
        String body,
        boolean bodyEditable) {

    /** @param bytes 이 항목을 만든 파일 바이트. 읽지 못했으면 null */
    public static NoteFileResponse of(NoteFile file, List<String> conflictPaths, byte[] bytes) {
        String decoded = file.state() == NoteState.UNREADABLE || bytes == null ? null : NoteText.decode(bytes);
        String body = decoded == null ? null : NoteText.split(decoded).body();
        return new NoteFileResponse(file.relativePath(), file.state(), file.id(), file.conceptName(), file.tags(),
                file.errorMessage(), conflictPaths, hex(file.hash()), body, body != null);
    }

    public static String hex(byte[] hash) {
        return hash == null ? null : HexFormat.of().formatHex(hash);
    }
}
