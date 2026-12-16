package com.doesaegim.setting.domain;

import com.doesaegim.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** 학습 폴더와 프로젝트 위치. 행은 늘 하나(id = 1)다. */
@Entity
@Table(name = "app_path_setting")
public class AppPathSetting extends BaseTimeEntity {

    public static final int SINGLE_ID = 1;

    @Id
    private Integer id;

    @Column(name = "study_folder_path", nullable = false, length = 1000)
    private String studyFolderPath;

    @Column(name = "project_path", length = 1000)
    private String projectPath;

    protected AppPathSetting() {
    }

    public AppPathSetting(String studyFolderPath, String projectPath) {
        this.id = SINGLE_ID;
        this.studyFolderPath = studyFolderPath;
        this.projectPath = projectPath;
    }

    public void changePaths(String studyFolderPath, String projectPath) {
        this.studyFolderPath = studyFolderPath;
        this.projectPath = projectPath;
    }

    public Integer getId() {
        return id;
    }

    public String getStudyFolderPath() {
        return studyFolderPath;
    }

    public String getProjectPath() {
        return projectPath;
    }
}
