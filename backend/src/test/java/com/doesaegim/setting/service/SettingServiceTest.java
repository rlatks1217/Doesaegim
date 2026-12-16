package com.doesaegim.setting.service;

import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.setting.dto.SettingResponse;
import com.doesaegim.setting.dto.SettingUpdateRequest;
import com.doesaegim.setting.dto.SettingUpdateResponse;
import com.doesaegim.setting.exception.SettingValidationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.doesaegim.common.command.CommandResult;
import com.doesaegim.common.command.CommandRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

class SettingServiceTest {

    static final String GIT_WARN_STUDY = "학습 폴더가 git으로 관리되지 않습니다. 툴이 파일을 고쳐 쓰므로 되돌릴 수 없습니다.";
    static final String GIT_WARN_PROJECT = "프로젝트 폴더가 git으로 관리되지 않습니다.";
    static final String GIT_WARN_SHALLOW = "프로젝트가 얕게 받은 저장소입니다. 오래된 커밋이 없어 예전 문제가 안 보일 수 있습니다.";

    @TempDir
    Path temp;

    AppPathSettingRepository repository;
    SettingService service;
    /** 옵션별 git 출력. 기본은 모두 "true"가 아님. */
    String workTreeOutput = "true";
    String shallowOutput = "false";
    boolean gitMissing = false;
    List<List<String>> commands = new ArrayList<>();

    @BeforeEach
    void setUp() {
        repository = mock(AppPathSettingRepository.class);
        when(repository.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.empty());
        CommandRunner runner = command -> {
            commands.add(command);
            if (command.get(0).equals("git")) {
                if (gitMissing) {
                    throw new IOException("git not found");
                }
                String option = command.get(command.size() - 1);
                String out = option.equals("--is-shallow-repository") ? shallowOutput : workTreeOutput;
                return new CommandResult(0, out + "\n", false);
            }
            return new CommandResult(1, "", false);
        };
        service = new SettingService(repository, runner);
    }

    Path dir(String name) throws IOException {
        return Files.createDirectories(temp.resolve(name));
    }

    SettingValidationException fail(String study, String project) {
        return org.junit.jupiter.api.Assertions.assertThrows(SettingValidationException.class,
                () -> service.update(new SettingUpdateRequest(study, project)));
    }

    void assertFails(String study, String project, String field, String message) {
        SettingValidationException e = fail(study, project);
        assertThat(e.getField()).isEqualTo(field);
        assertThat(e.getMessage()).isEqualTo(message);
        verify(repository, never()).save(any());
    }

    @Test
    void 학습폴더가_null이면_실패() {
        assertFails(null, null, "studyFolderPath", "학습 폴더 위치를 입력하세요.");
    }

    @Test
    void 학습폴더가_공백뿐이면_실패() {
        assertFails("   ", null, "studyFolderPath", "학습 폴더 위치를 입력하세요.");
    }

    @Test
    void 상대경로면_실패() {
        assertFails("study\\notes", null, "studyFolderPath", "절대 경로를 입력하세요. 예: C:\\study\\notes");
    }

    @Test
    void 경로_형식이_틀리면_실패() {
        assertFails("C:\\a|b", null, "studyFolderPath", "경로 형식이 올바르지 않습니다.");
    }

    @Test
    void 학습폴더가_없으면_실패() {
        assertFails(temp.resolve("none").toString(), null, "studyFolderPath", "학습 폴더가 없습니다.");
    }

    @Test
    void 학습폴더가_파일이면_실패() throws IOException {
        Path file = Files.createFile(temp.resolve("f.txt"));
        assertFails(file.toString(), null, "studyFolderPath", "학습 폴더 위치에 폴더가 아닌 파일이 있습니다.");
    }

    @Test
    void 프로젝트_경로가_상대경로면_실패() throws IOException {
        Path study = dir("study");
        assertFails(study.toString(), "proj", "projectPath", "절대 경로를 입력하세요. 예: C:\\study\\notes");
    }

    @Test
    void 프로젝트_형식이_틀리면_실패() throws IOException {
        Path study = dir("study");
        assertFails(study.toString(), "C:\\a|b", "projectPath", "경로 형식이 올바르지 않습니다.");
    }

    @Test
    void 프로젝트_폴더가_없으면_실패() throws IOException {
        Path study = dir("study");
        assertFails(study.toString(), temp.resolve("noproj").toString(), "projectPath", "프로젝트 폴더가 없습니다.");
    }

    @Test
    void 프로젝트가_파일이면_실패() throws IOException {
        Path study = dir("study");
        Path file = Files.createFile(temp.resolve("p.txt"));
        assertFails(study.toString(), file.toString(), "projectPath", "프로젝트 폴더가 없습니다.");
    }

    @Test
    void 학습폴더_실패가_프로젝트_실패보다_먼저() {
        assertFails(temp.resolve("none").toString(), "proj", "studyFolderPath", "학습 폴더가 없습니다.");
    }

    @Test
    void 프로젝트가_빈_문자열이면_null로_저장() throws IOException {
        Path study = dir("study");
        SettingUpdateResponse res = service.update(new SettingUpdateRequest(study.toString(), "  "));
        ArgumentCaptor<AppPathSetting> captor = ArgumentCaptor.forClass(AppPathSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getProjectPath()).isNull();
        assertThat(res.warnings()).isEmpty();
    }

    @Test
    void 경로를_정리해_저장하고_앞뒤_공백을_뺀다() throws IOException {
        dir("b");
        dir("a");
        Path raw = temp.resolve("a").resolve("..").resolve("b");
        service.update(new SettingUpdateRequest("  " + raw + "  ", null));
        ArgumentCaptor<AppPathSetting> captor = ArgumentCaptor.forClass(AppPathSetting.class);
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getStudyFolderPath())
                .isEqualTo(temp.resolve("b").toAbsolutePath().normalize().toString());
    }

    @Test
    void 이미_행이_있으면_고친다() throws IOException {
        Path study = dir("study");
        AppPathSetting existing = new AppPathSetting("C:\\old", null);
        when(repository.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.of(existing));
        service.update(new SettingUpdateRequest(study.toString(), null));
        assertThat(existing.getStudyFolderPath()).isEqualTo(study.toString());
        verify(repository, never()).save(any());
    }

    @Test
    void 학습폴더가_git이_아니면_경고() throws IOException {
        Path study = dir("study");
        workTreeOutput = "false";
        SettingUpdateResponse res = service.update(new SettingUpdateRequest(study.toString(), null));
        assertThat(res.warnings()).containsExactly(GIT_WARN_STUDY);
        assertThat(commands).hasSize(1);
        assertThat(commands.get(0)).containsExactly("git", "-C", study.toString(), "rev-parse", "--is-inside-work-tree");
    }

    @Test
    void 학습폴더_git_종료코드가_0이_아니어도_경고() throws IOException {
        Path study = dir("study");
        CommandRunner runner = c -> new CommandResult(128, "fatal: not a git repository", false);
        SettingService s = new SettingService(repository, runner);
        assertThat(s.update(new SettingUpdateRequest(study.toString(), null)).warnings())
                .containsExactly(GIT_WARN_STUDY);
    }

    @Test
    void 프로젝트가_git이_아니면_경고() throws IOException {
        Path study = dir("study");
        Path project = dir("proj");
        workTreeOutput = "false";
        SettingUpdateResponse res = service.update(new SettingUpdateRequest(study.toString(), project.toString()));
        assertThat(res.warnings()).containsExactly(GIT_WARN_STUDY, GIT_WARN_PROJECT);
    }

    @Test
    void 프로젝트가_얕은_저장소면_경고() throws IOException {
        Path study = dir("study");
        Path project = dir("proj");
        shallowOutput = "true";
        SettingUpdateResponse res = service.update(new SettingUpdateRequest(study.toString(), project.toString()));
        assertThat(res.warnings()).containsExactly(GIT_WARN_SHALLOW);
    }

    @Test
    void 경고_순서는_학습_프로젝트_얕음() throws IOException {
        Path study = dir("study");
        Path project = dir("proj");
        workTreeOutput = "false";
        shallowOutput = "true";
        SettingUpdateResponse res = service.update(new SettingUpdateRequest(study.toString(), project.toString()));
        assertThat(res.warnings()).containsExactly(GIT_WARN_STUDY, GIT_WARN_PROJECT, GIT_WARN_SHALLOW);
    }

    @Test
    void git을_못_찾으면_경고_하나만_내고_저장은_한다() throws IOException {
        Path study = dir("study");
        Path project = dir("proj");
        gitMissing = true;
        SettingUpdateResponse res = service.update(new SettingUpdateRequest(study.toString(), project.toString()));
        assertThat(res.warnings()).containsExactly("git을 찾을 수 없습니다.");
        assertThat(commands).hasSize(1);
        verify(repository).save(any());
    }

    @Test
    void claude가_설치돼_있으면_버전을_첫_줄로_돌려준다() {
        CommandRunner runner = c -> new CommandResult(0, "  2.3.1 (Claude Code)  \nsecond\n", false);
        SettingService s = new SettingService(repository, runner);
        SettingResponse res = s.get();
        assertThat(res.claudeCode().installed()).isTrue();
        assertThat(res.claudeCode().version()).isEqualTo("2.3.1 (Claude Code)");
        assertThat(res.configured()).isFalse();
        assertThat(res.studyFolderPath()).isNull();
    }

    @Test
    void claude_실행_실패_종료코드_시간초과면_설치_안_됨() {
        List<CommandRunner> runners = List.of(
                c -> { throw new IOException("x"); },
                c -> new CommandResult(1, "not found", false),
                c -> new CommandResult(-1, "", true));
        for (CommandRunner runner : runners) {
            SettingResponse res = new SettingService(repository, runner).get();
            assertThat(res.claudeCode().installed()).isFalse();
            assertThat(res.claudeCode().version()).isNull();
        }
    }

    @Test
    void 행이_있으면_configured_true() {
        when(repository.findById(AppPathSetting.SINGLE_ID))
                .thenReturn(Optional.of(new AppPathSetting("C:\\study\\notes", null)));
        SettingResponse res = service.get();
        assertThat(res.configured()).isTrue();
        assertThat(res.studyFolderPath()).isEqualTo("C:\\study\\notes");
        assertThat(res.projectPath()).isNull();
    }

    @Test
    void 예외는_삼키지_않는다() {
        assertThatThrownBy(() -> service.update(new SettingUpdateRequest("", null)))
                .isInstanceOf(SettingValidationException.class);
    }
}
