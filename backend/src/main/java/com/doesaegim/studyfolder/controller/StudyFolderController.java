package com.doesaegim.studyfolder.controller;

import com.doesaegim.studyfolder.dto.NoteEditRequest;
import com.doesaegim.studyfolder.dto.NoteFileResponse;
import com.doesaegim.studyfolder.dto.RegisterFormResponse;
import com.doesaegim.studyfolder.dto.RegisterRequest;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.dto.TagsResponse;
import com.doesaegim.studyfolder.service.StudyFolderService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    /** 파일 화면을 열 때. 그 파일 하나만 다시 읽는다. */
    @GetMapping("/file")
    public NoteFileResponse file(@RequestParam("path") String path) {
        return service.getFile(path);
    }

    /** 고치기 화면의 태그 자동완성 후보. 지금 색인에서 만든다. */
    @GetMapping("/tags")
    public TagsResponse tags() {
        return service.tags();
    }

    /** 고치기 저장. body·tags 중 null인 것은 건드리지 않는다. */
    @PutMapping("/file")
    public NoteFileResponse edit(@RequestBody NoteEditRequest request) {
        return service.edit(request);
    }

    /** 등록 버튼을 누를 때. 폴더 전체를 다시 읽고 미리 채운 값을 돌려준다. */
    @GetMapping("/register-form")
    public RegisterFormResponse registerForm(@RequestParam("path") String path) {
        return service.registerForm(path);
    }

    /** 파일을 휴지통으로 보낸다. 해당하면 개념도 삭제 표시한다. */
    @DeleteMapping("/file")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFile(@RequestParam("path") String path, @RequestParam("hash") String hash) {
        service.deleteFile(path, hash);
    }

    /** "기록을 찾을 수 없음" 개념을 정리한다. */
    @DeleteMapping("/missing-concepts/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMissingConcept(@PathVariable("id") String id) {
        service.deleteMissingConcept(id);
    }

    @PostMapping("/register")
    public NoteFileResponse register(@RequestBody RegisterRequest request) {
        return service.register(request);
    }
}
