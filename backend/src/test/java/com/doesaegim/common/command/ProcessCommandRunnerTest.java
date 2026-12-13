package com.doesaegim.common.command;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProcessCommandRunnerTest {

    ProcessCommandRunner runner = new ProcessCommandRunner();

    @Test
    void 출력과_종료코드를_돌려준다() throws IOException {
        CommandResult r = runner.run(List.of("cmd", "/c", "echo hello"));
        assertThat(r.exitCode()).isZero();
        assertThat(r.output().trim()).isEqualTo("hello");
        assertThat(r.timedOut()).isFalse();
    }

    @Test
    void 없는_프로그램은_IOException() {
        assertThatThrownBy(() -> runner.run(List.of("no-such-program-xyz")))
                .isInstanceOf(IOException.class);
    }
}
