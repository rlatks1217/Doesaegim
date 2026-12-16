package com.doesaegim.studyfolder.service;

import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 서버가 시작되면 설정 행이 있을 때만 학습 폴더를 읽는다. 테스트에서는 doesaegim.study-folder.read-on-startup=false로 끈다. */
@Component
@ConditionalOnProperty(name = "doesaegim.study-folder.read-on-startup", havingValue = "true", matchIfMissing = true)
public class StudyFolderStartupReader {

    private static final Logger log = LoggerFactory.getLogger(StudyFolderStartupReader.class);

    private final AppPathSettingRepository settings;
    private final StudyFolderService service;

    public StudyFolderStartupReader(AppPathSettingRepository settings, StudyFolderService service) {
        this.settings = settings;
        this.service = service;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        try {
            if (settings.existsById(AppPathSetting.SINGLE_ID)) {
                service.refresh();
            }
        } catch (RuntimeException e) {
            log.warn("시작할 때 학습 폴더를 읽지 못했습니다.", e);
        }
    }
}
