package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.trash.FileTrash;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 기록 삭제의 DB 쪽 (데이터 설계 9절). 메서드 하나가 한 트랜잭션이고, StudyFolderService가 readLock을 잡은 채로 부르므로
 * 커밋까지 락 안에서 끝난다.
 */
@Service
public class ConceptDeleteService {

    private static final Logger log = LoggerFactory.getLogger(ConceptDeleteService.class);

    private final ConceptRepository concepts;
    private final FileTrash trash;

    public ConceptDeleteService(ConceptRepository concepts, FileTrash trash) {
        this.concepts = concepts;
        this.trash = trash;
    }

    /**
     * delete_dt를 먼저 쓰고(flush) 파일을 휴지통으로 보낸다. 휴지통이 실패하면 예외로 트랜잭션을 되돌린다.
     *
     * @param conceptId 이 파일이 쓰는 개념의 id. null이면 파일만 보낸다. 행이 없거나 이미 삭제됐으면 기록하지 않는다.
     */
    @Transactional
    public void deleteFile(Path file, String conceptId) {
        if (conceptId != null) {
            Concept concept = concepts.findById(conceptId).orElse(null);
            if (concept != null && concept.getDeleteDt() == null) {
                concept.markDeleted(LocalDateTime.now());
                concepts.flush();
            }
        }
        try {
            trash.moveToTrash(file);
        } catch (FileTrash.NoRecycleBinException e) {
            log.warn("휴지통을 믿을 수 없는 드라이브라 지우지 않았습니다: {} ({})", file, e.getMessage());
            throw StudyFolderException.conflict(StudyFolderException.NO_RECYCLE_BIN);
        } catch (IOException e) {
            log.warn("휴지통으로 보내지 못했습니다: {}", file, e);
            throw StudyFolderException.conflict(StudyFolderException.TRASH_FAILED);
        }
    }

    /** "기록을 찾을 수 없음" 개념을 정리한다. 행이 없거나 이미 삭제됐으면 404. */
    @Transactional
    public void markDeleted(String conceptId) {
        Concept concept = concepts.findById(conceptId).filter(c -> c.getDeleteDt() == null)
                .orElseThrow(() -> StudyFolderException.notFound(StudyFolderException.CONCEPT_NOT_FOUND));
        concept.markDeleted(LocalDateTime.now());
        concepts.flush();
    }
}
