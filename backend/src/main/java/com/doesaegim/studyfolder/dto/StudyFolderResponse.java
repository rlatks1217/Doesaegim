package com.doesaegim.studyfolder.dto;

import com.doesaegim.studyfolder.domain.NoteState;

import java.util.List;

/** GET /api/study-folder, POST /api/study-folder/refresh 응답 (데이터 설계 6절 "API"). */
public record StudyFolderResponse(
        FolderStatus folderStatus,
        List<FileItem> files,
        List<MissingConcept> missingConcepts) {

    public enum FolderStatus {
        OK,
        NOT_FOUND
    }

    public record FileItem(
            String path,
            NoteState state,
            String id,
            String conceptName,
            List<String> tags,
            String errorMessage,
            List<String> conflictPaths) {
    }

    public record MissingConcept(String id, String conceptName, String lastKnownPath) {
    }

    public static StudyFolderResponse notFound() {
        return new StudyFolderResponse(FolderStatus.NOT_FOUND, List.of(), List.of());
    }
}
