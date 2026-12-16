package com.doesaegim.setting.exception;

import com.doesaegim.setting.dto.SettingErrorResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class SettingExceptionHandler {

    @ExceptionHandler(SettingValidationException.class)
    public ResponseEntity<SettingErrorResponse> handle(SettingValidationException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .body(new SettingErrorResponse(e.getField(), e.getMessage()));
    }
}
