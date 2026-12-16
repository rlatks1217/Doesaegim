package com.doesaegim.studyfolder.trash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.doesaegim.common.command.CommandResult;
import com.doesaegim.common.command.CommandRunner;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 드라이브 확인만 시험한다. 실제 휴지통(Desktop.moveToTrash)은 부르지 않는다. */
class DesktopFileTrashTest {

    static class FakeRunner implements CommandRunner {
        final List<List<String>> calls = new ArrayList<>();
        CommandResult result;
        IOException error;

        @Override
        public CommandResult run(List<String> command) throws IOException {
            calls.add(command);
            if (error != null) {
                throw error;
            }
            return result;
        }
    }

    final FakeRunner runner = new FakeRunner();
    final DesktopFileTrash trash = new DesktopFileTrash(runner);

    @Test
    void 내장_디스크면_통과하고_그_드라이브를_묻는다() {
        runner.result = new CommandResult(0, "Fixed\r\n", false);

        assertThatCode(() -> trash.requireFixedDrive(Path.of("C:\\study\\a.md"))).doesNotThrowAnyException();
        assertThat(String.join(" ", runner.calls.get(0))).contains("DriveInfo]::new('C:\\')");
    }

    @Test
    void 네트워크_USB_드라이브는_막는다() {
        for (String type : List.of("Network", "Removable", "CDRom", "Unknown", "")) {
            runner.result = new CommandResult(0, type + "\n", false);
            assertThatThrownBy(() -> trash.requireFixedDrive(Path.of("Z:\\study\\a.md")))
                    .isInstanceOf(FileTrash.NoRecycleBinException.class);
        }
    }

    @Test
    void UNC_경로는_명령을_부르지_않고_막는다() {
        assertThatThrownBy(() -> trash.requireFixedDrive(Path.of("\\\\server\\share\\study\\a.md")))
                .isInstanceOf(FileTrash.NoRecycleBinException.class);
        assertThat(runner.calls).isEmpty();
    }

    @Test
    void 확인하지_못하면_막는다() {
        runner.result = new CommandResult(1, "error", false);
        assertThatThrownBy(() -> trash.requireFixedDrive(Path.of("C:\\a.md")))
                .isInstanceOf(FileTrash.NoRecycleBinException.class);

        runner.result = new CommandResult(0, "", true);
        assertThatThrownBy(() -> trash.requireFixedDrive(Path.of("C:\\a.md")))
                .isInstanceOf(FileTrash.NoRecycleBinException.class);

        runner.error = new IOException("powershell 없음");
        assertThatThrownBy(() -> trash.requireFixedDrive(Path.of("C:\\a.md")))
                .isInstanceOf(FileTrash.NoRecycleBinException.class);
    }

    @Test
    void 아주_긴_경로는_드라이브를_묻기_전에_막는다() {
        Path longPath = Path.of("C:\\" + "a".repeat(300) + ".md");

        assertThatThrownBy(() -> trash.moveToTrash(longPath)).isInstanceOf(IOException.class)
                .isNotInstanceOf(FileTrash.NoRecycleBinException.class);
        assertThat(runner.calls).isEmpty();
    }
}
