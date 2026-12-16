package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.dto.NoteFileResponse;
import com.doesaegim.studyfolder.dto.RegisterFormResponse;
import com.doesaegim.studyfolder.dto.RegisterRequest;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.file.StudyFolderReader;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

/** 개념 등록 흐름(파일 하나 읽기, 등록 화면 값, 등록). DB는 목, 파일은 실제 임시 폴더다. */
class StudyFolderRegisterTest {

    static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @TempDir
    Path base;

    Path root;

    AppPathSettingRepository settings = mock(AppPathSettingRepository.class);
    ConceptRepository concepts = mock(ConceptRepository.class);
    ConceptSyncService sync = mock(ConceptSyncService.class);
    StudyFolderService service;

    @BeforeEach
    void setUp() throws Exception {
        root = base.resolve("study");
        Files.createDirectories(root);
        service = new StudyFolderService(settings, concepts, new StudyFolderReader(), sync, mock(ConceptDeleteService.class));
        when(concepts.findByDeleteDtIsNullOrderByIdAsc()).thenReturn(List.of());
        when(settings.findById(AppPathSetting.SINGLE_ID))
                .thenReturn(Optional.of(new AppPathSetting(root.toString(), null)));
    }

    Path write(String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    String read(String relative) throws Exception {
        return Files.readString(root.resolve(relative));
    }

    static String sha256(String content) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content.getBytes(StandardCharsets.UTF_8)));
    }

    RegisterRequest request(String path, String hash, String... tags) {
        return new RegisterRequest(path, hash, List.of(tags));
    }

    StudyFolderException thrown(Runnable action) {
        return (StudyFolderException) catchThrowable(action);
    }

    static Throwable catchThrowable(Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            return t;
        }
        throw new AssertionError("예외가 나지 않았다");
    }

    void assertError(Runnable action, HttpStatus status, String field, String message) {
        StudyFolderException e = thrown(action);
        assertThat(e.getStatus()).isEqualTo(status);
        assertThat(e.getField()).isEqualTo(field);
        assertThat(e.getMessage()).isEqualTo(message);
    }

    // ---- GET file ----

    @Test
    void 파일_하나만_다시_읽고_색인의_그_항목만_바꾼다() throws Exception {
        write("a.md", "본문");
        write("b.md", "본문");
        service.get();
        // 디스크에서 a를 고치고 c를 새로 만든다. 색인 전체를 다시 읽으면 c도 보일 것이다.
        write("a.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n");
        write("c.md", "본문");

        NoteFileResponse response = service.getFile("a.md");

        assertThat(response.path()).isEqualTo("a.md");
        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(response.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001");
        assertThat(response.tags()).containsExactly("x");
        assertThat(response.conceptName()).isEqualTo("a");
        assertThat(response.errorMessage()).isNull();
        assertThat(response.conflictPaths()).isEmpty();
        assertThat(response.hash()).hasSize(64).matches("[0-9a-f]{64}")
                .isEqualTo(sha256("---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n"));

        StudyFolderResponse list = service.get();
        assertThat(list.files()).extracting(StudyFolderResponse.FileItem::path).containsExactly("a.md", "b.md");
        assertThat(list.files().get(0).state()).isEqualTo(NoteState.REGISTERED);
        verify(sync, times(1)).sync(any()); // 파일 하나 읽기는 concept을 맞추지 않는다
    }

    @Test
    void 색인에_없던_파일도_읽어_색인에_넣는다() throws Exception {
        write("a.md", "본문");
        service.get();
        write("new/n.md", "본문");

        assertThat(service.getFile("new/n.md").state()).isEqualTo(NoteState.UNREGISTERED);
        assertThat(service.get().files()).extracting(StudyFolderResponse.FileItem::path)
                .containsExactly("a.md", "new/n.md");
    }

    @Test
    void 파일_읽기에서_id_충돌_경로를_함께_준다() throws Exception {
        String line = "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n";
        write("a.md", line);
        write("b.md", line);

        assertThat(service.getFile("a.md").conflictPaths()).containsExactly("b.md");
    }

    @Test
    void 찾을_수_없는_경로는_모두_404() throws Exception {
        write("a.md", "본문");
        write("a.txt", "본문");
        write("assets/x.md", "본문");
        write(".obsidian/x.md", "본문");
        write("sub/.hidden.md", "본문");
        Files.writeString(base.resolve("outside.md"), "본문");

        for (String path : new String[] {"nope.md", "a.txt", "assets/x.md", ".obsidian/x.md", "sub/.hidden.md",
                "../outside.md", "sub/../../outside.md", base.resolve("outside.md").toString(),
                root.resolve("a.md").toString(), "/a.md", "a\\..\\a.md", "", " ", null, "sub", "."}) {
            assertError(() -> service.getFile(path), HttpStatus.NOT_FOUND, null, "파일을 찾을 수 없습니다.");
            assertError(() -> service.register(request(path, "00", "a")), HttpStatus.NOT_FOUND, null,
                    "파일을 찾을 수 없습니다.");
        }
    }

    @Test
    void 하위_정션_폴더_안의_파일은_404() throws Exception {
        Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().contains("win"), "Windows 전용");
        Path outside = base.resolve("outside");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("secret.md"), "본문");
        Path link = root.resolve("linked");
        Process p = new ProcessBuilder("cmd", "/c", "mklink", "/J", link.toString(), outside.toString())
                .redirectErrorStream(true).start();
        p.getInputStream().readAllBytes();
        Assumptions.assumeTrue(p.waitFor() == 0 && Files.isDirectory(link), "정션을 만들 수 없는 환경");

        assertError(() -> service.getFile("linked/secret.md"), HttpStatus.NOT_FOUND, null, "파일을 찾을 수 없습니다.");
        assertError(() -> service.register(request("linked/secret.md", "00", "x")), HttpStatus.NOT_FOUND, null,
                "파일을 찾을 수 없습니다.");
        assertThat(Files.readString(outside.resolve("secret.md"))).isEqualTo("본문");
    }

    @Test
    void 심볼릭_링크_폴더_안의_파일은_404() throws Exception {
        Path outside = base.resolve("outside");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("secret.md"), "본문");
        try {
            Files.createSymbolicLink(root.resolve("linked"), outside);
        } catch (UnsupportedOperationException | java.io.IOException | SecurityException e) {
            Assumptions.assumeTrue(false, "심볼릭 링크를 만들 수 없는 환경: " + e);
        }

        assertError(() -> service.getFile("linked/secret.md"), HttpStatus.NOT_FOUND, null, "파일을 찾을 수 없습니다.");
    }

    @Test
    void 학습_폴더를_찾을_수_없으면_404() {
        when(settings.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.empty());

        assertError(() -> service.getFile("a.md"), HttpStatus.NOT_FOUND, null, "학습 폴더를 찾을 수 없습니다.");
        assertError(() -> service.registerForm("a.md"), HttpStatus.NOT_FOUND, null, "학습 폴더를 찾을 수 없습니다.");
        assertError(() -> service.register(request("a.md", "00", "a")), HttpStatus.NOT_FOUND, null,
                "학습 폴더를 찾을 수 없습니다.");
    }

    // ---- GET register-form ----

    @Test
    void 등록_화면은_폴더_전체를_다시_읽고_concept을_맞춘다() throws Exception {
        write("t.md", "본문");
        service.get();
        write("later.md", "본문");

        service.registerForm("t.md");

        verify(sync, times(2)).sync(any());
        assertThat(service.get().files()).extracting(StudyFolderResponse.FileItem::path)
                .containsExactly("later.md", "t.md");
    }

    @Test
    void 미리_채우기는_원래_tags가_먼저이고_그다음_본문에_나오는_후보다() throws Exception {
        write("x.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [Java, 동시성, Spring, Go]\n---\n");
        write("y.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002\ntags: [java, 락]\n---\n");
        write("z.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0003\ntags: [JAVA]\n---\n");
        write("t.md", "---\ntags: [Zeta]\n---\nJava와 JavaScript 이야기. 동시성문제가 spring 때문에 생긴다.");

        RegisterFormResponse form = service.registerForm("t.md");

        assertThat(form.path()).isEqualTo("t.md");
        assertThat(form.conceptName()).isEqualTo("t");
        // Zeta(원래 있던 것) 먼저. Java는 "Java와"에 맞고, Go와 락은 본문에 없다
        assertThat(form.tags()).containsExactly("Zeta", "Java", "Spring", "동시성");
        assertThat(form.hash()).isEqualTo(sha256(read("t.md")));
        // 자동완성 후보는 모든 파일의 태그. 표기는 가장 많이 쓴 것, 같으면 처음 발견한 것(Java, java, JAVA가 1회씩 → 경로 순 처음인 Java)
        assertThat(form.tagSuggestions()).containsExactlyInAnyOrder("Java", "동시성", "Spring", "Go", "락", "Zeta");
    }

    @Test
    void Java는_JavaScript에_걸리지_않고_front_matter_안의_글자는_본문이_아니다() throws Exception {
        write("x.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [Java, Meta]\n---\n");
        write("t.md", "---\ntitle: Meta 정보\n---\nJavaScript만 나온다");

        assertThat(service.registerForm("t.md").tags()).isEmpty();
    }

    @Test
    void 등록할_수_없는_상태면_409() throws Exception {
        write("reg.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n");
        write("inc.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002\n---\n");
        write("foreign.md", "---\nid: c-0007\ntags: [x]\n---\n");
        write("broken.md", "---\ntags: [x\n---\n");
        Files.write(root.resolve("bin.md"), new byte[] {(byte) 0xC3, (byte) 0x28});

        for (String path : List.of("reg.md", "inc.md", "foreign.md", "broken.md", "bin.md")) {
            assertError(() -> service.registerForm(path), HttpStatus.CONFLICT, null,
                    "아직 등록되지 않은 기록만 등록할 수 있습니다.");
        }
    }

    // ---- POST register ----

    String formHash(String path) {
        return service.registerForm(path).hash();
    }

    @Test
    void 등록하면_파일에_쓰고_concept_행을_넣고_색인을_바꾼다() throws Exception {
        write("jpa/JPA N+1 문제.md", "# 제목\n본문\n");
        String hash = formHash("jpa/JPA N+1 문제.md");

        NoteFileResponse response = service.register(request("jpa/JPA N+1 문제.md", hash, " JPA ", "동시성", "jpa"));

        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(response.id()).matches(UUID_PATTERN);
        assertThat(response.tags()).containsExactly("JPA", "동시성"); // strip, 키가 같은 것은 처음 표기만
        assertThat(response.path()).isEqualTo("jpa/JPA N+1 문제.md");
        assertThat(response.conceptName()).isEqualTo("JPA N+1 문제");
        String written = "---\nid: " + response.id() + "\ntags: [JPA, 동시성]\n---\n# 제목\n본문\n";
        assertThat(read("jpa/JPA N+1 문제.md")).isEqualTo(written);
        assertThat(response.hash()).isEqualTo(sha256(written)).isNotEqualTo(hash);

        ArgumentCaptor<Concept> saved = ArgumentCaptor.forClass(Concept.class);
        verify(concepts).save(saved.capture());
        assertThat(saved.getValue().getId()).isEqualTo(response.id());
        assertThat(saved.getValue().getConceptName()).isEqualTo("JPA N+1 문제");
        assertThat(saved.getValue().getLastKnownPath()).isEqualTo("jpa/JPA N+1 문제.md");

        // 색인(GET)이 다시 읽지 않아도 새 상태를 보여 준다
        StudyFolderResponse.FileItem item = service.get().files().get(0);
        assertThat(item.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(item.id()).isEqualTo(response.id());
        assertThat(item.tags()).containsExactly("JPA", "동시성");
        verify(sync, times(1)).sync(any()); // 등록은 폴더 전체를 다시 읽지 않는다
        // 임시 파일이 남지 않는다
        try (var names = Files.list(root.resolve("jpa"))) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("JPA N+1 문제.md");
        }
    }

    @Test
    void 값이_빈_id_줄이_있는_파일은_그_줄에_값을_채운다() throws Exception {
        write("e.md", "---\nid: \"\"\ntitle: x\n---\n본문");
        assertThat(service.getFile("e.md").state()).isEqualTo(NoteState.UNREGISTERED);

        NoteFileResponse response = service.register(request("e.md", formHash("e.md"), "a"));

        assertThat(read("e.md")).isEqualTo("---\ntags: [a]\nid: " + response.id() + "\ntitle: x\n---\n본문");
    }

    @Test
    void 해시가_다르면_409이고_파일은_그대로() throws Exception {
        write("a.md", "본문");
        String hash = formHash("a.md");
        write("a.md", "다른 프로그램이 고친 본문");

        assertError(() -> service.register(request("a.md", hash, "x")), HttpStatus.CONFLICT, null,
                "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요");
        assertError(() -> service.register(new RegisterRequest("a.md", null, List.of("x"))), HttpStatus.CONFLICT, null,
                "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요");
        assertError(() -> service.register(request("a.md", "not-hex", "x")), HttpStatus.CONFLICT, null,
                "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요");
        assertThat(read("a.md")).isEqualTo("다른 프로그램이 고친 본문");
        verify(concepts, never()).save(any());
    }

    @Test
    void 해시_비교는_대소문자를_가리지_않는다() throws Exception {
        write("a.md", "본문");

        assertThat(service.register(request("a.md", formHash("a.md").toUpperCase(), "x")).state())
                .isEqualTo(NoteState.REGISTERED);
    }

    @Test
    void 해시가_같아도_등록되지_않은_기록이_아니면_409() throws Exception {
        String content = "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n본문";
        write("reg.md", content);
        String hash = sha256(content);

        assertError(() -> service.register(request("reg.md", hash, "y")), HttpStatus.CONFLICT, null,
                "아직 등록되지 않은 기록만 등록할 수 있습니다.");
        assertThat(read("reg.md")).isEqualTo(content);
        verify(concepts, never()).save(any());
    }

    @Test
    void 이미_등록한_파일을_다시_등록하면_409() throws Exception {
        write("a.md", "본문");
        NoteFileResponse first = service.register(request("a.md", formHash("a.md"), "x"));

        assertError(() -> service.register(request("a.md", first.hash(), "y")), HttpStatus.CONFLICT, null,
                "아직 등록되지 않은 기록만 등록할 수 있습니다.");
    }

    @Test
    void 태그_검사는_400이고_파일은_그대로() throws Exception {
        write("a.md", "본문");
        String hash = formHash("a.md");

        assertError(() -> service.register(new RegisterRequest("a.md", hash, List.of())), HttpStatus.BAD_REQUEST, "tags",
                "태그를 1개 이상 입력하세요.");
        assertError(() -> service.register(new RegisterRequest("a.md", hash, null)), HttpStatus.BAD_REQUEST, "tags",
                "태그를 1개 이상 입력하세요.");
        for (String bad : new String[] {"", "   ", "a\nb", "a\r\nb", "x\n"}) {
            assertError(() -> service.register(request("a.md", hash, "ok", bad)), HttpStatus.BAD_REQUEST, "tags",
                    "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.");
        }
        assertError(() -> service.register(new RegisterRequest("a.md", hash, java.util.Arrays.asList("ok", null))),
                HttpStatus.BAD_REQUEST, "tags", "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.");
        assertThat(read("a.md")).isEqualTo("본문");
        verify(concepts, never()).save(any());
    }

    @Test
    void 태그는_NFC로_저장한다() throws Exception {
        write("a.md", "본문");
        String nfd = java.text.Normalizer.normalize("동시성", java.text.Normalizer.Form.NFD);

        NoteFileResponse response = service.register(request("a.md", formHash("a.md"), nfd));

        assertThat(response.tags()).containsExactly("동시성");
        assertThat(read("a.md")).contains("tags: [동시성]");
    }

    @Test
    void 안전하게_쓸_수_없으면_409이고_파일과_concept은_그대로() throws Exception {
        // tags 목록 사이에 주석·빈 줄이 있는 파일은 한 줄로 바꾸면 그 줄이 지워져 쓰지 않는다
        for (String original : List.of(
                "---\ntags:\n  - a\n  # keep me\n\n  - b\nother: 1\n---\n본문",
                "---\ntags:\n  # c\n  - a\n---\n본문")) {
            write("a.md", original);
            assertThat(service.getFile("a.md").state()).isEqualTo(NoteState.UNREGISTERED);
            String hash = sha256(original);

            assertError(() -> service.register(request("a.md", hash, "x")), HttpStatus.CONFLICT, null,
                    "메타정보를 안전하게 쓸 수 없어 저장하지 않았습니다.");
            assertThat(read("a.md")).isEqualTo(original);
        }
        verify(concepts, never()).save(any());
    }

    @Test
    void 목록이_끝난_뒤의_주석과_빈_줄은_남기고_등록한다() throws Exception {
        write("a.md", "---\ntags:\n  - a\n  - b\n\n# keep\nother: 1\n---\n본문");

        NoteFileResponse response = service.register(request("a.md", formHash("a.md"), "x"));

        assertThat(read("a.md")).isEqualTo("---\nid: " + response.id() + "\ntags: [x]\n\n# keep\nother: 1\n---\n본문");
    }

    @Test
    void 파일_교체에_실패하면_409이고_임시_파일을_남기지_않고_concept도_넣지_않는다() throws Exception {
        // Windows는 읽기 전용 파일 위로 바꿔 끼우기(REPLACE_EXISTING)가 거부된다. 그 밖의 OS는 같은 방법을 쓸 수 없다.
        Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().contains("win"), "Windows 전용");
        Path file = write("a.md", "본문");
        String hash = formHash("a.md");
        Assumptions.assumeTrue(file.toFile().setReadOnly(), "읽기 전용으로 만들 수 없는 환경");
        try {
            assertError(() -> service.register(request("a.md", hash, "x")), HttpStatus.CONFLICT, null,
                    "다른 프로그램이 파일을 쓰고 있습니다. 다시 시도하세요");
            assertThat(read("a.md")).isEqualTo("본문");
            verify(concepts, never()).save(any());
            try (var names = Files.list(root)) {
                assertThat(names.map(p -> p.getFileName().toString())).containsExactly("a.md"); // 임시 파일 정리
            }
        } finally {
            file.toFile().setWritable(true);
        }
    }

    @Test
    void 미리_있는_임시_파일_이름을_따라가지_않는다() throws Exception {
        write("a.md", "본문");
        Path user = write(".a.md.tmp", "사용자 파일");
        String hash = formHash("a.md");

        NoteFileResponse response = service.register(request("a.md", hash, "x"));

        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(Files.readString(user)).isEqualTo("사용자 파일");
        try (var names = Files.list(root)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactlyInAnyOrder("a.md", ".a.md.tmp");
        }
    }

    @Test
    void 쓸_수_없는_문자는_400이고_줄바꿈_검사가_먼저다() throws Exception {
        write("a.md", "본문");
        String hash = formHash("a.md");

        for (String bad : new String[] {"a\u0001b", "a\u007Fb", "a\u0090b", "a\u000Bb", "a\fb", "a\tb", "\t",
                "a\uD800b", "a\uDC00", "a￾b"}) {
            assertError(() -> service.register(request("a.md", hash, "ok", bad)), HttpStatus.BAD_REQUEST, "tags",
                    "태그에 쓸 수 없는 문자가 있습니다.");
        }
        assertError(() -> service.register(request("a.md", hash, "a\u0001\nb")), HttpStatus.BAD_REQUEST, "tags",
                "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.");
        assertThat(read("a.md")).isEqualTo("본문");
        verify(concepts, never()).save(any());
    }

    @Test
    void 이모지와_한글_태그는_쓸_수_있다() throws Exception {
        write("a.md", "본문");

        NoteFileResponse response = service.register(request("a.md", formHash("a.md"), "😀 이모지", "한글 공백"));

        assertThat(response.tags()).containsExactly("😀 이모지", "한글 공백");
    }

    @Test
    void merge_key_모양의_태그는_큰따옴표로_써서_다시_읽으면_그대로다() throws Exception {
        write("a.md", "본문");

        NoteFileResponse response = service.register(request("a.md", formHash("a.md"), "<<"));

        assertThat(read("a.md")).contains("tags: [\"<<\"]");
        assertThat(response.tags()).containsExactly("<<");
        assertThat(service.getFile("a.md").tags()).containsExactly("<<");
    }

    @Test
    void 등록_응답의_hash는_쓴_바이트의_해시이고_색인_항목도_그_바이트로_만든다() throws Exception {
        write("a.md", "본문");

        NoteFileResponse response = service.register(request("a.md", formHash("a.md"), "x"));

        assertThat(response.hash()).isEqualTo(sha256(read("a.md")));
        assertThat(response.errorMessage()).isNull();
        assertThat(service.get().files().get(0).state()).isEqualTo(NoteState.REGISTERED);
    }

    @Test
    void 파일이_없어져_404가_나면_색인에서_그_항목을_뺀다() throws Exception {
        write("a.md", "본문");
        write("b.md", "본문");
        service.get();
        Files.delete(root.resolve("a.md"));

        assertError(() -> service.getFile("a.md"), HttpStatus.NOT_FOUND, null, "파일을 찾을 수 없습니다.");

        assertThat(service.get().files()).extracting(StudyFolderResponse.FileItem::path).containsExactly("b.md");
        verify(sync, times(1)).sync(any()); // 색인 전체를 다시 읽지 않았다
    }

    @Test
    void 대소문자를_바꿔도_assets와_점_폴더를_우회하지_못한다() throws Exception {
        write("assets/a.md", "본문");
        write(".obsidian/s.md", "본문");

        for (String path : new String[] {"ASSETS/a.md", "Assets/a.md", "assets/a.md", ".OBSIDIAN/s.md",
                ".obsidian/s.md"}) {
            assertError(() -> service.getFile(path), HttpStatus.NOT_FOUND, null, "파일을 찾을 수 없습니다.");
            assertError(() -> service.register(request(path, "00", "x")), HttpStatus.NOT_FOUND, null,
                    "파일을 찾을 수 없습니다.");
        }
        assertThat(read("assets/a.md")).isEqualTo("본문");
    }

    @Test
    void _8_3_짧은_이름으로도_점_폴더를_우회하지_못한다() throws Exception {
        Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().contains("win"), "Windows 전용");
        write(".obsidian/secret.md", "본문");
        Process p = new ProcessBuilder("cmd", "/c", "dir", "/x", "/ad", root.toString())
                .redirectErrorStream(true).start();
        String listing = new String(p.getInputStream().readAllBytes(), java.nio.charset.Charset.defaultCharset());
        p.waitFor();
        String shortName = null;
        for (String line : listing.split("\r?\n")) {
            String trimmed = line.strip();
            if (trimmed.endsWith(" .obsidian")) {
                String[] parts = trimmed.split("\\s+");
                if (parts.length >= 2 && parts[parts.length - 2].contains("~")) {
                    shortName = parts[parts.length - 2];
                }
            }
        }
        Assumptions.assumeTrue(shortName != null, "이 드라이브에 8.3 짧은 이름이 없는 환경");
        String path = shortName + "/secret.md";
        Assumptions.assumeTrue(Files.exists(root.resolve(path)), "짧은 이름으로 열 수 없는 환경");

        assertError(() -> service.getFile(path), HttpStatus.NOT_FOUND, null, "파일을 찾을 수 없습니다.");
        assertError(() -> service.register(request(path, "00", "x")), HttpStatus.NOT_FOUND, null,
                "파일을 찾을 수 없습니다.");
    }

    @Test
    void concept_행을_못_넣어도_성공으로_돌려준다() throws Exception {
        write("a.md", "본문");
        when(concepts.save(any())).thenThrow(new IllegalStateException("db down"));

        NoteFileResponse response = service.register(request("a.md", formHash("a.md"), "x"));

        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(read("a.md")).startsWith("---\nid: " + response.id());
    }

    @Test
    void 새_id가_색인이나_concept에_있으면_다시_뽑는다() throws Exception {
        write("a.md", "본문");
        String hash = formHash("a.md");
        when(concepts.existsById(any())).thenReturn(true, true, false);

        NoteFileResponse response = service.register(request("a.md", hash, "x"));

        assertThat(response.id()).matches(UUID_PATTERN);
        verify(concepts, times(3)).existsById(any());
    }

    @Test
    void CRLF와_BOM_파일을_등록해도_줄바꿈과_BOM이_남는다() throws Exception {
        Files.write(root.resolve("c.md"), ("\uFEFF---\r\ntitle: x\r\n---\r\n본문\r\n").getBytes(StandardCharsets.UTF_8));
        String hash = formHash("c.md");

        NoteFileResponse response = service.register(request("c.md", hash, "a"));

        assertThat(read("c.md")).isEqualTo("\uFEFF---\r\nid: " + response.id() + "\r\ntags: [a]\r\ntitle: x\r\n---\r\n본문\r\n");
        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
    }

    @Test
    void 다른_경로_표기로도_같은_파일을_등록한다() throws Exception {
        write("sub/a.md", "본문");
        String hash = formHash("sub/./a.md");

        NoteFileResponse response = service.register(request("sub/x/../a.md", hash, "x"));

        assertThat(response.path()).isEqualTo("sub/a.md");
    }
}
