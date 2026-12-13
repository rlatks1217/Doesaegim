package com.doesaegim.common.command;

import java.io.IOException;
import java.util.List;

/** 외부 명령(git, claude) 실행을 모아 둔 곳. 테스트에서 가짜로 바꾼다. */
public interface CommandRunner {

    /**
     * @throws IOException 명령을 시작하지 못했을 때(프로그램이 없는 경우 등)
     */
    CommandResult run(List<String> command) throws IOException;
}
