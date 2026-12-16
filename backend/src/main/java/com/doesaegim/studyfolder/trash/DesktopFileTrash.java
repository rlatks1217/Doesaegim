package com.doesaegim.studyfolder.trash;

import com.doesaegim.common.command.CommandResult;
import com.doesaegim.common.command.CommandRunner;
import java.awt.Desktop;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Windows 휴지통으로 보낸다. java.awt.Desktop은 headless=false로 띄워야 동작한다(DoesaegimApplication).
 * 만들 때가 아니라 호출할 때만 Desktop을 건드린다.
 * <p>
 * JDK의 Windows 구현은 휴지통이 없는 드라이브(네트워크, USB, 휴지통을 끈 드라이브)에서 묻지 않고 영구 삭제하고 성공을 돌려준다.
 * 그래서 내장 디스크(DriveType Fixed)에서만 보낸다. 내장 디스크에서 사용자가 휴지통을 꺼 둔 경우는 막지 않는다.
 */
@Component
public class DesktopFileTrash implements FileTrash {

    /** JDK의 Windows 구현은 경로를 MAX_PATH(260)에 맞춰 자른다. 잘린 경로가 다른 파일·폴더를 가리킬 수 있어 보내지 않는다. */
    static final int MAX_PATH_LENGTH = 258;

    private static final Pattern DRIVE_ROOT = Pattern.compile("^[A-Za-z]:\\\\$");

    private final CommandRunner commandRunner;

    public DesktopFileTrash(CommandRunner commandRunner) {
        this.commandRunner = commandRunner;
    }

    @Override
    public void moveToTrash(Path file) throws IOException {
        if (file.toString().length() > MAX_PATH_LENGTH) {
            throw new IOException("경로가 너무 길어 휴지통으로 보내지 않습니다: " + file);
        }
        requireFixedDrive(file);
        try {
            if (!Desktop.isDesktopSupported()) {
                throw new IOException("이 환경에서는 휴지통을 쓸 수 없습니다.");
            }
            Desktop desktop = Desktop.getDesktop();
            if (!desktop.isSupported(Desktop.Action.MOVE_TO_TRASH)) {
                throw new IOException("이 환경에서는 휴지통을 쓸 수 없습니다.");
            }
            if (!desktop.moveToTrash(file.toFile())) {
                throw new IOException("휴지통으로 보내지 못했습니다: " + file);
            }
        } catch (RuntimeException e) { // HeadlessException, SecurityException 등
            throw new IOException("휴지통으로 보내지 못했습니다: " + file, e);
        }
        if (Files.exists(file)) {
            throw new IOException("휴지통으로 보낸 뒤에도 파일이 남아 있습니다: " + file);
        }
    }

    /** 드라이브 문자로 시작하고 그 드라이브가 내장 디스크(Fixed)일 때만 통과. 확인하지 못하면 막는다. */
    void requireFixedDrive(Path file) throws NoRecycleBinException {
        Path root = file.getRoot();
        String rootText = root == null ? "" : root.toString();
        if (!DRIVE_ROOT.matcher(rootText).matches()) { // \\server\share 같은 네트워크 경로
            throw new NoRecycleBinException("드라이브 문자로 시작하지 않는 경로입니다: " + file);
        }
        String type;
        try {
            CommandResult result = commandRunner.run(List.of("powershell", "-NoProfile", "-NonInteractive", "-Command",
                    "([System.IO.DriveInfo]::new('" + rootText + "')).DriveType"));
            if (result.timedOut() || result.exitCode() != 0) {
                throw new NoRecycleBinException("드라이브 종류를 확인하지 못했습니다: " + rootText);
            }
            type = result.output().strip();
        } catch (NoRecycleBinException e) {
            throw e;
        } catch (IOException e) {
            throw new NoRecycleBinException("드라이브 종류를 확인하지 못했습니다: " + rootText);
        }
        if (!"Fixed".equals(type)) {
            throw new NoRecycleBinException("내장 디스크가 아닙니다(" + type + "): " + rootText);
        }
    }
}
