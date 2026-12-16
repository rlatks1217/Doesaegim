package com.doesaegim.setting.domain;

import com.doesaegim.setting.dto.SettingUpdateRequest;
import com.doesaegim.setting.service.SettingService;

import static org.assertj.core.api.Assertions.assertThat;

import com.doesaegim.common.command.CommandResult;
import com.doesaegim.common.command.CommandRunner;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL에 저장한다. @Transactional이라 테스트 끝에 롤백된다. */
@SpringBootTest
@Transactional
class AppPathSettingRepositoryTest {

    @TestConfiguration
    static class FakeRunnerConfig {
        @Bean
        @Primary
        CommandRunner fakeRunner() {
            return c -> new CommandResult(0, "true\n", false);
        }
    }

    @Autowired
    SettingService service;

    @Autowired
    AppPathSettingRepository repository;

    @TempDir
    Path temp;

    @Test
    void 처음엔_id1로_만들고_두번째는_같은_행을_고친다() throws Exception {
        Path first = Files.createDirectories(temp.resolve("first"));
        Path second = Files.createDirectories(temp.resolve("second"));

        service.update(new SettingUpdateRequest(first.toString(), null));
        repository.flush();
        assertThat(repository.findById(AppPathSetting.SINGLE_ID)).get()
                .extracting(AppPathSetting::getStudyFolderPath).isEqualTo(first.toString());

        service.update(new SettingUpdateRequest(second.toString(), second.toString()));
        repository.flush();

        assertThat(repository.count()).isEqualTo(1);
        AppPathSetting row = repository.findById(AppPathSetting.SINGLE_ID).orElseThrow();
        assertThat(row.getStudyFolderPath()).isEqualTo(second.toString());
        assertThat(row.getProjectPath()).isEqualTo(second.toString());
        assertThat(row.getCreateDt()).isNotNull();
    }
}
