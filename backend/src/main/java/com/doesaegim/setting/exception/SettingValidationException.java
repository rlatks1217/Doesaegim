package com.doesaegim.setting.exception;

/** 설정 검사 실패. 어느 입력(field)이 왜(message) 틀렸는지 담는다. */
public class SettingValidationException extends RuntimeException {

    private final String field;

    public SettingValidationException(String field, String message) {
        super(message);
        this.field = field;
    }

    public String getField() {
        return field;
    }
}
