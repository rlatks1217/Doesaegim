package com.doesaegim.studyfolder;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/study-folder")
public class StudyFolderController {

    private final StudyFolderService service;

    public StudyFolderController(StudyFolderService service) {
        this.service = service;
    }

    @GetMapping
    public StudyFolderResponse get() {
        return service.get();
    }

    @PostMapping("/refresh")
    public StudyFolderResponse refresh() {
        return service.refresh();
    }
}
