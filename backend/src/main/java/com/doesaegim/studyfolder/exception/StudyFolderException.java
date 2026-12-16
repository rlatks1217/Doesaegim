package com.doesaegim.studyfolder.exception;

import org.springframework.http.HttpStatus;

/** 학습 폴더 API의 오류. field가 있으면 입력 항목에 대한 오류다(설정 기능의 400 {field,message}와 같은 모양). */
public class StudyFolderException extends RuntimeException {

    public static final String FOLDER_NOT_FOUND = "학습 폴더를 찾을 수 없습니다.";
    public static final String FILE_NOT_FOUND = "파일을 찾을 수 없습니다.";
    public static final String NOT_UNREGISTERED = "아직 등록되지 않은 기록만 등록할 수 있습니다.";
    public static final String HASH_MISMATCH = "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요";
    public static final String DELETE_HASH_MISMATCH = "파일이 바뀌었습니다. 다시 읽은 뒤 삭제하세요";
    public static final String NO_RECYCLE_BIN =
            "학습 폴더가 내장 디스크에 있지 않아(네트워크·USB 등) 휴지통을 쓸 수 없습니다. 탐색기에서 지우세요.";
    public static final String TRASH_FAILED = "휴지통으로 보낼 수 없어 지우지 않았습니다. 다른 프로그램이 파일을 쓰고 있지 않은지 확인하세요.";
    public static final String CONCEPT_NOT_FOUND = "개념을 찾을 수 없습니다.";
    public static final String CONCEPT_HAS_FILE = "이 개념의 파일이 학습 폴더에 있습니다. 새로고침하세요.";
    public static final String UNSAFE_META = "메타정보를 안전하게 쓸 수 없어 저장하지 않았습니다.";
    public static final String WRITE_FAILED = "다른 프로그램이 파일을 쓰고 있습니다. 다시 시도하세요";
    public static final String EDIT_UNREADABLE = "UTF-8 문서가 아니어서 고칠 수 없습니다.";
    public static final String TAGS_NOT_EDITABLE_UNREGISTERED = "이 파일은 태그를 고칠 수 없습니다. 먼저 등록하세요.";
    public static final String TAGS_NOT_EDITABLE_META = "이 파일은 태그를 고칠 수 없습니다. 메타정보를 먼저 바로잡으세요.";
    public static final String BODY_STARTS_WITH_DELIMITER = "본문 맨 앞에 --- 줄을 쓸 수 없습니다.";
    public static final String UNSAFE_BODY = "본문을 안전하게 쓸 수 없어 저장하지 않았습니다.";
    public static final String BODY_CHAR_INVALID = "본문에 UTF-8로 저장할 수 없는 문자가 있습니다.";
    public static final String TAG_INVALID = "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.";
    public static final String TAG_CHAR_INVALID = "태그에 쓸 수 없는 문자가 있습니다.";
    public static final String TAG_REQUIRED = "태그를 1개 이상 입력하세요.";

    private final HttpStatus status;
    private final String field;

    public StudyFolderException(HttpStatus status, String field, String message) {
        super(message);
        this.status = status;
        this.field = field;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getField() {
        return field;
    }

    public static StudyFolderException notFound(String message) {
        return new StudyFolderException(HttpStatus.NOT_FOUND, null, message);
    }

    public static StudyFolderException conflict(String message) {
        return new StudyFolderException(HttpStatus.CONFLICT, null, message);
    }

    public static StudyFolderException badBody(String message) {
        return new StudyFolderException(HttpStatus.BAD_REQUEST, "body", message);
    }

    public static StudyFolderException badTags(String message) {
        return new StudyFolderException(HttpStatus.BAD_REQUEST, "tags", message);
    }
}
