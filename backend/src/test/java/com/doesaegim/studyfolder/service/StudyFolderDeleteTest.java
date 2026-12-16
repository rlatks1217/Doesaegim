package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.file.StudyFolderReader;
import com.doesaegim.studyfolder.trash.FileTrash;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

/**
 * 기록 삭제(DELETE file, DELETE missing-concepts). DB는 목, 파일은 실제 임시 폴더, 휴지통은 가짜(다른 폴더로 옮김)다.
 * 트랜잭션 롤백은 StudyFolderDeleteIntegrationTest에서 실제 MySQL로 확인한다.
 */
class StudyFolderDeleteTest {

    static final String ID = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001";
    static final String OTHER_ID = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002";

    /** 파일을 trash 폴더로 옮긴다. fail이 true면 아무것도 하지 않고 IOException. */
    static class FakeTrash implements FileTrash {
        final Path trashDir;
        boolean fail;
        boolean noRecycleBin;
        int calls;

        FakeTrash(Path trashDir) {
            this.trashDir = trashDir;
        }

        @Override
        public void moveToTrash(Path file) throws IOException {
            calls++;
            if (noRecycleBin) {
                throw new NoRecycleBinException("가짜: 내장 디스크 아님");
            }
            if (fail) {
                throw new IOException("가짜 휴지통 실패");
            }
            Files.createDirectories(trashDir);
            Files.move(file, trashDir.resolve(file.getFileName()));
        }
    }

    @TempDir
    Path base;

    Path root;
    FakeTrash trash;

    AppPathSettingRepository settings = mock(AppPathSettingRepository.class);
    ConceptRepository concepts = mock(ConceptRepository.class);
    ConceptSyncService sync = mock(ConceptSyncService.class);
    StudyFolderService service;

    @BeforeEach
    void setUp() throws Exception {
        root = base.resolve("study");
        Files.createDirectories(root);
        trash = new FakeTrash(base.resolve("trash"));
        service = new StudyFolderService(settings, concepts, new StudyFolderReader(), sync,
                new ConceptDeleteService(concepts, trash));
        when(concepts.findByDeleteDtIsNullOrderByIdAsc()).thenReturn(List.of());
        when(settings.findById(AppPathSetting.SINGLE_ID))
                .thenReturn(Optional.of(new AppPathSetting(root.toString(), null)));
    }

    static String registered(String id) {
        return "---\nid: " + id + "\ntags: [a]\n---\n본문\n";
    }

    void write(String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    String hash(String relative) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(root.resolve(relative))));
    }

    boolean exists(String relative) {
        return Files.exists(root.resolve(relative));
    }

    Concept row(String id) {
        Concept concept = new Concept(id, "개념", "a.md");
        when(concepts.findById(id)).thenReturn(Optional.of(concept));
        return concept;
    }

    List<String> indexedPaths() {
        return service.get().files().stream().map(StudyFolderResponse.FileItem::path).toList();
    }

    interface Action {
        void run() throws Exception;
    }

    static void assertError(Action action, HttpStatus status, String message) {
        StudyFolderException e = null;
        try {
            action.run();
        } catch (StudyFolderException thrown) {
            e = thrown;
        } catch (Exception other) {
            throw new AssertionError(other);
        }
        if (e == null) {
            throw new AssertionError("예외가 나지 않았다");
        }
        assertThat(e.getStatus()).isEqualTo(status);
        assertThat(e.getMessage()).isEqualTo(message);
    }

    // ---- 파일 삭제 ----

    @Test
    void 등록된_파일을_지우면_휴지통으로_가고_delete_dt가_기록되고_색인에서_빠진다() throws Exception {
        write("jpa/기록.md", registered(ID));
        Concept concept = row(ID);
        assertThat(indexedPaths()).containsExactly("jpa/기록.md");

        service.deleteFile("jpa/기록.md", hash("jpa/기록.md"));

        assertThat(exists("jpa/기록.md")).isFalse();
        assertThat(Files.exists(base.resolve("trash").resolve("기록.md"))).isTrue();
        assertThat(concept.getDeleteDt()).isNotNull();
        verify(concepts).flush();
        assertThat(indexedPaths()).isEmpty();
    }

    @Test
    void 해시가_다르면_409이고_파일과_DB는_그대로다() throws Exception {
        write("a.md", registered(ID));
        Concept concept = row(ID);

        assertError(() -> service.deleteFile("a.md", "00"), HttpStatus.CONFLICT,
                "파일이 바뀌었습니다. 다시 읽은 뒤 삭제하세요");
        assertError(() -> service.deleteFile("a.md", null), HttpStatus.CONFLICT,
                "파일이 바뀌었습니다. 다시 읽은 뒤 삭제하세요");

        assertThat(exists("a.md")).isTrue();
        assertThat(concept.getDeleteDt()).isNull();
        assertThat(trash.calls).isZero();
        assertThat(indexedPaths()).containsExactly("a.md");
    }

    @Test
    void 휴지통이_실패하면_409이고_파일은_그대로고_색인도_그대로다() throws Exception {
        write("a.md", registered(ID));
        row(ID);
        String hash = hash("a.md");
        assertThat(indexedPaths()).containsExactly("a.md");
        trash.fail = true;

        assertError(() -> service.deleteFile("a.md", hash), HttpStatus.CONFLICT,
                "휴지통으로 보낼 수 없어 지우지 않았습니다. 다른 프로그램이 파일을 쓰고 있지 않은지 확인하세요.");

        assertThat(exists("a.md")).isTrue();
        assertThat(indexedPaths()).containsExactly("a.md");
    }

    @Test
    void 내장_디스크가_아니면_409이고_파일과_색인은_그대로다() throws Exception {
        write("a.md", registered(ID));
        row(ID);
        String hash = hash("a.md");
        trash.noRecycleBin = true;

        assertError(() -> service.deleteFile("a.md", hash), HttpStatus.CONFLICT,
                "학습 폴더가 내장 디스크에 있지 않아(네트워크·USB 등) 휴지통을 쓸 수 없습니다. 탐색기에서 지우세요.");

        assertThat(exists("a.md")).isTrue();
        assertThat(indexedPaths()).containsExactly("a.md");
        // delete_dt가 되돌려지는지는 실제 DB로 StudyFolderDeleteIntegrationTest에서 본다
    }

    @Test
    void id가_충돌하는_파일을_지우면_delete_dt를_쓰지_않고_남은_파일의_충돌_표시가_풀린다() throws Exception {
        write("a/하나.md", registered(ID));
        write("b/둘.md", registered(ID));
        Concept concept = row(ID);
        assertThat(service.get().files()).allSatisfy(f -> assertThat(f.conflictPaths()).hasSize(1));

        service.deleteFile("a/하나.md", hash("a/하나.md"));

        assertThat(exists("a/하나.md")).isFalse();
        assertThat(concept.getDeleteDt()).isNull();
        verify(concepts, never()).findById(anyString());
        List<StudyFolderResponse.FileItem> files = service.get().files();
        assertThat(files).hasSize(1);
        assertThat(files.get(0).path()).isEqualTo("b/둘.md");
        assertThat(files.get(0).conflictPaths()).isEmpty();
    }

    @Test
    void 등록되지_않은_파일은_파일만_지운다() throws Exception {
        write("a.md", "본문만");
        service.get();

        service.deleteFile("a.md", hash("a.md"));

        assertThat(exists("a.md")).isFalse();
        verify(concepts, never()).findById(anyString());
        assertThat(indexedPaths()).isEmpty();
    }

    @Test
    void FOREIGN_ID_파일은_파일만_지운다() throws Exception {
        write("a.md", "---\nid: C-0007\ntags: [a]\n---\n");
        assertThat(service.get().files().get(0).state()).isEqualTo(NoteState.FOREIGN_ID);

        service.deleteFile("a.md", hash("a.md"));

        assertThat(exists("a.md")).isFalse();
        verify(concepts, never()).findById(anyString());
    }

    @Test
    void META_ERROR_파일이라도_id를_읽을_수_있으면_개념도_삭제_표시한다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: [Java, 동시성\n---\n");
        Concept concept = row(ID);
        assertThat(service.get().files().get(0).state()).isEqualTo(NoteState.META_ERROR);

        service.deleteFile("a.md", hash("a.md"));

        assertThat(exists("a.md")).isFalse();
        assertThat(concept.getDeleteDt()).isNotNull();
    }

    @Test
    void META_ERROR_파일의_id를_읽을_수_없으면_파일만_지운다() throws Exception {
        write("a.md", "---\nid: [" + ID + "]\ntags: [a]\n---\n");
        assertThat(service.get().files().get(0).state()).isEqualTo(NoteState.META_ERROR);
        assertThat(service.get().files().get(0).id()).isNull();

        service.deleteFile("a.md", hash("a.md"));

        assertThat(exists("a.md")).isFalse();
        verify(concepts, never()).findById(anyString());
    }

    @Test
    void 행이_이미_삭제됐으면_delete_dt를_다시_쓰지_않는다() throws Exception {
        write("a.md", registered(ID));
        Concept concept = row(ID);
        java.time.LocalDateTime earlier = java.time.LocalDateTime.of(2020, 1, 1, 0, 0);
        concept.markDeleted(earlier);

        service.deleteFile("a.md", hash("a.md"));

        assertThat(exists("a.md")).isFalse();
        assertThat(concept.getDeleteDt()).isEqualTo(earlier);
    }

    @Test
    void 학습_폴더_밖_경로와_없는_파일은_404다() throws Exception {
        write("a.md", registered(ID));
        Files.write(base.resolve("outside.md"), "x".getBytes(StandardCharsets.UTF_8));

        assertError(() -> service.deleteFile("../outside.md", "00"), HttpStatus.NOT_FOUND, "파일을 찾을 수 없습니다.");
        assertError(() -> service.deleteFile("nope.md", "00"), HttpStatus.NOT_FOUND, "파일을 찾을 수 없습니다.");

        assertThat(Files.exists(base.resolve("outside.md"))).isTrue();
        assertThat(trash.calls).isZero();
    }

    @Test
    void 학습_폴더가_없으면_404다() {
        Path missing = base.resolve("missing");
        when(settings.findById(AppPathSetting.SINGLE_ID))
                .thenReturn(Optional.of(new AppPathSetting(missing.toString(), null)));

        assertError(() -> service.deleteFile("a.md", "00"), HttpStatus.NOT_FOUND, "학습 폴더를 찾을 수 없습니다.");
        assertError(() -> service.deleteMissingConcept(ID), HttpStatus.NOT_FOUND, "개념을 찾을 수 없습니다.");
    }

    // ---- 기록을 찾을 수 없음 개념 정리 ----

    @Test
    void 파일이_없는_개념을_정리하면_delete_dt가_기록된다() throws Exception {
        write("other.md", registered(OTHER_ID));
        Concept concept = row(ID);

        service.deleteMissingConcept(ID);

        assertThat(concept.getDeleteDt()).isNotNull();
        verify(concepts).flush();
    }

    @Test
    void 개념의_파일이_폴더에_있으면_409이고_바꾸지_않는다() throws Exception {
        write("a.md", registered(ID));
        Concept concept = row(ID);

        assertError(() -> service.deleteMissingConcept(ID), HttpStatus.CONFLICT,
                "이 개념의 파일이 학습 폴더에 있습니다. 새로고침하세요.");

        assertThat(concept.getDeleteDt()).isNull();
    }

    @Test
    void 행이_없거나_이미_삭제된_개념은_404다() throws Exception {
        write("other.md", registered(OTHER_ID));
        when(concepts.findById(ID)).thenReturn(Optional.empty());
        assertError(() -> service.deleteMissingConcept(ID), HttpStatus.NOT_FOUND, "개념을 찾을 수 없습니다.");

        Concept deleted = row(OTHER_ID + "x");
        deleted.markDeleted(java.time.LocalDateTime.now());
        assertError(() -> service.deleteMissingConcept(OTHER_ID + "x"), HttpStatus.NOT_FOUND, "개념을 찾을 수 없습니다.");
    }
}
