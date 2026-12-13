package com.doesaegim.concept;

import com.doesaegim.common.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/** 등록된 개념. id는 파일 front matter의 id 값이다(예: c-0007). */
@Entity
@Table(name = "concept")
public class Concept extends BaseTimeEntity {

    @Id
    @Column(length = 20)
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
