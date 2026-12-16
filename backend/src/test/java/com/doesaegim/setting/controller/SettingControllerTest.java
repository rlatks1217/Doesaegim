package com.doesaegim.setting.controller;

import com.doesaegim.setting.dto.SettingResponse;
import com.doesaegim.setting.dto.SettingUpdateResponse;
import com.doesaegim.setting.exception.SettingValidationException;
import com.doesaegim.setting.service.SettingService;
import com.doesaegim.studyfolder.service.StudyFolderService;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(SettingController.class)
class SettingControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    SettingService service;

    @MockitoBean
    StudyFolderService studyFolderService;

    @Test
    void PUT_성공_뒤에_학습_폴더를_다시_읽는다() throws Exception {
        when(service.update(any())).thenReturn(new SettingUpdateResponse(List.of()));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studyFolderPath\":\"C:\\\\study\",\"projectPath\":null}"))
                .andExpect(status().isOk());
        verify(studyFolderService).refresh();
    }

    @Test
    void PUT_실패하면_다시_읽지_않는다() throws Exception {
        when(service.update(any())).thenThrow(new SettingValidationException("studyFolderPath", "학습 폴더가 없습니다."));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studyFolderPath\":\"C:\\\\none\",\"projectPath\":null}"))
                .andExpect(status().isBadRequest());
        verify(studyFolderService, never()).refresh();
    }

    @Test
    void 다시_읽기가_실패해도_저장_응답은_성공이다() throws Exception {
        when(service.update(any())).thenReturn(new SettingUpdateResponse(List.of()));
        when(studyFolderService.refresh()).thenThrow(new IllegalStateException("db down"));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studyFolderPath\":\"C:\\\\study\",\"projectPath\":null}"))
                .andExpect(status().isOk());
    }

    @Test
    void GET은_설정과_claudeCode를_돌려준다() throws Exception {
        when(service.get()).thenReturn(new SettingResponse(true, "C:\\study\\notes", null,
                new SettingResponse.ClaudeCodeInfo(true, "2.3.1 (Claude Code)")));
        mvc.perform(get("/api/settings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.studyFolderPath").value("C:\\study\\notes"))
                .andExpect(jsonPath("$.projectPath").isEmpty())
                .andExpect(jsonPath("$.claudeCode.installed").value(true))
                .andExpect(jsonPath("$.claudeCode.version").value("2.3.1 (Claude Code)"));
    }

    @Test
    void PUT_성공은_warnings를_돌려준다() throws Exception {
        when(service.update(any())).thenReturn(new SettingUpdateResponse(List.of("경고")));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studyFolderPath\":\"C:\\\\study\",\"projectPath\":null}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.warnings[0]").value("경고"));
    }

    @Test
    void PUT_실패는_400과_field_message() throws Exception {
        when(service.update(any())).thenThrow(
                new SettingValidationException("studyFolderPath", "학습 폴더가 없습니다."));
        mvc.perform(put("/api/settings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"studyFolderPath\":\"C:\\\\none\",\"projectPath\":null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.field").value("studyFolderPath"))
                .andExpect(jsonPath("$.message").value("학습 폴더가 없습니다."));
    }
}
