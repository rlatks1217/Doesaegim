package com.doesaegim.concept;

import com.doesaegim.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 등록된 개념. id는 파일 front matter의 id 값이다(예: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34). */
@Entity
@Table(name = "concept")
public class Concept extends BaseTimeEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "concept_name", nullable = false, length = 200)
    private String conceptName;

    @Column(name = "last_known_path", nullable = false, length = 1000)
    private String lastKnownPath;

    @Column(name = "delete_dt")
    private LocalDateTime deleteDt;

    protected Concept() {
    }

    public Concept(String id, String conceptName, String lastKnownPath) {
        this.id = id;
        this.conceptName = conceptName;
        this.lastKnownPath = lastKnownPath;
    }

    /** 파일에서 읽은 이름과 경로로 맞춘다. 값이 같으면 아무것도 바꾸지 않아 update_dt도 그대로다. */
    public void syncNameAndPath(String conceptName, String lastKnownPath) {
        if (!this.conceptName.equals(conceptName)) {
            this.conceptName = conceptName;
        }
        if (!this.lastKnownPath.equals(lastKnownPath)) {
            this.lastKnownPath = lastKnownPath;
        }
    }

    public String getId() {
        return id;
    }

    public String getConceptName() {
        return conceptName;
    }

    public String getLastKnownPath() {
        return lastKnownPath;
    }

    public LocalDateTime getDeleteDt() {
        return deleteDt;
    }
}
