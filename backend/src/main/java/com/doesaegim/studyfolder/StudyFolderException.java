package com.doesaegim.studyfolder;

import org.springframework.http.HttpStatus;

/** 학습 폴더 API의 오류. field가 있으면 입력 항목에 대한 오류다(설정 기능의 400 {field,message}와 같은 모양). */
public class StudyFolderException extends RuntimeException {

    static final String FOLDER_NOT_FOUND = "학습 폴더를 찾을 수 없습니다.";
    static final String FILE_NOT_FOUND = "파일을 찾을 수 없습니다.";
    static final String NOT_UNREGISTERED = "아직 등록되지 않은 기록만 등록할 수 있습니다.";
    static final String HASH_MISMATCH = "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요";
    static final String UNSAFE_META = "메타정보를 안전하게 쓸 수 없어 저장하지 않았습니다.";
    static final String WRITE_FAILED = "다른 프로그램이 파일을 쓰고 있습니다. 다시 시도하세요";
    static final String TAG_INVALID = "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.";
    static final String TAG_CHAR_INVALID = "태그에 쓸 수 없는 문자가 있습니다.";
    static final String TAG_REQUIRED = "태그를 1개 이상 입력하세요.";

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

    static StudyFolderException notFound(String message) {
        return new StudyFolderException(HttpStatus.NOT_FOUND, null, message);
    }

    static StudyFolderException conflict(String message) {
        return new StudyFolderException(HttpStatus.CONFLICT, null, message);
    }

    static StudyFolderException badTags(String message) {
        return new StudyFolderException(HttpStatus.BAD_REQUEST, "tags", message);
    }
}
