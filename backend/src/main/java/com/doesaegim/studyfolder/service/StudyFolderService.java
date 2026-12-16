package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.studyfolder.domain.FolderIndex;
import com.doesaegim.studyfolder.domain.NoteFile;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.dto.NoteEditRequest;
import com.doesaegim.studyfolder.dto.NoteFileResponse;
import com.doesaegim.studyfolder.dto.RegisterFormResponse;
import com.doesaegim.studyfolder.dto.RegisterRequest;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.dto.TagsResponse;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.file.NoteEditor;
import com.doesaegim.studyfolder.file.NoteFilePaths;
import com.doesaegim.studyfolder.file.NoteText;
import com.doesaegim.studyfolder.file.StudyFolderReader;
import com.doesaegim.studyfolder.frontmatter.FrontMatterParser;
import com.doesaegim.studyfolder.frontmatter.FrontMatterWriter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
    private final ConceptDeleteService conceptDelete;

    private final AtomicReference<FolderIndex> current = new AtomicReference<>();
    /** 폴더를 동시에 두 번 읽지 않게 한다. */
    private final Object readLock = new Object();

    public StudyFolderService(AppPathSettingRepository settings, ConceptRepository concepts,
                              StudyFolderReader reader, ConceptSyncService conceptSync,
                              ConceptDeleteService conceptDelete) {
        this.settings = settings;
        this.concepts = concepts;
        this.reader = reader;
        this.conceptSync = conceptSync;
        this.conceptDelete = conceptDelete;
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

    // ---- 파일 하나 ----

    /** 파일 하나만 디스크에서 다시 읽어 색인의 그 항목을 바꿔 끼운다. 색인 전체는 다시 읽지 않고 concept도 맞추지 않는다. */
    public NoteFileResponse getFile(String path) {
        synchronized (readLock) {
            FolderIndex index = loadedIndex();
            Path root = requireRoot(index);
            Path file = NoteFilePaths.resolve(root, path);
            if (file == null) {
                removeFromIndex(index, path); // 없어진 파일이 색인에 남아 있으면 뺀다
                throw StudyFolderException.notFound(StudyFolderException.FILE_NOT_FOUND);
            }
            byte[] bytes = null;
            try {
                bytes = Files.readAllBytes(file);
            } catch (IOException e) {
                // 읽지 못하면 readNote가 UNREADABLE 항목을 만든다
            }
            NoteFile note = bytes == null ? reader.readNote(root, file)
                    : reader.describe(StudyFolderReader.relativePath(root, file), file.getFileName().toString(), bytes);
            FolderIndex updated = replace(index, note);
            current.set(updated);
            return NoteFileResponse.of(note, conflictPaths(updated, note), bytes);
        }
    }

    /** 태그 자동완성 후보. 지금 색인에서 만들고 폴더를 다시 읽지 않는다. */
    public TagsResponse tags() {
        synchronized (readLock) {
            FolderIndex index = loadedIndex();
            return new TagsResponse(List.copyOf(TagSuggester.displayForms(index.files()).values()));
        }
    }

    /**
     * 기록의 본문·태그를 고친다. 경로 확인 → 파일 읽기 → 해시 비교 → 상태별 허용 확인 → 태그 검사 → 새 내용 만들기 →
     * 바뀐 게 없으면 쓰지 않음 → 파일 쓰기 → 방금 쓴 바이트로 색인 항목 교체. concept 행은 건드리지 않는다
     * (이름과 경로가 안 바뀌고, INCOMPLETE 파일의 행은 폴더를 읽을 때 이미 맞춰져 있다).
     */
    public NoteFileResponse edit(NoteEditRequest request) {
        synchronized (readLock) {
            FolderIndex index = loadedIndex();
            Path root = requireRoot(index);
            Path file = requireNote(root, request.path());
            String relativePath = StudyFolderReader.relativePath(root, file);

            byte[] bytes = readBytes(file);
            NoteFile before = reader.describe(relativePath, file.getFileName().toString(), bytes);
            if (!sameHash(request.hash(), before.hash())) {
                throw StudyFolderException.conflict(StudyFolderException.HASH_MISMATCH);
            }

            List<String> tags = null;
            switch (before.state()) {
                case UNREADABLE -> throw StudyFolderException.conflict(StudyFolderException.EDIT_UNREADABLE);
                case REGISTERED, INCOMPLETE -> {
                    if (request.tags() != null) {
                        tags = validateTags(request.tags());
                    }
                }
                case UNREGISTERED -> {
                    if (request.tags() != null) {
                        throw StudyFolderException.conflict(StudyFolderException.TAGS_NOT_EDITABLE_UNREGISTERED);
                    }
                }
                case META_ERROR, FOREIGN_ID -> {
                    if (request.tags() != null) {
                        throw StudyFolderException.conflict(StudyFolderException.TAGS_NOT_EDITABLE_META);
                    }
                }
            }
            if (request.body() != null && NoteText.hasUnencodable(request.body())) {
                throw StudyFolderException.badBody(StudyFolderException.BODY_CHAR_INVALID);
            }

            String original = NoteText.decode(bytes); // UNREADABLE이 아니므로 null이 아니다
            String newText = NoteEditor.edit(original, before, tags, request.body());
            byte[] writtenBytes = newText.equals(original) ? bytes : NoteEditor.bytes(newText);

            byte[] finalBytes = bytes;
            NoteFile after = before;
            if (!java.util.Arrays.equals(writtenBytes, bytes)) {
                after = reader.describe(relativePath, file.getFileName().toString(), writtenBytes);
                NoteState expected = tags != null && !tags.equals(before.tags()) ? NoteState.REGISTERED : before.state();
                if (after.state() != expected || !java.util.Objects.equals(after.id(), before.id())
                        || (tags != null && !after.tags().equals(tags))) {
                    log.warn("고친 결과를 다시 읽으니 상태나 id가 달라져 저장하지 않았습니다: {}", relativePath);
                    throw StudyFolderException.conflict(StudyFolderException.UNSAFE_META);
                }
                replaceFile(file, writtenBytes);
                finalBytes = writtenBytes;
            }

            FolderIndex updated = replace(index, after);
            current.set(updated);
            return NoteFileResponse.of(after, conflictPaths(updated, after), finalBytes);
        }
    }

    /** 폴더 전체를 다시 읽고(concept 맞추기 포함) 그 결과로 등록 화면에 미리 채울 값을 만든다. */
    public RegisterFormResponse registerForm(String path) {
        synchronized (readLock) {
            FolderIndex index = reload();
            Path root = requireRoot(index);
            Path file = requireNote(root, path);
            byte[] bytes = readBytes(file);
            NoteFile note = reader.describe(StudyFolderReader.relativePath(root, file), file.getFileName().toString(),
                    bytes);
            if (note.state() != NoteState.UNREGISTERED) {
                throw StudyFolderException.conflict(StudyFolderException.NOT_UNREGISTERED);
            }
            String body = TagSuggester.body(new String(bytes, StandardCharsets.UTF_8));
            Map<String, String> display = TagSuggester.displayForms(index.files());
            return new RegisterFormResponse(note.relativePath(), note.conceptName(),
                    TagSuggester.prefill(note.tags(), display, body), List.copyOf(display.values()),
                    NoteFileResponse.hex(note.hash()));
        }
    }

    /**
     * 개념을 등록한다. 경로 확인 → 해시 비교 → 상태 확인 → 태그 검사 → id 발급 → 파일 쓰기 → concept 행 넣기 →
     * 그 파일만 다시 읽어 색인 항목 교체. 읽기·쓰기·색인 교체는 폴더 전체 읽기와 겹치지 않게 readLock으로 묶는다.
     */
    public NoteFileResponse register(RegisterRequest request) {
        synchronized (readLock) {
            FolderIndex index = loadedIndex();
            Path root = requireRoot(index);
            Path file = requireNote(root, request.path());
            String relativePath = StudyFolderReader.relativePath(root, file);

            byte[] bytes = readBytes(file);
            NoteFile before = reader.describe(relativePath, file.getFileName().toString(), bytes);
            if (!sameHash(request.hash(), before.hash())) {
                throw StudyFolderException.conflict(StudyFolderException.HASH_MISMATCH);
            }
            if (before.state() != NoteState.UNREGISTERED) {
                throw StudyFolderException.conflict(StudyFolderException.NOT_UNREGISTERED);
            }
            List<String> tags = validateTags(request.tags());
            String id = newId(index);

            String newText;
            try {
                newText = FrontMatterWriter.write(new String(bytes, StandardCharsets.UTF_8), id, tags);
            } catch (FrontMatterWriter.UnsafeWriteException e) {
                log.warn("메타정보를 안전하게 쓸 수 없어 저장하지 않았습니다: {} ({})", relativePath, e.getMessage());
                throw StudyFolderException.conflict(StudyFolderException.UNSAFE_META);
            }
            byte[] writtenBytes = newText.getBytes(StandardCharsets.UTF_8);
            replaceFile(file, writtenBytes);

            try {
                concepts.save(new Concept(id, before.conceptName(), relativePath));
            } catch (RuntimeException e) {
                // 파일은 이미 바뀌었다. 다음 폴더 읽기에서 행이 생긴다(데이터 설계 7절).
                log.warn("개념 행을 넣지 못했습니다. 다음 폴더 읽기에서 만들어집니다: {}", relativePath, e);
            }

            // 방금 쓴 바이트로 항목을 만든다. 디스크를 다시 읽으면 다른 프로그램이 잠갔을 때 실패로 보인다.
            NoteFile after = reader.describe(relativePath, file.getFileName().toString(), writtenBytes);
            FolderIndex updated = replace(index, after);
            current.set(updated);
            return NoteFileResponse.of(after, conflictPaths(updated, after), writtenBytes);
        }
    }

    /**
     * 파일을 휴지통으로 보낸다. 경로 확인 → 파일 읽기 → 해시 비교 → 대상 판단 → (delete_dt 기록 + 휴지통, 한 트랜잭션) →
     * 색인에서 그 파일 줄 제거. 트랜잭션은 conceptDelete 호출이 끝날 때 커밋되고, 그동안 readLock을 쥐고 있다.
     */
    public void deleteFile(String path, String hash) {
        synchronized (readLock) {
            FolderIndex index = loadedIndex();
            Path root = requireRoot(index);
            Path file = requireNote(root, path);
            String relativePath = StudyFolderReader.relativePath(root, file);

            byte[] bytes = readBytes(file);
            NoteFile before = reader.describe(relativePath, file.getFileName().toString(), bytes);
            if (!sameHash(hash, before.hash())) {
                throw StudyFolderException.conflict(StudyFolderException.DELETE_HASH_MISMATCH);
            }

            // 형식에 맞는 id를 읽을 수 있고(META_ERROR 포함) 이 파일 말고 그 id를 가진 파일이 없으면 개념 행도 삭제 표시한다
            String conceptId = before.id();
            if (conceptId != null && index.filesById().getOrDefault(conceptId, List.of()).stream()
                    .anyMatch(f -> !f.relativePath().equals(relativePath))) {
                conceptId = null; // id 충돌: 나머지 파일이 그 개념을 계속 쓴다
            }

            try {
                conceptDelete.deleteFile(file, conceptId);
            } catch (StudyFolderException e) {
                throw e; // 휴지통 실패 등. 파일은 그대로이고 DB는 되돌려졌다
            } catch (RuntimeException e) {
                if (!Files.exists(file)) {
                    // 파일은 휴지통에 갔는데 커밋이 실패했다. 탐색기에서 지운 것과 같은 상태가 된다(데이터 설계 9절)
                    log.error("파일은 휴지통으로 보냈지만 DB 반영에 실패했습니다: {}", relativePath, e);
                    removeFromIndex(index, relativePath);
                }
                throw e;
            }
            removeFromIndex(index, relativePath);
        }
    }

    /** "기록을 찾을 수 없음" 개념을 정리한다(delete_dt 기록). 파일은 건드리지 않는다. */
    public void deleteMissingConcept(String id) {
        synchronized (readLock) {
            FolderIndex index = loadedIndex();
            Concept concept = concepts.findById(id).filter(c -> c.getDeleteDt() == null).orElse(null);
            if (concept == null) {
                throw StudyFolderException.notFound(StudyFolderException.CONCEPT_NOT_FOUND);
            }
            requireRoot(index); // 폴더에 접근할 수 없으면 파일이 없는 건지 알 수 없다
            if (index.filesById().containsKey(id)) {
                throw StudyFolderException.conflict(StudyFolderException.CONCEPT_HAS_FILE);
            }
            conceptDelete.markDeleted(id);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(StudyFolderService.class);

    private FolderIndex loadedIndex() {
        FolderIndex index = current.get();
        return index != null ? index : reload();
    }

    private static Path requireRoot(FolderIndex index) {
        if (!index.isFound()) {
            throw StudyFolderException.notFound(StudyFolderException.FOLDER_NOT_FOUND);
        }
        return index.root();
    }

    private static Path requireNote(Path root, String path) {
        Path file = NoteFilePaths.resolve(root, path);
        if (file == null) {
            throw StudyFolderException.notFound(StudyFolderException.FILE_NOT_FOUND);
        }
        return file;
    }

    private static byte[] readBytes(Path file) {
        try {
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw StudyFolderException.notFound(StudyFolderException.FILE_NOT_FOUND);
        }
    }

    private void removeFromIndex(FolderIndex index, String requested) {
        if (requested == null) {
            return;
        }
        String normalized;
        try {
            normalized = String.join("/", java.util.stream.StreamSupport.stream(
                    Path.of(requested).normalize().spliterator(), false).map(Path::toString).toList());
        } catch (InvalidPathException e) {
            return;
        }
        boolean ignoreCase = System.getProperty("os.name", "").toLowerCase().contains("win");
        List<NoteFile> files = new ArrayList<>(index.files());
        boolean removed = files.removeIf(f -> ignoreCase
                ? f.relativePath().equalsIgnoreCase(normalized) : f.relativePath().equals(normalized));
        if (removed) {
            current.set(FolderIndex.of(index.root(), files));
        }
    }

    private static FolderIndex replace(FolderIndex index, NoteFile note) {
        List<NoteFile> files = new ArrayList<>(index.files());
        files.removeIf(f -> f.relativePath().equals(note.relativePath()));
        files.add(note);
        return FolderIndex.of(index.root(), files);
    }

    private static boolean sameHash(String requestHash, byte[] actual) {
        if (requestHash == null || actual == null) {
            return false;
        }
        try {
            return MessageDigest.isEqual(HexFormat.of().parseHex(requestHash), actual);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    /** 각 태그 strip·NFC. 빈 값이나 줄바꿈이 있으면 400, 비교용 키가 같은 것은 처음 표기만, 0개면 400. */
    static List<String> validateTags(List<String> raw) {
        List<String> cleaned = new ArrayList<>();
        if (raw != null) {
            for (String tag : raw) {
                if (tag == null || hasLineBreak(tag)) {
                    throw StudyFolderException.badTags(StudyFolderException.TAG_INVALID);
                }
                if (hasUnprintable(tag)) {
                    throw StudyFolderException.badTags(StudyFolderException.TAG_CHAR_INVALID);
                }
                String value = Normalizer.normalize(tag.strip(), Normalizer.Form.NFC);
                if (value.isEmpty()) {
                    throw StudyFolderException.badTags(StudyFolderException.TAG_INVALID);
                }
                cleaned.add(value);
            }
        }
        List<String> tags = FrontMatterParser.normalizeTags(cleaned);
        if (tags.isEmpty()) {
            throw StudyFolderException.badTags(StudyFolderException.TAG_REQUIRED);
        }
        return tags;
    }

    /** YAML 1.2 printable 밖 문자(탭 포함)와 짝 없는 surrogate가 있으면 true. */
    private static boolean hasUnprintable(String s) {
        return s.codePoints().anyMatch(cp -> !((cp >= 0x20 && cp <= 0x7E) || cp == 0x85 || (cp >= 0xA0 && cp <= 0xD7FF)
                || (cp >= 0xE000 && cp <= 0xFFFD) || (cp >= 0x10000 && cp <= 0x10FFFF)));
    }

    private static boolean hasLineBreak(String s) {
        return s.chars().anyMatch(c -> c == '\n' || c == '\r' || c == 0x85 || c == 0x2028 || c == 0x2029);
    }

    /** 소문자 UUID. 메모리 색인이나 concept(삭제된 행 포함)에 이미 있으면 다시 뽑는다. */
    private String newId(FolderIndex index) {
        for (int i = 0; i < 20; i++) {
            String id = UUID.randomUUID().toString();
            if (!index.filesById().containsKey(id) && !concepts.existsById(id)) {
                return id;
            }
        }
        throw new IllegalStateException("사용하지 않은 id를 만들지 못했습니다.");
    }

    /** 같은 폴더에 새 임시 파일(.원래이름.난수.tmp)을 만들어 쓴 뒤 원자적으로 바꿔 끼운다. 실패하면 그 임시 파일만 지운다. */
    private static void replaceFile(Path file, byte[] content) {
        Path temp = null;
        try {
            // 이미 있는 파일(링크, 사용자 파일)을 따라가 덮지 않도록 항상 새 파일을 만든다
            temp = Files.createTempFile(file.getParent(), "." + file.getFileName() + ".", ".tmp");
            Files.write(temp, content);
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // 임시 파일을 못 지워도 오류는 아래에서 알린다
                }
            }
            log.warn("파일을 바꿔 쓰지 못했습니다: {}", file, e);
            throw StudyFolderException.conflict(StudyFolderException.WRITE_FAILED);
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
