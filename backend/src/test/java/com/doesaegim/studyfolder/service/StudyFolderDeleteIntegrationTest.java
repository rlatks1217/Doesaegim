package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.file.StudyFolderReader;
import com.doesaegim.studyfolder.trash.FileTrash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * 실제 MySQL로 delete_dt 기록과 휴지통 보내기가 한 트랜잭션인지 확인한다. 커밋·롤백을 보려면 테스트를 트랜잭션으로 감쌀 수 없어서
 * 쓴 행은 직접 지운다. 학습 폴더 설정은 건드리지 않도록 설정 저장소만 목으로 바꾼 서비스를 따로 만든다.
 * 휴지통은 가짜다(실제 휴지통을 채우지 않는다).
 */
@SpringBootTest
class StudyFolderDeleteIntegrationTest {

    static final String ID = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a7701";

    @MockitoBean
    FileTrash trash;

    @Autowired
    ConceptRepository concepts;

    @Autowired
    ConceptSyncService sync;

    @Autowired
    ConceptDeleteService conceptDelete;

    @TempDir
    Path root;

    @AfterEach
    void cleanUp() {
        concepts.deleteById(ID);
    }

    StudyFolderService serviceForRoot() {
        AppPathSettingRepository settings = mock(AppPathSettingRepository.class);
        when(settings.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.of(new AppPathSetting(root.toString(), null)));
        return new StudyFolderService(settings, concepts, new StudyFolderReader(), sync, conceptDelete);
    }

    String write() throws Exception {
        byte[] bytes = ("---\nid: " + ID + "\ntags: [a]\n---\n본문\n").getBytes(StandardCharsets.UTF_8);
        Files.write(root.resolve("기록.md"), bytes);
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    @Test
    void 휴지통이_실패하면_delete_dt_기록이_롤백되고_파일은_그대로다() throws Exception {
        StudyFolderService service = serviceForRoot();
        String hash = write();
        service.refresh(); // concept 행이 생긴다(커밋됨)
        assertThat(concepts.findById(ID).orElseThrow().getDeleteDt()).isNull();
        doThrow(new IOException("가짜 실패")).when(trash).moveToTrash(any());

        StudyFolderException e = null;
        try {
            service.deleteFile("기록.md", hash);
        } catch (StudyFolderException thrown) {
            e = thrown;
        }

        assertThat(e).isNotNull();
        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(Files.exists(root.resolve("기록.md"))).isTrue();
        assertThat(concepts.findById(ID).orElseThrow().getDeleteDt()).isNull(); // 새 조회: 롤백됐다
        assertThat(service.get().files()).hasSize(1);
    }

    @Test
    void 성공하면_delete_dt가_커밋되고_파일이_휴지통으로_간다() throws Exception {
        StudyFolderService service = serviceForRoot();
        String hash = write();
        service.refresh();
        Path trashed = root.getParent().resolve("trashed-" + System.nanoTime() + ".md");
        doAnswer(invocation -> {
            Files.move(invocation.<Path>getArgument(0), trashed);
            return null;
        }).when(trash).moveToTrash(any());

        try {
            service.deleteFile("기록.md", hash);

            assertThat(Files.exists(root.resolve("기록.md"))).isFalse();
            Concept row = concepts.findById(ID).orElseThrow();
            assertThat(row.getDeleteDt()).isNotNull();
            assertThat(service.get().files()).isEmpty();
            assertThat(service.get().missingConcepts()).extracting(StudyFolderResponse.MissingConcept::id)
                    .doesNotContain(ID); // 삭제된 개념은 "기록을 찾을 수 없음"에도 안 보인다
        } finally {
            Files.deleteIfExists(trashed);
        }
    }
}
