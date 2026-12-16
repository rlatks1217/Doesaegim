package com.doesaegim.concept.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConceptRepository extends JpaRepository<Concept, String> {

    /** 삭제되지 않은 개념, id 순. */
    List<Concept> findByDeleteDtIsNullOrderByIdAsc();
}
