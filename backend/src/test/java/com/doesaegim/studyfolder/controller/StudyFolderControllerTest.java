package com.doesaegim.studyfolder.controller;

import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.dto.NoteEditRequest;
import com.doesaegim.studyfolder.dto.NoteFileResponse;
import com.doesaegim.studyfolder.dto.RegisterFormResponse;
import com.doesaegim.studyfolder.dto.RegisterRequest;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.dto.TagsResponse;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.service.StudyFolderService;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(StudyFolderController.class)
class StudyFolderControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    StudyFolderService service;

    StudyFolderResponse sample() {
        return new StudyFolderResponse(StudyFolderResponse.FolderStatus.OK,
                List.of(new StudyFolderResponse.FileItem("java/가상 스레드와 플랫폼 스레드의 차이.md", NoteState.REGISTERED,
                                "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "가상 스레드와 플랫폼 스레드의 차이", List.of("Java", "동시성"), null, List.of()),
                        new StudyFolderResponse.FileItem("x/깨짐.md", NoteState.META_ERROR, null, "깨짐", List.of(),
                                "메시지", List.of("y/깨짐.md"))),
                List.of(new StudyFolderResponse.MissingConcept("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0003", "JPA N+1 문제", "jpa/JPA N+1 문제.md")));
    }

    @Test
    void GET은_색인을_API_모양으로_돌려준다() throws Exception {
        when(service.get()).thenReturn(sample());
        mvc.perform(get("/api/study-folder"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folderStatus").value("OK"))
                .andExpect(jsonPath("$.files[0].path").value("java/가상 스레드와 플랫폼 스레드의 차이.md"))
                .andExpect(jsonPath("$.files[0].state").value("REGISTERED"))
                .andExpect(jsonPath("$.files[0].id").value("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007"))
                .andExpect(jsonPath("$.files[0].conceptName").value("가상 스레드와 플랫폼 스레드의 차이"))
                .andExpect(jsonPath("$.files[0].tags[1]").value("동시성"))
                .andExpect(jsonPath("$.files[0].errorMessage").isEmpty())
                .andExpect(jsonPath("$.files[0].conflictPaths").isEmpty())
                .andExpect(jsonPath("$.files[1].state").value("META_ERROR"))
                .andExpect(jsonPath("$.files[1].id").isEmpty())
                .andExpect(jsonPath("$.files[1].errorMessage").value("메시지"))
                .andExpect(jsonPath("$.files[1].conflictPaths[0]").value("y/깨짐.md"))
                .andExpect(jsonPath("$.missingConcepts[0].id").value("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0003"))
                .andExpect(jsonPath("$.missingConcepts[0].conceptName").value("JPA N+1 문제"))
                .andExpect(jsonPath("$.missingConcepts[0].lastKnownPath").value("jpa/JPA N+1 문제.md"));
    }

    @Test
    void POST_refresh도_같은_모양() throws Exception {
        when(service.refresh()).thenReturn(sample());
        mvc.perform(post("/api/study-folder/refresh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folderStatus").value("OK"))
                .andExpect(jsonPath("$.files.length()").value(2));
    }

    static final String HASH = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a08";

    @Test
    void GET_file은_파일_항목에_hash를_붙여_돌려준다() throws Exception {
        when(service.getFile("java/락.md")).thenReturn(new NoteFileResponse("java/락.md", NoteState.REGISTERED,
                "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "락", List.of("Java"), null, List.of("x/락.md"), HASH, "본문\n", true));

        mvc.perform(get("/api/study-folder/file").param("path", "java/락.md"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.path").value("java/락.md"))
                .andExpect(jsonPath("$.state").value("REGISTERED"))
                .andExpect(jsonPath("$.id").value("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007"))
                .andExpect(jsonPath("$.conceptName").value("락"))
                .andExpect(jsonPath("$.tags[0]").value("Java"))
                .andExpect(jsonPath("$.errorMessage").isEmpty())
                .andExpect(jsonPath("$.conflictPaths[0]").value("x/락.md"))
                .andExpect(jsonPath("$.hash").value(HASH))
                .andExpect(jsonPath("$.body").value("본문\n"))
                .andExpect(jsonPath("$.bodyEditable").value(true));
    }

    @Test
    void GET_file은_본문을_정할_수_없으면_body가_null이고_bodyEditable이_false다() throws Exception {
        when(service.getFile("bin.md")).thenReturn(new NoteFileResponse("bin.md", NoteState.UNREADABLE, null, "bin",
                List.of(), "UTF-8 문서가 아니어서 읽을 수 없습니다.", List.of(), HASH, null, false));

        mvc.perform(get("/api/study-folder/file").param("path", "bin.md"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.body").isEmpty())
                .andExpect(jsonPath("$.bodyEditable").value(false));
    }

    @Test
    void GET_tags는_후보를_tags_배열로_돌려준다() throws Exception {
        when(service.tags()).thenReturn(new TagsResponse(List.of("Java", "동시성")));

        mvc.perform(get("/api/study-folder/tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tags[0]").value("Java"))
                .andExpect(jsonPath("$.tags[1]").value("동시성"));
    }

    @Test
    void PUT_file은_요청을_서비스에_넘기고_파일_항목을_돌려준다() throws Exception {
        when(service.edit(new NoteEditRequest("a.md", HASH, "새 본문\n", List.of("Java")))).thenReturn(
                new NoteFileResponse("a.md", NoteState.REGISTERED, "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "a",
                        List.of("Java"), null, List.of(), HASH, "새 본문\n", true));

        mvc.perform(put("/api/study-folder/file").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"" + HASH + "\",\"body\":\"새 본문\\n\",\"tags\":[\"Java\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REGISTERED"))
                .andExpect(jsonPath("$.body").value("새 본문\n"))
                .andExpect(jsonPath("$.bodyEditable").value(true))
                .andExpect(jsonPath("$.hash").value(HASH));
    }

    @Test
    void PUT_file_생략한_body와_tags는_null로_넘긴다() throws Exception {
        when(service.edit(new NoteEditRequest("a.md", HASH, null, null))).thenReturn(
                new NoteFileResponse("a.md", NoteState.UNREGISTERED, null, "a", List.of(), null, List.of(), HASH, "", true));

        mvc.perform(put("/api/study-folder/file").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"" + HASH + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("UNREGISTERED"));
    }

    @Test
    void PUT_file_오류는_register와_같은_모양이다() throws Exception {
        when(service.edit(org.mockito.ArgumentMatchers.any()))
                .thenThrow(StudyFolderException.badTags("태그를 1개 이상 입력하세요."));
        mvc.perform(put("/api/study-folder/file").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"00\",\"tags\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("tags"))
                .andExpect(jsonPath("$.message").value("태그를 1개 이상 입력하세요."));

        org.mockito.Mockito.doThrow(StudyFolderException.conflict("다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요"))
                .when(service).edit(org.mockito.ArgumentMatchers.any());
        mvc.perform(put("/api/study-folder/file").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"00\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요"))
                .andExpect(jsonPath("$.field").doesNotExist());
    }

    @Test
    void GET_file_404는_message만_담는다() throws Exception {
        when(service.getFile("nope.md")).thenThrow(StudyFolderException.notFound("파일을 찾을 수 없습니다."));

        mvc.perform(get("/api/study-folder/file").param("path", "nope.md"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("파일을 찾을 수 없습니다."))
                .andExpect(jsonPath("$.field").doesNotExist());
    }

    @Test
    void GET_register_form은_미리_채운_값과_후보를_돌려준다() throws Exception {
        when(service.registerForm("a.md")).thenReturn(
                new RegisterFormResponse("a.md", "a", List.of("Java"), List.of("Java", "동시성"), HASH));

        mvc.perform(get("/api/study-folder/register-form").param("path", "a.md"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.path").value("a.md"))
                .andExpect(jsonPath("$.conceptName").value("a"))
                .andExpect(jsonPath("$.tags[0]").value("Java"))
                .andExpect(jsonPath("$.tagSuggestions[1]").value("동시성"))
                .andExpect(jsonPath("$.hash").value(HASH));
    }

    @Test
    void GET_register_form_409는_message만_담는다() throws Exception {
        when(service.registerForm("a.md"))
                .thenThrow(StudyFolderException.conflict("아직 등록되지 않은 기록만 등록할 수 있습니다."));

        mvc.perform(get("/api/study-folder/register-form").param("path", "a.md"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("아직 등록되지 않은 기록만 등록할 수 있습니다."))
                .andExpect(jsonPath("$.field").doesNotExist());
    }

    @Test
    void POST_register는_요청_본문을_서비스에_넘기고_파일_항목을_돌려준다() throws Exception {
        when(service.register(new RegisterRequest("a.md", HASH, List.of("Java", "동시성")))).thenReturn(
                new NoteFileResponse("a.md", NoteState.REGISTERED, "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "a",
                        List.of("Java", "동시성"), null, List.of(), HASH, "", true));

        mvc.perform(post("/api/study-folder/register").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"" + HASH + "\",\"tags\":[\"Java\",\"동시성\"]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("REGISTERED"))
                .andExpect(jsonPath("$.id").value("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34"))
                .andExpect(jsonPath("$.tags[1]").value("동시성"))
                .andExpect(jsonPath("$.hash").value(HASH));
    }

    @Test
    void POST_register_태그_오류는_field_tags와_message_400() throws Exception {
        when(service.register(org.mockito.ArgumentMatchers.any()))
                .thenThrow(StudyFolderException.badTags("태그를 1개 이상 입력하세요."));

        mvc.perform(post("/api/study-folder/register").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"" + HASH + "\",\"tags\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("tags"))
                .andExpect(jsonPath("$.message").value("태그를 1개 이상 입력하세요."));
    }

    @Test
    void POST_register_해시_충돌은_409_message() throws Exception {
        when(service.register(org.mockito.ArgumentMatchers.any()))
                .thenThrow(StudyFolderException.conflict("다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요"));

        mvc.perform(post("/api/study-folder/register").contentType("application/json")
                        .content("{\"path\":\"a.md\",\"hash\":\"00\",\"tags\":[\"a\"]}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요"))
                .andExpect(jsonPath("$.field").doesNotExist());
    }

    @Test
    void DELETE_file은_path와_hash를_넘기고_204를_돌려준다() throws Exception {
        mvc.perform(delete("/api/study-folder/file").param("path", "a.md").param("hash", HASH))
                .andExpect(status().isNoContent());
        org.mockito.Mockito.verify(service).deleteFile("a.md", HASH);
    }

    @Test
    void DELETE_file_해시_불일치와_휴지통_실패는_409_message() throws Exception {
        org.mockito.Mockito.doThrow(StudyFolderException.conflict(StudyFolderException.DELETE_HASH_MISMATCH))
                .when(service).deleteFile("a.md", "00");
        mvc.perform(delete("/api/study-folder/file").param("path", "a.md").param("hash", "00"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("파일이 바뀌었습니다. 다시 읽은 뒤 삭제하세요"));

        org.mockito.Mockito.doThrow(StudyFolderException.conflict(StudyFolderException.TRASH_FAILED))
                .when(service).deleteFile("b.md", HASH);
        mvc.perform(delete("/api/study-folder/file").param("path", "b.md").param("hash", HASH))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message")
                        .value("휴지통으로 보낼 수 없어 지우지 않았습니다. 다른 프로그램이 파일을 쓰고 있지 않은지 확인하세요."));
    }

    @Test
    void DELETE_file_없는_파일은_404() throws Exception {
        org.mockito.Mockito.doThrow(StudyFolderException.notFound(StudyFolderException.FILE_NOT_FOUND))
                .when(service).deleteFile("nope.md", HASH);
        mvc.perform(delete("/api/study-folder/file").param("path", "nope.md").param("hash", HASH))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("파일을 찾을 수 없습니다."));
    }

    @Test
    void DELETE_missing_concepts는_204와_404_409를_돌려준다() throws Exception {
        mvc.perform(delete("/api/study-folder/missing-concepts/id-1")).andExpect(status().isNoContent());
        org.mockito.Mockito.verify(service).deleteMissingConcept("id-1");

        org.mockito.Mockito.doThrow(StudyFolderException.notFound(StudyFolderException.CONCEPT_NOT_FOUND))
                .when(service).deleteMissingConcept("id-2");
        mvc.perform(delete("/api/study-folder/missing-concepts/id-2"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("개념을 찾을 수 없습니다."));

        org.mockito.Mockito.doThrow(StudyFolderException.conflict(StudyFolderException.CONCEPT_HAS_FILE))
                .when(service).deleteMissingConcept("id-3");
        mvc.perform(delete("/api/study-folder/missing-concepts/id-3"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("이 개념의 파일이 학습 폴더에 있습니다. 새로고침하세요."));
    }

    @Test
    void 폴더가_없으면_NOT_FOUND와_빈_배열() throws Exception {
        when(service.get()).thenReturn(StudyFolderResponse.notFound());
        mvc.perform(get("/api/study-folder"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folderStatus").value("NOT_FOUND"))
                .andExpect(jsonPath("$.files").isEmpty())
                .andExpect(jsonPath("$.missingConcepts").isEmpty());
    }
}
