package com.doesaegim.studyfolder;

import static org.assertj.core.api.Assertions.assertThat;

import com.doesaegim.concept.Concept;
import com.doesaegim.concept.ConceptRepository;
import com.doesaegim.setting.AppPathSetting;
import com.doesaegim.setting.AppPathSettingRepository;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL로 등록의 concept 행 넣기를 확인한다. @Transactional이라 테스트 끝에 롤백된다. */
@SpringBootTest
@Transactional
class ConceptRegisterIntegrationTest {

    @Autowired
    StudyFolderService service;

    @Autowired
    AppPathSettingRepository settings;

    @Autowired
    ConceptRepository concepts;

    @TempDir
    Path root;

    @Test
    void 등록하면_concept_행이_생기고_폴더를_다시_읽어도_그대로다() throws Exception {
        settings.saveAndFlush(new AppPathSetting(root.toString(), null));
        Files.write(root.resolve("트랜잭션 메모.md"), "# 메모\n".getBytes(StandardCharsets.UTF_8));

        RegisterFormResponse form = service.registerForm("트랜잭션 메모.md");
        NoteFileResponse response = service.register(new RegisterRequest("트랜잭션 메모.md", form.hash(), List.of("Spring")));

        Concept row = concepts.findById(response.id()).orElseThrow();
        assertThat(row.getConceptName()).isEqualTo("트랜잭션 메모");
        assertThat(row.getLastKnownPath()).isEqualTo("트랜잭션 메모.md");
        assertThat(row.getCreateDt()).isNotNull();
        assertThat(row.getDeleteDt()).isNull();

        // 폴더 전체를 다시 읽으면(refresh) 같은 id의 행을 갱신할 뿐 새 행을 만들지 않는다
        long before = concepts.count();
        StudyFolderResponse refreshed = service.refresh();
        assertThat(concepts.count()).isEqualTo(before);
        assertThat(refreshed.files()).hasSize(1);
        assertThat(refreshed.files().get(0).state()).isEqualTo(NoteState.REGISTERED);
        assertThat(refreshed.files().get(0).id()).isEqualTo(response.id());
        assertThat(refreshed.missingConcepts()).extracting(StudyFolderResponse.MissingConcept::id)
                .doesNotContain(response.id());
    }
}
