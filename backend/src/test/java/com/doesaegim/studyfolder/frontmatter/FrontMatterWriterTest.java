package com.doesaegim.studyfolder.frontmatter;

import com.doesaegim.concept.domain.Concept;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import org.junit.jupiter.api.Test;

class FrontMatterWriterTest {

    static final String ID = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34";
    static final String BOM = "\uFEFF";

    static String write(String original, String... tags) throws Exception {
        return FrontMatterWriter.write(original, ID, List.of(tags));
    }

    @Test
    void front_matter가_없으면_맨_위에_새로_만든다() throws Exception {
        assertThat(write("# 제목\n본문\n", "Java"))
                .isEqualTo("---\nid: " + ID + "\ntags: [Java]\n---\n# 제목\n본문\n");
    }

    @Test
    void 빈_파일도_만든다() throws Exception {
        assertThat(write("", "Java")).isEqualTo("---\nid: " + ID + "\ntags: [Java]\n---\n");
    }

    @Test
    void 닫는_구분선이_없으면_front_matter가_없는_파일이라_위에_새로_만든다() throws Exception {
        assertThat(write("---\n본문\n", "a")).isEqualTo("---\nid: " + ID + "\ntags: [a]\n---\n---\n본문\n");
    }

    @Test
    void front_matter는_있는데_id와_tags가_없으면_맨_앞에_id_tags_순서로_넣는다() throws Exception {
        assertThat(write("---\naliases: [a]\nvisuals: [x.html]\n---\n본문", "Java", "동시성"))
                .isEqualTo("---\nid: " + ID + "\ntags: [Java, 동시성]\naliases: [a]\nvisuals: [x.html]\n---\n본문");
    }

    @Test
    void 빈_front_matter에도_넣는다() throws Exception {
        assertThat(write("---\n---\n본문", "a")).isEqualTo("---\nid: " + ID + "\ntags: [a]\n---\n본문");
    }

    @Test
    void 값이_빈_id_줄은_새_줄을_넣지_않고_그_자리에_값을_채운다() throws Exception {
        for (String blank : List.of("id:", "id: \"\"", "id: ''", "id: null", "id: ~", "id:   # 메모")) {
            String result = write("---\ntitle: x\n" + blank + "\nsummary: y\n---\n본문", "a");
            assertThat(result).as(blank)
                    .isEqualTo("---\ntags: [a]\ntitle: x\nid: " + ID + "\nsummary: y\n---\n본문");
        }
    }

    @Test
    void tags만_있고_id가_없으면_tags는_그_자리에서_바꾸고_id는_맨_앞에_넣는다() throws Exception {
        assertThat(write("---\ntitle: x\ntags: [old]\nsummary: y\n---\n", "new"))
                .isEqualTo("---\nid: " + ID + "\ntitle: x\ntags: [new]\nsummary: y\n---\n");
    }

    @Test
    void 블록_tags_목록은_한_줄_목록_한_줄로_바꾼다() throws Exception {
        String original = "---\nid:\ntags:\n  - 옛1\n  - 옛2\nvisuals: [x]\n---\n본문";
        assertThat(write(original, "Java", "동시성"))
                .isEqualTo("---\nid: " + ID + "\ntags: [Java, 동시성]\nvisuals: [x]\n---\n본문");
    }

    @Test
    void 들여쓰기_없는_블록_목록과_다음_항목_앞의_빈_줄은_그대로_둔다() throws Exception {
        String original = "---\ntags:\n- 옛1\n- 옛2\n\n# 다음\ntitle: x\n---\n";
        assertThat(write(original, "a"))
                .isEqualTo("---\nid: " + ID + "\ntags: [a]\n\n# 다음\ntitle: x\n---\n");
    }

    @Test
    void Obsidian_속성_주석_따옴표_들여쓰기를_그대로_둔다() throws Exception {
        String original = String.join("\n",
                "---",
                "# 내 주석",
                "aliases:",
                "  - \"별칭 하나\"",
                "  - '별칭 둘'",
                "cssclasses: [wide, \"dark mode\"]",
                "created: 2024-03-11",
                "updated: 2024-03-11T10:20:30",
                "publish: true",
                "concept: 옛 이름   # 읽지 않는 줄",
                "summary: >",
                "  여러 줄",
                "  요약",
                "visuals: [assets/x/a.html]",
                "---",
                "본문 첫 줄",
                "");
        String result = write(original, "Java");
        assertThat(result).isEqualTo(original.replace("---\n# 내 주석", "---\nid: " + ID + "\ntags: [Java]\n# 내 주석"));
    }

    @Test
    void 본문은_바이트_그대로다() throws Exception {
        String body = "---\n이건 본문의 구분선\n  id: 본문의 id\ntags: 본문의 tags\r\n끝";
        String result = write("---\ntitle: x\n---\n" + body, "a");
        assertThat(result).endsWith("---\n" + body);
    }

    @Test
    void CRLF를_유지한다() throws Exception {
        String result = write("---\r\ntitle: x\r\n---\r\n본문\r\n", "Java");
        assertThat(result).isEqualTo("---\r\nid: " + ID + "\r\ntags: [Java]\r\ntitle: x\r\n---\r\n본문\r\n");
        assertThat(result.replace("\r\n", "")).doesNotContain("\n");
    }

    @Test
    void front_matter가_없던_CRLF_파일은_CRLF로_만든다() throws Exception {
        assertThat(write("본문\r\n둘째\r\n", "a"))
                .isEqualTo("---\r\nid: " + ID + "\r\ntags: [a]\r\n---\r\n본문\r\n둘째\r\n");
    }

    @Test
    void BOM을_유지한다() throws Exception {
        assertThat(write(BOM + "---\ntitle: x\n---\n본문", "a"))
                .isEqualTo(BOM + "---\nid: " + ID + "\ntags: [a]\ntitle: x\n---\n본문");
        assertThat(write(BOM + "본문", "a")).isEqualTo(BOM + "---\nid: " + ID + "\ntags: [a]\n---\n본문");
        assertThat(write("본문", "a")).doesNotStartWith(BOM);
    }

    @Test
    void 필요한_태그만_큰따옴표로_감싼다() throws Exception {
        String result = write("본문", "Java", "No", "a,b", "C#", "\"x\"", " 앞공백", "뒤공백 ", "a: b", "[z]", "@m", "&r",
                "*s", "2024", "true", "it's", "a\\b", "동시성");
        assertThat(result).contains("tags: [Java, \"No\", \"a,b\", \"C#\", \"\\\"x\\\"\", \" 앞공백\", \"뒤공백 \", "
                + "\"a: b\", \"[z]\", \"@m\", \"&r\", \"*s\", \"2024\", \"true\", it's, a\\b, 동시성]");
        // 다시 읽으면 같은 문자열이다
        FrontMatterParser.Result r = FrontMatterParser.parse(result);
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java", "No", "a,b", "C#", "\"x\"", " 앞공백", "뒤공백 ", "a: b", "[z]",
                "@m", "&r", "*s", "2024", "true", "it's", "a\\b", "동시성");
    }

    @Test
    void 큰따옴표_안의_큰따옴표와_역슬래시는_이스케이프한다() throws Exception {
        String result = write("본문", "\"q\\\"");
        assertThat(result).contains("tags: [\"\\\"q\\\\\\\"\"]");
        assertThat(FrontMatterParser.parse(result).tags()).containsExactly("\"q\\\"");
    }

    @Test
    void 쓴_결과는_파서가_다시_읽어_의도한_값이다() throws Exception {
        FrontMatterParser.Result r = FrontMatterParser.parse(write("---\ntitle: x\nid:\n---\n본문", "a", "b"));
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo(ID);
        assertThat(r.tags()).containsExactly("a", "b");
    }

    // ---- 쓰기 전 확인이 막는 경우 ----

    @Test
    void 다른_항목의_여러_줄_값_안의_가짜_id_줄만_있으면_막는다() {
        String original = "---\ntitle: \"abc\nid: 11111111-1111-1111-1111-111111111111\n\"\n---\n본문";
        assertThatThrownBy(() -> write(original, "a")).isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void tags_줄이_둘이면_막는다() {
        assertThatThrownBy(() -> write("---\ntags: [a]\ntags: [b]\n---\n", "c"))
                .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void merge_key가_있으면_막는다() {
        assertThatThrownBy(() -> write("---\nbase: &a\n  id: x\n<<: *a\n---\n", "c"))
                .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void 블록_tags_목록_사이의_주석과_빈_줄이_지워지는_경우는_막는다() {
        for (String original : List.of(
                "---\ntags:\n  - a\n  # keep me\n\n  - b\nother: 1\n---\n",
                "---\ntags:\n  # c\n  - a\n---\n",
                "---\ntags:\n\n  - a\n---\n",
                "---\ntags: # 메모\n  - a\n  # 사이\n  - b\n---\n")) {
            assertThatThrownBy(() -> write(original, "x")).as(original)
                    .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
        }
    }

    @Test
    void 블록_tags_목록_바로_아래_항목만_바꾸고_목록_뒤의_주석과_빈_줄은_남긴다() throws Exception {
        assertThat(write("---\ntags:\n  - a\n  - b\n\n  # keep\nother: 1\n---\n", "x"))
                .isEqualTo("---\nid: " + ID + "\ntags: [x]\n\n  # keep\nother: 1\n---\n");
    }

    @Test
    void merge_key_모양_태그는_큰따옴표로_감싼다() throws Exception {
        String result = write("본문", "<<", "a");
        assertThat(result).contains("tags: [\"<<\", a]");
        assertThat(FrontMatterParser.parse(result).tags()).containsExactly("<<", "a");
    }

    @Test
    void YAML이_거부하는_문자가_태그에_있으면_막는다() {
        assertThatThrownBy(() -> write("본문", "a\u0001b")).isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void 이미_깨진_front_matter는_막는다() {
        assertThatThrownBy(() -> write("---\ntitle: [a\n---\n본문", "a"))
                .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void 정규화되지_않은_태그_목록은_막는다() {
        // 중복(키가 같은 태그)을 그대로 넘기면 다시 읽은 값과 달라 막는다
        assertThatThrownBy(() -> write("본문", "Java", "java")).isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    // ---- tags만 고치기 (id 줄은 다시 쓰지 않는다) ----

    static String writeTags(String original, String... tags) throws Exception {
        return FrontMatterWriter.writeTags(original, List.of(tags));
    }

    @Test
    void writeTags는_id_줄을_따옴표와_주석까지_그대로_둔다() throws Exception {
        assertThat(writeTags("---\nid: \"" + ID + "\"  # 메모\ntags: [a]\nx: 1\n---\n본문", "b", "c"))
                .isEqualTo("---\nid: \"" + ID + "\"  # 메모\ntags: [b, c]\nx: 1\n---\n본문");
    }

    @Test
    void writeTags는_BOM과_CRLF를_지킨다() throws Exception {
        assertThat(writeTags(BOM + "---\r\nid: " + ID + "\r\ntags:\r\n  - a\r\n---\r\n본문", "b"))
                .isEqualTo(BOM + "---\r\nid: " + ID + "\r\ntags: [b]\r\n---\r\n본문");
    }

    @Test
    void writeTags는_tags_줄이_없으면_맨_앞에_넣고_id는_건드리지_않는다() throws Exception {
        assertThat(writeTags("---\nid: '" + ID + "'\n---\n", "a"))
                .isEqualTo("---\ntags: [a]\nid: '" + ID + "'\n---\n");
    }

    @Test
    void writeTags는_front_matter나_id가_없으면_막는다() {
        assertThatThrownBy(() -> writeTags("본문", "a")).isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
        assertThatThrownBy(() -> writeTags("---\ntitle: x\n---\n본문", "a"))
                .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void writeTags도_목록_사이에_주석이_있으면_막는다() {
        assertThatThrownBy(() -> writeTags("---\nid: " + ID + "\ntags:\n  - a\n  # c\n  - b\n---\n", "x"))
                .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }

    @Test
    void writeTags도_정규화되지_않은_태그는_막는다() {
        assertThatThrownBy(() -> writeTags("---\nid: " + ID + "\ntags: [a]\n---\n", "Java", "java"))
                .isInstanceOf(FrontMatterWriter.UnsafeWriteException.class);
    }}
