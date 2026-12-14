package com.doesaegim.studyfolder;

import com.doesaegim.concept.Concept;
import com.doesaegim.concept.ConceptRepository;
import com.doesaegim.setting.AppPathSetting;
import com.doesaegim.setting.AppPathSettingRepository;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.springframework.stereotype.Service;

/**
 * 메모리 색인을 들고 있고, 다시 읽을 때 concept을 맞춘다.
 * 파일 읽기는 트랜잭션 밖에서 하고, DB 맞추기만 ConceptSyncService의 트랜잭션에서 한다.
 */
@Service
public class StudyFolderService {

    private final AppPathSettingRepository settings;
    private final ConceptRepository concepts;
    private final StudyFolderReader reader;
    private final ConceptSyncService conceptSync;

    private final AtomicReference<FolderIndex> current = new AtomicReference<>();
    /** 폴더를 동시에 두 번 읽지 않게 한다. */
    private final Object readLock = new Object();

    public StudyFolderService(AppPathSettingRepository settings, ConceptRepository concepts,
                              StudyFolderReader reader, ConceptSyncService conceptSync) {
        this.settings = settings;
        this.concepts = concepts;
        this.reader = reader;
        this.conceptSync = conceptSync;
    }

    /** 지금 색인을 돌려준다. 다시 읽지 않는다. 한 번도 만들지 않았으면 이때 만든다. */
    public StudyFolderResponse get() {
        FolderIndex index = current.get();
        if (index == null) {
            synchronized (readLock) {
                index = current.get();
                if (index == null) {
                    index = reload();
                }
            }
        }
        return toResponse(index);
    }

    /** 다시 읽고 concept을 맞춘 뒤 새 결과를 돌려준다. */
    public StudyFolderResponse refresh() {
        synchronized (readLock) {
            return toResponse(reload());
        }
    }

    private FolderIndex reload() {
        FolderIndex index = settings.findById(AppPathSetting.SINGLE_ID)
                .map(s -> reader.read(toPath(s.getStudyFolderPath())))
                .orElseGet(FolderIndex::notFound);
        try {
            conceptSync.sync(index);
        } catch (RuntimeException e) {
            // DB에 반영하지 못하면 예전 목록도 버린다. 다음 GET이 다시 읽고 다시 반영을 시도한다.
            current.set(null);
            throw e;
        }
        current.set(index); // 통째로 바꿔 끼운다
        return index;
    }

    private static Path toPath(String value) {
        try {
            return Path.of(value);
        } catch (InvalidPathException e) {
            return null;
        }
    }

    private StudyFolderResponse toResponse(FolderIndex index) {
        if (!index.isFound()) {
            return StudyFolderResponse.notFound();
        }
        List<StudyFolderResponse.FileItem> files = new ArrayList<>();
        for (NoteFile file : index.files()) {
            files.add(new StudyFolderResponse.FileItem(file.relativePath(), file.state(), file.id(),
                    file.conceptName(), file.tags(), file.errorMessage(), conflictPaths(index, file)));
        }
        List<StudyFolderResponse.MissingConcept> missing = new ArrayList<>();
        for (Concept concept : concepts.findByDeleteDtIsNullOrderByIdAsc()) {
            if (!index.filesById().containsKey(concept.getId())) {
                missing.add(new StudyFolderResponse.MissingConcept(concept.getId(), concept.getConceptName(),
                        concept.getLastKnownPath()));
            }
        }
        return new StudyFolderResponse(StudyFolderResponse.FolderStatus.OK, files, missing);
    }

    private static List<String> conflictPaths(FolderIndex index, NoteFile file) {
        if (file.id() == null) {
            return List.of();
        }
        return index.filesById().get(file.id()).stream()
                .map(NoteFile::relativePath)
                .filter(path -> !path.equals(file.relativePath()))
                .toList();
    }
}
