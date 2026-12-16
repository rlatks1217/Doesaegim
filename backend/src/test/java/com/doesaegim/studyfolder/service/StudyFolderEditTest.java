package com.doesaegim.studyfolder.service;

import com.doesaegim.concept.domain.Concept;
import com.doesaegim.concept.domain.ConceptRepository;
import com.doesaegim.setting.domain.AppPathSetting;
import com.doesaegim.setting.domain.AppPathSettingRepository;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.dto.NoteEditRequest;
import com.doesaegim.studyfolder.dto.NoteFileResponse;
import com.doesaegim.studyfolder.dto.RegisterRequest;
import com.doesaegim.studyfolder.dto.StudyFolderResponse;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.file.StudyFolderReader;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;

/** 기록 보기·고치기(GET file의 body, GET tags, PUT file). DB는 목, 파일은 실제 임시 폴더다. */
class StudyFolderEditTest {

    static final String ID = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001";
    static final String BOM = "﻿";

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

    void write(String relative, String content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

    byte[] bytes(String relative) throws Exception {
        return Files.readAllBytes(root.resolve(relative));
    }

    String read(String relative) throws Exception {
        return new String(bytes(relative), StandardCharsets.UTF_8);
    }

    static byte[] utf8(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    static String sha256(byte[] content) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
    }

    String hash(String relative) throws Exception {
        return sha256(bytes(relative));
    }

    NoteEditRequest req(String path, String body, List<String> tags) throws Exception {
        return new NoteEditRequest(path, hash(path), body, tags);
    }

    NoteFileResponse editBody(String path, String body) throws Exception {
        return service.edit(req(path, body, null));
    }

    NoteFileResponse editTags(String path, String... tags) throws Exception {
        return service.edit(req(path, null, List.of(tags)));
    }

    interface Action {
        void run() throws Exception;
    }

    static void assertError(Action action, HttpStatus status, String field, String message) {
        StudyFolderException e = null;
        try {
            action.run();
        } catch (StudyFolderException thrown) {
            e = thrown;
        } catch (Exception other) {
            throw new AssertionError(other);
        }
        if (e == null) {
            throw new AssertionError("예외가 나지 않았다");
        }
        assertThat(e.getStatus()).isEqualTo(status);
        assertThat(e.getField()).isEqualTo(field);
        assertThat(e.getMessage()).isEqualTo(message);
    }

    static String fm(String... lines) {
        return "---\n" + String.join("\n", lines) + (lines.length == 0 ? "" : "\n") + "---\n";
    }

    // ---- GET file: body ----

    @Test
    void front_matter가_있으면_닫는_구분선_줄바꿈_뒤부터가_본문이다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: [x]\n---\n# 제목\n---\n둘째\n");

        NoteFileResponse response = service.getFile("a.md");

        assertThat(response.body()).isEqualTo("# 제목\n---\n둘째\n");
        assertThat(response.bodyEditable()).isTrue();
    }

    @Test
    void front_matter가_없으면_파일_전체가_본문이다() throws Exception {
        write("a.md", "# 제목\r\n본문\r\n");

        NoteFileResponse response = service.getFile("a.md");

        assertThat(response.body()).isEqualTo("# 제목\r\n본문\r\n");
        assertThat(response.bodyEditable()).isTrue();
    }

    @Test
    void BOM과_CRLF는_본문_원문에_그대로_두고_BOM만_뺀다() throws Exception {
        write("a.md", BOM + "---\r\nid: " + ID + "\r\ntags: [x]\r\n---\r\n본문\r\n둘째");
        write("b.md", BOM + "BOM만 있는 파일\r\n");

        assertThat(service.getFile("a.md").body()).isEqualTo("본문\r\n둘째");
        assertThat(service.getFile("b.md").body()).isEqualTo("BOM만 있는 파일\r\n");
    }

    @Test
    void 닫는_구분선이_없으면_front_matter가_없는_파일이라_전체가_본문이고_고칠_수_있다() throws Exception {
        write("a.md", "---\ntags: [x\n본문\n");

        NoteFileResponse response = service.getFile("a.md");

        assertThat(response.state()).isEqualTo(NoteState.UNREGISTERED);
        assertThat(response.body()).isEqualTo("---\ntags: [x\n본문\n");
        assertThat(response.bodyEditable()).isTrue();
    }

    @Test
    void 메타정보가_깨졌어도_닫는_구분선이_있으면_그_뒤가_본문이다() throws Exception {
        write("a.md", "---\ntags: [Java\n---\n본문\n");

        NoteFileResponse response = service.getFile("a.md");

        assertThat(response.state()).isEqualTo(NoteState.META_ERROR);
        assertThat(response.body()).isEqualTo("본문\n");
        assertThat(response.bodyEditable()).isTrue();
    }

    @Test
    void 빈_본문은_빈_문자열이다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: [x]\n---");
        write("b.md", "---\nid: " + ID + "\ntags: [x]\n---\n");
        write("c.md", "");

        for (String path : List.of("a.md", "b.md", "c.md")) {
            NoteFileResponse response = service.getFile(path);
            assertThat(response.body()).as(path).isEmpty();
            assertThat(response.bodyEditable()).as(path).isTrue();
        }
    }

    @Test
    void 읽을_수_없는_파일은_body가_null이고_bodyEditable이_false다() throws Exception {
        Files.write(root.resolve("bin.md"), new byte[] {(byte) 0xC3, (byte) 0x28});

        NoteFileResponse response = service.getFile("bin.md");

        assertThat(response.state()).isEqualTo(NoteState.UNREADABLE);
        assertThat(response.body()).isNull();
        assertThat(response.bodyEditable()).isFalse();
    }

    @Test
    void 본문_경계는_파서의_front_matter_인식과_같다() throws Exception {
        // 닫는 줄 끝 공백은 허용, 첫 줄이 --- 가 아니면(앞에 빈 줄) front matter가 아니다
        write("a.md", "---  \ntitle: x\n---\t\n본문");
        write("b.md", "\n---\ntitle: x\n---\n본문");

        assertThat(service.getFile("a.md").body()).isEqualTo("본문");
        assertThat(service.getFile("b.md").body()).isEqualTo("\n---\ntitle: x\n---\n본문");
    }

    @Test
    void register_응답에도_body가_채워진다() throws Exception {
        write("a.md", "# 제목\n본문\n");
        String hash = service.registerForm("a.md").hash();

        NoteFileResponse response = service.register(new RegisterRequest("a.md", hash, List.of("x")));

        assertThat(response.body()).isEqualTo("# 제목\n본문\n");
        assertThat(response.bodyEditable()).isTrue();
    }

    // ---- GET tags ----

    @Test
    void 태그_후보는_register_form의_후보와_같고_폴더를_다시_읽지_않는다() throws Exception {
        write("x.md", fm("id: " + ID, "tags: [Java, 동시성]"));
        write("y.md", fm("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002", "tags: [java, 락]"));
        write("t.md", "본문");
        service.get();
        write("later.md", fm("tags: [Later]")); // 다시 읽으면 보일 것이다

        List<String> tags = service.tags().tags();

        assertThat(tags).containsExactlyInAnyOrder("Java", "동시성", "락");
        verify(sync, times(1)).sync(any());
        assertThat(service.registerForm("t.md").tagSuggestions()).contains("Java", "동시성", "락");
    }

    @Test
    void 학습_폴더가_없으면_태그_후보는_빈_목록이다() {
        when(settings.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.empty());

        assertThat(service.tags().tags()).isEmpty();
    }

    // ---- PUT: 본문만 고치기 ----

    @Test
    void 본문만_고치면_front_matter는_한_글자도_바뀌지_않는다() throws Exception {
        String front = "---\n# 메모\nid: \"" + ID + "\"   # 주석\ntags:\n  - a\n  - b\naliases: [x]\n---\n";
        write("a.md", front + "옛 본문\n");

        NoteFileResponse response = editBody("a.md", "새 본문\n둘째 줄\n");

        assertThat(read("a.md")).isEqualTo(front + "새 본문\n둘째 줄\n");
        assertThat(response.body()).isEqualTo("새 본문\n둘째 줄\n");
        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(response.tags()).containsExactly("a", "b");
        assertThat(response.hash()).isEqualTo(hash("a.md"));
    }

    @Test
    void CRLF_파일에_LF_본문을_보내면_CRLF로_저장한다() throws Exception {
        String front = "---\r\nid: " + ID + "\r\ntags: [x]\r\n---\r\n";
        write("a.md", front + "옛\r\n");

        NoteFileResponse response = editBody("a.md", "새\n둘째\r\n셋째\r넷째\n");

        assertThat(read("a.md")).isEqualTo(front + "새\r\n둘째\r\n셋째\r\n넷째\r\n");
        assertThat(response.body()).isEqualTo("새\r\n둘째\r\n셋째\r\n넷째\r\n");
    }

    @Test
    void LF_파일에는_LF로_저장한다() throws Exception {
        write("a.md", "옛 본문\n");

        editBody("a.md", "새\r\n본문\r");

        assertThat(read("a.md")).isEqualTo("새\n본문\n");
    }

    @Test
    void 줄바꿈만_다른_같은_본문을_보내면_파일은_바이트_그대로다() throws Exception {
        byte[] original = utf8(BOM + "---\r\nid: " + ID + "\r\ntags: [x]\r\n---\r\n첫 줄\r\n둘째\r\n");
        Files.write(root.resolve("a.md"), original);
        Path file = root.resolve("a.md");
        var modified = Files.getLastModifiedTime(file);

        NoteFileResponse response = editBody("a.md", "첫 줄\n둘째\n");

        assertThat(Files.readAllBytes(file)).isEqualTo(original);
        assertThat(Files.getLastModifiedTime(file)).isEqualTo(modified);
        assertThat(response.hash()).isEqualTo(sha256(original));
        assertThat(response.body()).isEqualTo("첫 줄\r\n둘째\r\n");
    }

    @Test
    void 섞인_줄바꿈_본문도_LF로_같으면_그대로_둔다() throws Exception {
        byte[] original = utf8("a\r\nb\nc\rd");
        Files.write(root.resolve("a.md"), original);

        editBody("a.md", "a\nb\nc\nd");

        assertThat(bytes("a.md")).isEqualTo(original);
    }

    @Test
    void BOM_유무는_그대로_둔다() throws Exception {
        write("bom.md", BOM + "옛");
        write("nobom.md", "옛");

        editBody("bom.md", "새");
        editBody("nobom.md", "새");

        assertThat(bytes("bom.md")).isEqualTo(utf8(BOM + "새"));
        assertThat(bytes("nobom.md")).isEqualTo(utf8("새"));
    }

    @Test
    void 빈_본문으로_고치고_빈_본문에_쓸_수_있다() throws Exception {
        String front = "---\nid: " + ID + "\ntags: [x]\n---\n";
        write("a.md", front + "본문");
        write("e.md", "---\nid: " + ID + "\ntags: [x]\n---"); // 닫는 줄 뒤에 줄바꿈이 없다

        editBody("a.md", "");
        editBody("e.md", "새 본문");

        assertThat(read("a.md")).isEqualTo(front);
        assertThat(read("e.md")).isEqualTo(front + "새 본문"); // 본문을 붙이려고 줄바꿈 하나를 넣는다
        assertThat(service.getFile("e.md").state()).isEqualTo(NoteState.REGISTERED);
    }

    @Test
    void 본문에_NUL이나_제어_문자가_있어도_UTF8로_쓴다() throws Exception {
        write("a.md", "옛");

        editBody("a.md", "a\u0000b\u0001 😀");

        assertThat(bytes("a.md")).isEqualTo(utf8("a\u0000b\u0001 😀"));
    }

    @Test
    void UTF8로_쓸_수_없는_문자는_400이고_파일은_그대로() throws Exception {
        write("a.md", "옛");

        assertError(() -> editBody("a.md", "a\uD800b"), HttpStatus.BAD_REQUEST, "body", "본문에 UTF-8로 저장할 수 없는 문자가 있습니다.");
        assertThat(read("a.md")).isEqualTo("옛");
    }

    @Test
    void 본문에_구분선_줄이_있어도_front_matter가_있는_파일은_경계가_그대로라_저장한다() throws Exception {
        String front = fm("id: " + ID, "tags: [x]");
        write("a.md", front + "옛");

        editBody("a.md", "---\n제목\n---\n끝");

        assertThat(read("a.md")).isEqualTo(front + "---\n제목\n---\n끝");
        NoteFileResponse after = service.getFile("a.md");
        assertThat(after.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(after.body()).isEqualTo("---\n제목\n---\n끝");
    }

    // ---- PUT: 본문 때문에 front matter 경계가 바뀌는 경우 ----

    @Test
    void front_matter가_없던_파일의_본문_맨_앞에_구분선_쌍을_쓰면_거부한다() throws Exception {
        write("a.md", "옛 본문\n");

        for (String body : List.of("---\ntitle: x\n---\n본문", "---\n---", "---\r\nid: " + ID + "\r\n---\r\n")) {
            assertError(() -> editBody("a.md", body), HttpStatus.CONFLICT, null, "본문 맨 앞에 --- 줄을 쓸 수 없습니다.");
        }
        assertThat(read("a.md")).isEqualTo("옛 본문\n");
    }

    @Test
    void 본문_맨_앞의_BOM_문자_뒤에_구분선_쌍을_써도_거부한다() throws Exception {
        write("a.md", "hello\n");

        assertError(() -> editBody("a.md", "﻿---\ntags: [x]\n---\nhello\n"), HttpStatus.CONFLICT, null,
                "본문 맨 앞에 --- 줄을 쓸 수 없습니다.");
        assertThat(read("a.md")).isEqualTo("hello\n");
    }

    @Test
    void 닫는_줄이_없는_구분선으로_시작하는_본문은_front_matter가_생기지_않아_저장한다() throws Exception {
        write("a.md", "옛 본문\n");

        NoteFileResponse response = editBody("a.md", "---\n그냥 선\n");

        assertThat(read("a.md")).isEqualTo("---\n그냥 선\n");
        assertThat(response.state()).isEqualTo(NoteState.UNREGISTERED);
    }

    @Test
    void 구분선_줄이_본문_중간에_있으면_front_matter가_아니다() throws Exception {
        write("a.md", "옛 본문\n");

        editBody("a.md", "머리말\n---\ntitle: x\n---\n끝");

        assertThat(read("a.md")).isEqualTo("머리말\n---\ntitle: x\n---\n끝");
    }

    // ---- PUT: 태그만 고치기 ----

    @Test
    void 태그만_고치면_tags_줄만_바뀌고_id_줄과_다른_속성은_그대로다() throws Exception {
        String original = "﻿---\r\ntitle: \"My: note\"\r\nid: \"" + ID + "\"   # 건드리지 마\r\n"
                + "tags: [old]\r\naliases:\r\n  - a\r\nvisuals: [x.html]\r\n---\r\n본문\r\n";
        write("a.md", original);

        NoteFileResponse response = editTags("a.md", " Java ", "동시성", "java");

        assertThat(read("a.md")).isEqualTo("﻿---\r\ntitle: \"My: note\"\r\nid: \"" + ID
                + "\"   # 건드리지 마\r\ntags: [Java, 동시성]\r\naliases:\r\n  - a\r\nvisuals: [x.html]\r\n---\r\n본문\r\n");
        assertThat(response.tags()).containsExactly("Java", "동시성");
        assertThat(response.id()).isEqualTo(ID);
        assertThat(response.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(response.body()).isEqualTo("본문\r\n");
    }

    @Test
    void 블록_목록_tags는_한_줄_목록으로_바뀌고_그_아래_항목은_그대로다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags:\n  - a\n  - b\n\n# keep\nother: 1\n---\n본문");

        editTags("a.md", "x");

        assertThat(read("a.md")).isEqualTo("---\nid: " + ID + "\ntags: [x]\n\n# keep\nother: 1\n---\n본문");
    }

    @Test
    void INCOMPLETE_파일의_태그를_고치면_REGISTERED가_된다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: []\ntitle: x\n---\n본문");
        write("b.md", "---\nid: '" + "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002" + "'\n---\n본문");
        assertThat(service.getFile("a.md").state()).isEqualTo(NoteState.INCOMPLETE);

        NoteFileResponse a = editTags("a.md", "Java");
        NoteFileResponse b = editTags("b.md", "락");

        assertThat(a.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(a.id()).isEqualTo(ID);
        assertThat(read("a.md")).isEqualTo("---\nid: " + ID + "\ntags: [Java]\ntitle: x\n---\n본문");
        assertThat(b.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(read("b.md")).isEqualTo(
                "---\ntags: [락]\nid: '3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002'\n---\n본문"); // tags 줄이 없었으니 맨 앞에
    }

    @Test
    void 태그_목록이_지금과_같으면_front_matter_바이트를_그대로_둔다() throws Exception {
        byte[] original = utf8("---\nid: " + ID + "\ntags:\n  - a\n  - 'b'  # 메모\n---\n본문");
        Files.write(root.resolve("a.md"), original);

        NoteFileResponse response = service.edit(req("a.md", null, List.of(" a ", "B"))); // 키가 같지 않은 B는 다르다

        assertThat(response.tags()).containsExactly("a", "B");
        assertThat(read("a.md")).startsWith("---\nid: " + ID + "\ntags: [a, B]\n"); // 목록이 달라 고쳐 썼다

        Files.write(root.resolve("a.md"), original);
        NoteFileResponse same = service.edit(req("a.md", null, List.of(" a ", "b")));

        assertThat(bytes("a.md")).isEqualTo(original); // 값이 같으니 블록 목록 모양과 주석이 그대로다
        assertThat(same.hash()).isEqualTo(sha256(original));
    }

    @Test
    void 블록_목록_a에_a를_보내도_한_줄_목록으로_바뀌지_않는다() throws Exception {
        byte[] original = utf8("---\nid: " + ID + "\ntags:\n  - a\n---\n본문");
        Files.write(root.resolve("a.md"), original);

        editTags("a.md", "a");

        assertThat(bytes("a.md")).isEqualTo(original);
    }

    @Test
    void 태그와_본문을_한_번에_고친다() throws Exception {
        write("a.md", "---\r\nid: " + ID + "\r\ntags: [a]\r\n---\r\n옛\r\n");

        NoteFileResponse response = service.edit(req("a.md", "새\n", List.of("b")));

        assertThat(read("a.md")).isEqualTo("---\r\nid: " + ID + "\r\ntags: [b]\r\n---\r\n새\r\n");
        assertThat(response.tags()).containsExactly("b");
        assertThat(response.body()).isEqualTo("새\r\n");
    }

    @Test
    void body와_tags가_모두_null이면_쓰지_않고_지금_상태를_돌려준다() throws Exception {
        byte[] original = utf8("---\nid: " + ID + "\ntags: [a]\n---\n본문");
        Files.write(root.resolve("a.md"), original);

        NoteFileResponse response = service.edit(req("a.md", null, null));

        assertThat(bytes("a.md")).isEqualTo(original);
        assertThat(response.body()).isEqualTo("본문");
    }

    @Test
    void 쓰기_전_확인에_걸리면_409이고_파일은_그대로다() throws Exception {
        String original = "---\nid: " + ID + "\ntags:\n  - a\n  # keep me\n\n  - b\nother: 1\n---\n본문";
        write("a.md", original);
        assertThat(service.getFile("a.md").state()).isEqualTo(NoteState.REGISTERED);

        assertError(() -> editTags("a.md", "x"), HttpStatus.CONFLICT, null, "메타정보를 안전하게 쓸 수 없어 저장하지 않았습니다.");
        assertThat(read("a.md")).isEqualTo(original);
    }

    // ---- PUT: 색인, concept ----

    @Test
    void 저장하면_방금_쓴_바이트로_색인_항목을_바꾸고_폴더를_다시_읽지_않는다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: [a]\n---\n본문");
        write("b.md", "본문");
        service.get();

        NoteFileResponse response = service.edit(req("a.md", "새 본문", List.of("Java", "동시성")));

        StudyFolderResponse.FileItem item = service.get().files().get(0);
        assertThat(item.path()).isEqualTo("a.md");
        assertThat(item.tags()).containsExactly("Java", "동시성");
        assertThat(response.hash()).isEqualTo(hash("a.md"));
        assertThat(response.hash()).isEqualTo(sha256(utf8(read("a.md"))));
        verify(sync, times(1)).sync(any());
        verify(concepts, never()).save(any());
        try (var names = Files.list(root)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactlyInAnyOrder("a.md", "b.md");
        }
    }

    @Test
    void 고친_뒤에는_새_해시로_다시_고칠_수_있고_옛_해시는_409다() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: [a]\n---\n본문");
        String oldHash = hash("a.md");

        NoteFileResponse first = service.edit(new NoteEditRequest("a.md", oldHash, "1", null));
        NoteFileResponse second = service.edit(new NoteEditRequest("a.md", first.hash(), "2", null));

        assertThat(second.body()).isEqualTo("2");
        assertError(() -> service.edit(new NoteEditRequest("a.md", oldHash, "3", null)), HttpStatus.CONFLICT, null,
                "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요");
    }

    // ---- PUT: 거부 ----

    @Test
    void 해시가_다르면_409이고_파일은_그대로() throws Exception {
        write("a.md", "---\nid: " + ID + "\ntags: [a]\n---\n본문");
        String stale = hash("a.md");
        write("a.md", "---\nid: " + ID + "\ntags: [a]\n---\n다른 프로그램이 고침");

        for (String bad : new String[] {stale, null, "not-hex", ""}) {
            assertError(() -> service.edit(new NoteEditRequest("a.md", bad, "x", List.of("b"))), HttpStatus.CONFLICT,
                    null, "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요");
        }
        assertThat(read("a.md")).endsWith("다른 프로그램이 고침");
    }

    @Test
    void 해시_비교가_상태_확인보다_먼저다() throws Exception {
        write("a.md", "본문");

        assertError(() -> service.edit(new NoteEditRequest("a.md", "00", "x", List.of("b"))), HttpStatus.CONFLICT,
                null, "다른 곳에서 파일이 바뀌었습니다. 다시 불러오세요");
    }

    @Test
    void 등록되지_않은_기록은_태그를_고칠_수_없고_본문은_고칠_수_있다() throws Exception {
        write("a.md", "본문");

        assertError(() -> service.edit(new NoteEditRequest("a.md", sha("a.md"), null, List.of("x"))),
                HttpStatus.CONFLICT, null, "이 파일은 태그를 고칠 수 없습니다. 먼저 등록하세요.");
        assertError(() -> service.edit(new NoteEditRequest("a.md", sha("a.md"), "새", List.of())), HttpStatus.CONFLICT,
                null, "이 파일은 태그를 고칠 수 없습니다. 먼저 등록하세요.");
        assertThat(read("a.md")).isEqualTo("본문");

        service.edit(new NoteEditRequest("a.md", sha("a.md"), "새 본문", null));
        assertThat(read("a.md")).isEqualTo("새 본문");
    }

    @Test
    void 메타정보가_깨졌거나_id가_다른_형식이면_태그는_409이고_본문은_고칠_수_있다() throws Exception {
        String broken = "---\ntags: [x\n---\n본문";
        String foreign = "---\nid: c-0007\ntags: [x]\n---\n본문";
        write("broken.md", broken);
        write("foreign.md", foreign);

        for (String path : List.of("broken.md", "foreign.md")) {
            assertError(() -> service.edit(new NoteEditRequest(path, sha(path), null, List.of("y"))),
                    HttpStatus.CONFLICT, null, "이 파일은 태그를 고칠 수 없습니다. 메타정보를 먼저 바로잡으세요.");
        }
        assertThat(read("broken.md")).isEqualTo(broken);
        assertThat(read("foreign.md")).isEqualTo(foreign);

        service.edit(new NoteEditRequest("broken.md", sha("broken.md"), "고친 본문", null));
        service.edit(new NoteEditRequest("foreign.md", sha("foreign.md"), "고친 본문", null));
        assertThat(read("broken.md")).isEqualTo("---\ntags: [x\n---\n고친 본문");
        assertThat(read("foreign.md")).isEqualTo("---\nid: c-0007\ntags: [x]\n---\n고친 본문");
    }

    @Test
    void 읽을_수_없는_파일은_무엇이든_409다() throws Exception {
        byte[] bin = {(byte) 0xC3, (byte) 0x28};
        Files.write(root.resolve("bin.md"), bin);
        String hash = sha256(bin);

        for (NoteEditRequest request : List.of(new NoteEditRequest("bin.md", hash, "x", null),
                new NoteEditRequest("bin.md", hash, null, List.of("x")),
                new NoteEditRequest("bin.md", hash, null, null))) {
            assertError(() -> service.edit(request), HttpStatus.CONFLICT, null, "UTF-8 문서가 아니어서 고칠 수 없습니다.");
        }
        assertThat(bytes("bin.md")).isEqualTo(bin);
    }

    @Test
    void 태그_검사는_register와_같은_규칙이고_400이다() throws Exception {
        String original = "---\nid: " + ID + "\ntags: [a]\n---\n본문";
        write("a.md", original);
        String hash = sha("a.md");

        assertError(() -> service.edit(new NoteEditRequest("a.md", hash, "x", List.of())), HttpStatus.BAD_REQUEST,
                "tags", "태그를 1개 이상 입력하세요.");
        assertError(() -> service.edit(new NoteEditRequest("a.md", hash, null, List.of("ok", "  "))),
                HttpStatus.BAD_REQUEST, "tags", "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.");
        assertError(() -> service.edit(new NoteEditRequest("a.md", hash, null, List.of("a\nb"))),
                HttpStatus.BAD_REQUEST, "tags", "태그에 빈 값이나 줄바꿈을 넣을 수 없습니다.");
        assertError(() -> service.edit(new NoteEditRequest("a.md", hash, null, List.of("a\u0001"))),
                HttpStatus.BAD_REQUEST, "tags", "태그에 쓸 수 없는 문자가 있습니다.");
        assertThat(read("a.md")).isEqualTo(original); // 본문도 함께 보냈어도 쓰지 않는다
    }

    @Test
    void 경로가_학습_폴더_밖이거나_없으면_404다() throws Exception {
        write("a.md", "본문");
        write("assets/x.md", "본문");
        Files.writeString(base.resolve("outside.md"), "본문");

        for (String path : new String[] {"nope.md", "../outside.md", "assets/x.md", "a.txt", "", null,
                base.resolve("outside.md").toString()}) {
            assertError(() -> service.edit(new NoteEditRequest(path, "00", "x", null)), HttpStatus.NOT_FOUND, null,
                    "파일을 찾을 수 없습니다.");
        }
        assertThat(Files.readString(base.resolve("outside.md"))).isEqualTo("본문");
    }

    @Test
    void 학습_폴더를_찾을_수_없으면_404다() {
        when(settings.findById(AppPathSetting.SINGLE_ID)).thenReturn(Optional.empty());

        assertError(() -> service.edit(new NoteEditRequest("a.md", "00", "x", null)), HttpStatus.NOT_FOUND, null,
                "학습 폴더를 찾을 수 없습니다.");
    }

    @Test
    void id_충돌이_있어도_고칠_수_있고_id_줄은_그대로다() throws Exception {
        String line = "---\nid: " + ID + "\ntags: [x]\n---\n본문";
        write("a.md", line);
        write("b.md", line);

        NoteFileResponse response = editTags("a.md", "z");

        assertThat(response.conflictPaths()).containsExactly("b.md");
        assertThat(read("a.md")).isEqualTo("---\nid: " + ID + "\ntags: [z]\n---\n본문");
        assertThat(read("b.md")).isEqualTo(line);
    }

    @Test
    void 본문의_경계_확인이_실패하면_파일을_바꾸지_않고_임시_파일도_남기지_않는다() throws Exception {
        write("a.md", "옛");
        byte[] original = bytes("a.md");

        assertError(() -> editBody("a.md", "---\n---\n"), HttpStatus.CONFLICT, null, "본문 맨 앞에 --- 줄을 쓸 수 없습니다.");

        assertThat(bytes("a.md")).isEqualTo(original);
        try (var names = Files.list(root)) {
            assertThat(names.map(p -> p.getFileName().toString())).containsExactly("a.md");
        }
        assertThat(Arrays.equals(bytes("a.md"), original)).isTrue();
    }

    private String sha(String relative) throws Exception {
        return hash(relative);
    }
}
