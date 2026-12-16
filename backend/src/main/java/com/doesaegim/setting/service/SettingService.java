package com.doesaegim.setting.service;

import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.setting.dto.SettingResponse;
import com.doesaegim.setting.dto.SettingUpdateRequest;
import com.doesaegim.setting.dto.SettingUpdateResponse;
import com.doesaegim.setting.exception.SettingValidationException;

import com.doesaegim.common.command.CommandResult;
import com.doesaegim.common.command.CommandRunner;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SettingService {

    static final String STUDY = "studyFolderPath";
    static final String PROJECT = "projectPath";

    private final AppPathSettingRepository repository;
    private final CommandRunner commandRunner;

    public SettingService(AppPathSettingRepository repository, CommandRunner commandRunner) {
        this.repository = repository;
        this.commandRunner = commandRunner;
    }

    @Transactional(readOnly = true)
    public SettingResponse get() {
        SettingResponse.ClaudeCodeInfo claude = checkClaudeCode();
        return repository.findById(AppPathSetting.SINGLE_ID)
                .map(s -> new SettingResponse(true, s.getStudyFolderPath(), s.getProjectPath(), claude))
                .orElseGet(() -> new SettingResponse(false, null, null, claude));
    }

    @Transactional
    public SettingUpdateResponse update(SettingUpdateRequest request) {
        String studyRaw = request.studyFolderPath();
        if (studyRaw == null || studyRaw.isBlank()) {
            throw new SettingValidationException(STUDY, "학습 폴더 위치를 입력하세요.");
        }
        Path study = toCleanPath(STUDY, studyRaw);

        if (!Files.exists(study)) {
            throw new SettingValidationException(STUDY, "학습 폴더가 없습니다.");
        }
        if (!Files.isDirectory(study)) {
            throw new SettingValidationException(STUDY, "학습 폴더 위치에 폴더가 아닌 파일이 있습니다.");
        }
        if (!Files.isReadable(study) || !Files.isWritable(study)) {
            throw new SettingValidationException(STUDY, "학습 폴더를 읽거나 쓸 수 없습니다.");
        }

        Path project = null;
        String projectRaw = request.projectPath();
        if (projectRaw != null && !projectRaw.isBlank()) {
            project = toCleanPath(PROJECT, projectRaw);
            if (!Files.isDirectory(project)) {
                throw new SettingValidationException(PROJECT, "프로젝트 폴더가 없습니다.");
            }
        }

        List<String> warnings = checkGit(study, project);

        String studyValue = study.toString();
        String projectValue = project == null ? null : project.toString();
        AppPathSetting setting = repository.findById(AppPathSetting.SINGLE_ID).orElse(null);
        if (setting == null) {
            repository.save(new AppPathSetting(studyValue, projectValue));
        } else {
            setting.changePaths(studyValue, projectValue);
        }
        return new SettingUpdateResponse(warnings);
    }

    private Path toCleanPath(String field, String raw) {
        Path path;
        try {
            path = Path.of(raw.trim());
        } catch (InvalidPathException e) {
            throw new SettingValidationException(field, "경로 형식이 올바르지 않습니다.");
        }
        if (!path.isAbsolute()) {
            throw new SettingValidationException(field, "절대 경로를 입력하세요. 예: C:\\study\\notes");
        }
        return path.toAbsolutePath().normalize();
    }

    private List<String> checkGit(Path study, Path project) {
        List<String> warnings = new ArrayList<>();
        try {
            if (!gitSaysTrue(study, "--is-inside-work-tree")) {
                warnings.add("학습 폴더가 git으로 관리되지 않습니다. 툴이 파일을 고쳐 쓰므로 되돌릴 수 없습니다.");
            }
            if (project != null) {
                if (!gitSaysTrue(project, "--is-inside-work-tree")) {
                    warnings.add("프로젝트 폴더가 git으로 관리되지 않습니다.");
                }
                if (gitSaysTrue(project, "--is-shallow-repository")) {
                    warnings.add("프로젝트가 얕게 받은 저장소입니다. 오래된 커밋이 없어 예전 문제가 안 보일 수 있습니다.");
                }
            }
        } catch (IOException e) {
            return List.of("git을 찾을 수 없습니다.");
        }
        return warnings;
    }

    private boolean gitSaysTrue(Path dir, String option) throws IOException {
        CommandResult result = commandRunner.run(List.of("git", "-C", dir.toString(), "rev-parse", option));
        return !result.timedOut() && "true".equals(result.output().trim());
    }

    private SettingResponse.ClaudeCodeInfo checkClaudeCode() {
        try {
            CommandResult result = commandRunner.run(List.of("cmd", "/c", "claude", "--version"));
            if (result.timedOut() || result.exitCode() != 0) {
                return new SettingResponse.ClaudeCodeInfo(false, null);
            }
            String first = result.output().lines().findFirst().orElse("").trim();
            return new SettingResponse.ClaudeCodeInfo(true, first);
        } catch (IOException e) {
            return new SettingResponse.ClaudeCodeInfo(false, null);
        }
    }
}
