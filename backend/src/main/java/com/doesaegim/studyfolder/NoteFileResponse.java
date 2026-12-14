package com.doesaegim.studyfolder;

import java.util.HexFormat;
import java.util.List;

/** 파일 하나의 지금 상태. 앞 7개는 학습 폴더 목록의 파일 항목과 같은 뜻이고, hash는 SHA-256 소문자 16진수 64자다. */
public record NoteFileResponse(
        String path,
        NoteState state,
        String id,
        String conceptName,
        List<String> tags,
        String errorMessage,
        List<String> conflictPaths,
        String hash) {

    static NoteFileResponse of(NoteFile file, List<String> conflictPaths) {
        return new NoteFileResponse(file.relativePath(), file.state(), file.id(), file.conceptName(), file.tags(),
                file.errorMessage(), conflictPaths, hex(file.hash()));
    }

    static String hex(byte[] hash) {
        return hash == null ? null : HexFormat.of().formatHex(hash);
    }
}
