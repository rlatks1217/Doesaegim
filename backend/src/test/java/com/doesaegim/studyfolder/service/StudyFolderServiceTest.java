package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.file.StudyFolderReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StudyFolderServiceTest {

    @TempDir
    Path root;

    AppPathSettingRepository settings = mock(AppPathSettingRepository.class);
    ConceptRepository concepts = mock(ConceptRepository.class);
    ConceptSyncService sync = mock(ConceptSyncService.class);
    StudyFolderReader reader = new StudyFolderReader();
    StudyFolderService service;

    @BeforeEach
    void setUp() {
        service = new StudyFolderService(settings, concepts, reader, sync, mock(ConceptDeleteService.class));
        when(concepts.findByDeleteDtIsNullOrderByIdAsc()).thenReturn(List.of());
    }

    void configure() {
        when(settings.findById(AppPathSetting.SINGLE_ID))
                .thenReturn(Optional.of(new AppPathSetting(root.toString(), null)));
    }

    void write(String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void 설정_행이_없으면_NOT_FOUND이고_빈_배열() {
        when(settings.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.empty());

        StudyFolderResponse response = service.get();

        assertThat(response.folderStatus()).isEqualTo(StudyFolderResponse.FolderStatus.NOT_FOUND);
        assertThat(response.files()).isEmpty();
        assertThat(response.missingConcepts()).isEmpty();
    }

    @Test
    void 폴더에_접근할_수_없으면_NOT_FOUND이고_missing도_비운다() {
        when(settings.findById(AppPathSetting.SINGLE_ID))
                .thenReturn(Optional.of(new AppPathSetting(root.resolve("gone").toString(), null)));
        when(concepts.findByDeleteDtIsNullOrderByIdAsc()).thenReturn(List.of(new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001", "a", "a.md")));

        StudyFolderResponse response = service.get();

        assertThat(response.folderStatus()).isEqualTo(StudyFolderResponse.FolderStatus.NOT_FOUND);
        assertThat(response.missingConcepts()).isEmpty();
    }

    @Test
    void GET은_색인이_있으면_다시_읽지_않고_없으면_한_번_만든다() throws Exception {
        configure();
        write("a.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n");

        service.get();
        write("b.md", "새 파일");
        StudyFolderResponse second = service.get();

        assertThat(second.files()).extracting(StudyFolderResponse.FileItem::path).containsExactly("a.md");
        verify(sync, times(1)).sync(any());
    }

    @Test
    void refresh는_다시_읽고_concept을_맞춘다() throws Exception {
        configure();
        write("a.md", "본문");
        service.get();
        write("b.md", "본문");

        StudyFolderResponse response = service.refresh();

        assertThat(response.files()).extracting(StudyFolderResponse.FileItem::path).containsExactly("a.md", "b.md");
        verify(sync, times(2)).sync(any());
    }

    @Test
    void DB_반영이_실패하면_예전_목록을_버리고_다음_GET이_다시_읽는다() throws Exception {
        configure();
        write("old.md", "본문");
        assertThat(service.get().files()).hasSize(1);

        write("new.md", "본문");
        org.mockito.Mockito.doThrow(new IllegalStateException("db down")).when(sync).sync(any());
        org.assertj.core.api.Assertions.assertThatThrownBy(service::refresh).isInstanceOf(IllegalStateException.class);
        // 예전 목록(old.md 하나)을 돌려주지 않는다. 다시 읽기를 시도하고, 여전히 실패하면 오류다.
        org.assertj.core.api.Assertions.assertThatThrownBy(service::get).isInstanceOf(IllegalStateException.class);

        org.mockito.Mockito.doNothing().when(sync).sync(any());
        assertThat(service.get().files()).hasSize(2);
    }

    @Test
    void 응답_항목과_conflictPaths와_missingConcepts() throws Exception {
        configure();
        write("a/하나.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\ntags: [Java, 동시성]\n---\n");
        write("b/둘.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\ntags: [Java]\n---\n");
        write("c/외부.md", "---\nid: abc\n---\n");
        write("d/없음.md", "본문");
        when(concepts.findByDeleteDtIsNullOrderByIdAsc()).thenReturn(List.of(
                new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0003", "JPA N+1 문제", "jpa/JPA N+1 문제.md"),
                new Concept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "하나", "a/하나.md")));

        StudyFolderResponse response = service.refresh();

        assertThat(response.folderStatus()).isEqualTo(StudyFolderResponse.FolderStatus.OK);
        List<StudyFolderResponse.FileItem> files = response.files();
        assertThat(files).extracting(StudyFolderResponse.FileItem::path)
                .containsExactly("a/하나.md", "b/둘.md", "c/외부.md", "d/없음.md");
        assertThat(files.get(0).conflictPaths()).containsExactly("b/둘.md");
        assertThat(files.get(1).conflictPaths()).containsExactly("a/하나.md");
        assertThat(files.get(2).state()).isEqualTo(NoteState.FOREIGN_ID);
        assertThat(files.get(2).id()).isNull();
        assertThat(files.get(2).conflictPaths()).isEmpty();
        assertThat(files.get(3).state()).isEqualTo(NoteState.UNREGISTERED);
        assertThat(response.missingConcepts()).hasSize(1);
        assertThat(response.missingConcepts().get(0).id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0003");
        assertThat(response.missingConcepts().get(0).lastKnownPath()).isEqualTo("jpa/JPA N+1 문제.md");
    }

    @Test
    void 설정_행이_없어도_동기화는_NOT_FOUND_색인으로_호출되어_아무것도_바꾸지_않는다() {
        when(settings.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.empty());

        service.refresh();

        verify(sync).sync(org.mockito.ArgumentMatchers.argThat(index -> !index.isFound()));
        verify(concepts, never()).saveAll(any());
    }
}
