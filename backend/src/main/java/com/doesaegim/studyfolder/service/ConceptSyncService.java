package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.studyfolder.domain.FolderIndex;
import com.doesaegim.studyfolder.domain.NoteFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 읽은 색인으로 concept 테이블을 맞춘다 (데이터 설계 6절 표). 엔티티 dirty checking만 쓴다. */
@Service
public class ConceptSyncService {

    private static final Logger log = LoggerFactory.getLogger(ConceptSyncService.class);

    static final int NAME_MAX_LENGTH = 200;
    static final int PATH_MAX_LENGTH = 1000;

    private final ConceptRepository repository;

    public ConceptSyncService(ConceptRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void sync(FolderIndex index) {
        if (!index.isFound() || index.filesById().isEmpty()) {
            return; // 폴더에 접근할 수 없으면 아무것도 바꾸지 않는다
        }
        Map<String, Concept> existing = new HashMap<>();
        for (Concept concept : repository.findAllById(index.filesById().keySet())) {
            existing.put(concept.getId(), concept);
        }

        for (Map.Entry<String, List<NoteFile>> entry : index.filesById().entrySet()) {
            String id = entry.getKey();
            List<NoteFile> files = entry.getValue();
            NoteFile first = files.get(0); // 경로 사전순 첫 파일
            Concept concept = existing.get(id);

            if (concept != null) {
                if (concept.getDeleteDt() != null) {
                    // 삭제한 개념의 id를 가진 파일이 학습 폴더에 다시 나타났다(휴지통 복원이든 다른 곳에서 넣었든 구분하지 않는다)
                    concept.revive();
                }
                if (files.size() == 1 && fits(first)) {
                    concept.syncNameAndPath(first.conceptName(), first.relativePath());
                }
                continue;
            }
            if (fits(first)) {
                repository.save(new Concept(id, first.conceptName(), first.relativePath()));
            }
        }
    }

    /** 컬럼 길이를 넘으면 넣을 수 없다. 한 파일 때문에 전체가 실패하지 않게 그 개념만 건너뛴다. */
    private boolean fits(NoteFile file) {
        if (file.conceptName().length() > NAME_MAX_LENGTH || file.relativePath().length() > PATH_MAX_LENGTH) {
            log.warn("개념 이름이나 경로가 너무 길어 concept에 반영하지 않습니다: {}", file.relativePath());
            return false;
        }
        return true;
    }
}
