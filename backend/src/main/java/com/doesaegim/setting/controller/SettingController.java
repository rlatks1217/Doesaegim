package com.doesaegim.setting.controller;

import com.doesaegim.setting.dto.SettingResponse;
import com.doesaegim.setting.dto.SettingUpdateRequest;
import com.doesaegim.setting.dto.SettingUpdateResponse;
import com.doesaegim.setting.service.SettingService;
import com.doesaegim.studyfolder.service.StudyFolderService;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/settings")
public class SettingController {

    private static final Logger log = LoggerFactory.getLogger(SettingController.class);

    private final SettingService settingService;
    private final StudyFolderService studyFolderService;

    public SettingController(SettingService settingService, StudyFolderService studyFolderService) {
        this.settingService = settingService;
        this.studyFolderService = studyFolderService;
    }

    @GetMapping
    public SettingResponse get() {
        return settingService.get();
    }

    @PutMapping
    public SettingUpdateResponse update(@RequestBody SettingUpdateRequest request) {
        SettingUpdateResponse response = settingService.update(request);
        // 설정 저장 트랜잭션은 위에서 커밋됐다. 그 뒤에 학습 폴더를 다시 읽는다.
        try {
            studyFolderService.refresh();
        } catch (RuntimeException e) {
            log.warn("설정은 저장했지만 학습 폴더를 다시 읽지 못했습니다.", e);
        }
        return response;
    }
}
