package com.doesaegim.setting;

import static org.mockito.ArgumentMatchers.any;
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
