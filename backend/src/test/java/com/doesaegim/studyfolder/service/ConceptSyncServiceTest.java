package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.studyfolder.file.StudyFolderReader;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

/** 실제 MySQL로 6절 표의 각 경우를 확인한다. @Transactional이라 테스트 끝에 롤백된다. */
@SpringBootTest
@Transactional
class ConceptSyncServiceTest {

    @Autowired
    ConceptSyncService sync;

    @Autowired
    ConceptRepository repository;

    @Autowired
    StudyFolderReader reader;

    @TempDir
    Path root;

    void write(String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    String registered(String id) {
        return "---\nid: " + id + "\ntags: [a]\n---\n본문";
    }

    void syncFolder() {
        sync.sync(reader.read(root));
        repository.flush();
    }

    Concept row(String id) {
        return repository.findById(id).orElseThrow();
    }

    @Test
    void 파일이_1개이고_행이_없으면_넣는다() throws Exception {
        write("jpa/JPA N+1 문제.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9101"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9101");
        assertThat(c.getConceptName()).isEqualTo("JPA N+1 문제");
        assertThat(c.getLastKnownPath()).isEqualTo("jpa/JPA N+1 문제.md");
        assertThat(c.getCreateDt()).isNotNull();
        assertThat(c.getUpdateDt()).isNull();
        assertThat(c.getDeleteDt()).isNull();
    }

    @Test
    void 파일이_1개이고_행이_있으면_이름과_경로를_갱신한다() throws Exception {
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9102", "옛 이름", "old/옛 이름.md"));
        write("new/새 이름.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9102"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9102");
        assertThat(c.getConceptName()).isEqualTo("새 이름");
        assertThat(c.getLastKnownPath()).isEqualTo("new/새 이름.md");
        assertThat(c.getUpdateDt()).isNotNull();
    }

    @Test
    void META_ERROR_파일도_이름과_경로를_갱신한다() throws Exception {
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9103", "옛 이름", "old.md"));
        write("sub/깨진 메타.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9103\ntags: [Java, 동시성\n---\n");

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9103");
        assertThat(c.getConceptName()).isEqualTo("깨진 메타");
        assertThat(c.getLastKnownPath()).isEqualTo("sub/깨진 메타.md");
    }

    @Test
    void 이름과_경로가_같으면_update_dt가_바뀌지_않는다() throws Exception {
        write("same.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9104"));
        syncFolder();
        assertThat(row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9104").getUpdateDt()).isNull();

        syncFolder();
        syncFolder();

        assertThat(row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9104").getUpdateDt()).isNull();
    }

    @Test
    void 충돌이면_기존_행은_바꾸지_않는다() throws Exception {
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9105", "원래 이름", "orig/원래 이름.md"));
        write("a/하나.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9105"));
        write("b/둘.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9105"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9105");
        assertThat(c.getConceptName()).isEqualTo("원래 이름");
        assertThat(c.getLastKnownPath()).isEqualTo("orig/원래 이름.md");
        assertThat(c.getUpdateDt()).isNull();
    }

    @Test
    void 충돌이고_새_행이면_경로_사전순_첫_파일_값을_쓴다() throws Exception {
        write("b/둘.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9106"));
        write("a/하나.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9106"));
        write("c/셋.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9106"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9106");
        assertThat(c.getConceptName()).isEqualTo("하나");
        assertThat(c.getLastKnownPath()).isEqualTo("a/하나.md");
    }

    @Test
    void 파일이_없는_행은_그대로_둔다() throws Exception {
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9107", "사라진 개념", "gone/사라진 개념.md"));
        write("other.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9108"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9107");
        assertThat(c.getConceptName()).isEqualTo("사라진 개념");
        assertThat(c.getLastKnownPath()).isEqualTo("gone/사라진 개념.md");
        assertThat(c.getUpdateDt()).isNull();
        assertThat(c.getDeleteDt()).isNull();
    }

    @Test
    void id를_읽을_수_없거나_FOREIGN_ID_파일은_DB에_넣지_않는다() throws Exception {
        long before = repository.count();
        write("foreign.md", "---\nid: 3F2B8C1E-9A4D-4E7B-B1C2-7D9E0F6A9109\ntags: [a]\n---\n");
        write("unregistered.md", "본문");
        write("shape.md", "---\nid: [3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9110]\n---\n");
        Files.write(root.resolve("broken.md"), new byte[] {(byte) 0xC3, (byte) 0x28});

        syncFolder();

        assertThat(repository.count()).isEqualTo(before);
    }

    @Test
    void 학습_폴더에_접근할_수_없으면_아무것도_바꾸지_않는다() throws Exception {
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9111", "이름", "a.md"));
        long before = repository.count();

        sync.sync(reader.read(root.resolve("missing")));
        repository.flush();

        assertThat(repository.count()).isEqualTo(before);
        assertThat(row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9111").getUpdateDt()).isNull();
    }

    @Test
    void delete_dt가_있는_행의_id를_가진_파일이_1개_나타나면_되살리고_이름과_경로를_갱신한다() throws Exception {
        Concept deleted = repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9112", "삭제된 개념", "old.md"));
        markDeleted(deleted);
        write("new/새 이름.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9112"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9112");
        assertThat(c.getDeleteDt()).isNull();
        assertThat(c.getConceptName()).isEqualTo("새 이름");
        assertThat(c.getLastKnownPath()).isEqualTo("new/새 이름.md");
    }

    @Test
    void delete_dt가_있는_행의_id를_가진_파일이_2개_이상이면_되살리되_이름과_경로는_그대로다() throws Exception {
        Concept deleted = repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9116", "삭제된 개념", "old.md"));
        markDeleted(deleted);
        write("a/하나.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9116"));
        write("b/둘.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9116"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9116");
        assertThat(c.getDeleteDt()).isNull();
        assertThat(c.getConceptName()).isEqualTo("삭제된 개념");
        assertThat(c.getLastKnownPath()).isEqualTo("old.md");
    }

    @Test
    void delete_dt가_있는_행의_id를_가진_파일이_없으면_delete_dt를_그대로_둔다() throws Exception {
        Concept deleted = repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9117", "삭제된 개념", "old.md"));
        markDeleted(deleted);
        write("other.md", registered("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9118"));

        syncFolder();

        Concept c = row("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9117");
        assertThat(c.getDeleteDt()).isNotNull();
        assertThat(c.getConceptName()).isEqualTo("삭제된 개념");
        assertThat(c.getLastKnownPath()).isEqualTo("old.md");
    }

    @Test
    void 삭제되지_않은_개념만_id_순으로_조회한다() throws Exception {
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9114", "b", "b.md"));
        repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9113", "a", "a.md"));
        Concept deleted = repository.saveAndFlush(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9115", "d", "d.md"));
        markDeleted(deleted);

        assertThat(repository.findByDeleteDtIsNullOrderByIdAsc()).extracting(Concept::getId)
                .contains("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9113", "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9114")
                .doesNotContain("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a9115")
                .isSorted();
    }

    private void markDeleted(Concept concept) {
        concept.markDeleted(LocalDateTime.now());
        repository.flush();
    }
}
