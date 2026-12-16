package com.doesaegim.studyfolder.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class StudyFolderExceptionHandler {

    /** field가 없는 오류는 {message}만 내보낸다. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ErrorBody(String field, String message) {
    }

    @ExceptionHandler(StudyFolderException.class)
    public ResponseEntity<ErrorBody> handle(StudyFolderException e) {
        return ResponseEntity.status(e.getStatus()).body(new ErrorBody(e.getField(), e.getMessage()));
    }
}
