package com.doesaegim.studyfolder;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
