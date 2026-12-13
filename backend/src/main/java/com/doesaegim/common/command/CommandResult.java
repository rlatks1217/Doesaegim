package com.doesaegim.common.command;

/** 외부 명령 실행 결과. 출력은 표준출력과 표준오류를 합친 것이다. */
public record CommandResult(int exitCode, String output, boolean timedOut) {
}
