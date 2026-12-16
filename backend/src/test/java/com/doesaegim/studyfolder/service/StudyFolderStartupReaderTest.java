package com.doesaegim.studyfolder.service;

import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

class StudyFolderStartupReaderTest {

    AppPathSettingRepository settings = mock(AppPathSettingRepository.class);
    StudyFolderService service = mock(StudyFolderService.class);
    StudyFolderStartupReader startup = new StudyFolderStartupReader(settings, service);

    @Test
    void 설정_행이_있으면_읽는다() {
        when(settings.existsById(AppPathSetting.SINGLE_ID)).thenReturn(true);
        startup.onReady();
        verify(service).refresh();
    }

    @Test
    void 설정_행이_없으면_읽지_않는다() {
        when(settings.existsById(AppPathSetting.SINGLE_ID)).thenReturn(false);
        startup.onReady();
        verify(service, never()).refresh();
    }

    @Test
    void 읽다가_실패해도_서버_시작을_막지_않는다() {
        when(settings.existsById(AppPathSetting.SINGLE_ID)).thenReturn(true);
        when(service.refresh()).thenThrow(new IllegalStateException("db down"));
        startup.onReady();
    }
}
