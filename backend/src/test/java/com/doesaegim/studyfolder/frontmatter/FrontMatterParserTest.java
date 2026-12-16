package com.doesaegim.studyfolder.frontmatter;

import com.doesaegim.concept.domain.Concept;

import static org.assertj.core.api.Assertions.assertThat;

import java.text.Normalizer;
import java.util.List;
import org.junit.jupiter.api.Test;

class FrontMatterParserTest {

    static FrontMatterParser.Result parse(String... lines) {
        return FrontMatterParser.parse("---\n" + String.join("\n", lines) + "\n---\n본문\n");
    }

    @Test
    void front_matter가_없으면_id도_없다() {
        FrontMatterParser.Result r = FrontMatterParser.parse("# 제목\n본문\n");
        assertThat(r.metaError()).isFalse();
        assertThat(r.idLinePresent()).isFalse();
        assertThat(r.id()).isNull();
    }

    @Test
    void 첫줄이_구분선인데_닫는_구분선이_없으면_front_matter가_없다() {
        FrontMatterParser.Result r = FrontMatterParser.parse("---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\ntags: [a]\n본문");
        assertThat(r.metaError()).isFalse();
        assertThat(r.idLinePresent()).isFalse();
    }

    @Test
    void 모양1_id_한줄_값과_모양2_한줄_목록() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: [Java, 동시성]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void 모양3_아래로_이어지는_목록() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags:", "  - Java", "  - 동시성", "visuals: [a.html]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void 모양3_들여쓰기_없는_목록도_읽는다() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags:", "- Java", "- 동시성");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void 따옴표_세_가지() {
        FrontMatterParser.Result r = parse("id: \"3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\"", "tags: [No, \"a, b\", 'it''s', \"say \\\"hi\\\"\"]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        // YAML 1.1이라면 No가 false가 되지만 줄 해석기는 문자열 그대로 읽는다
        assertThat(r.tags()).containsExactly("No", "a, b", "it's", "say \"hi\"");
    }

    @Test
    void 작은따옴표_id와_목록_항목의_따옴표() {
        FrontMatterParser.Result r = parse("id: '3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007'", "tags:", "  - \"Java\"", "  - 'x y'");
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        assertThat(r.tags()).containsExactly("Java", "x y");
    }

    @Test
    void 줄_끝_주석을_무시한다() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007   # 번호", "tags: [Java]  # 분류");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        assertThat(r.tags()).containsExactly("Java");
    }

    @Test
    void tags가_한줄_문자열이면_태그_1개() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: Java, 동시성");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java, 동시성");
    }

    @Test
    void 태그는_NFC이고_비교용_키가_같으면_처음_표기만_남긴다() {
        String decomposed = Normalizer.normalize("동시성", Normalizer.Form.NFD);
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: [Java, java, \" JAVA \", " + decomposed + ", 동시성]");
        assertThat(r.tags()).containsExactly("Java", "동시성");
        assertThat(r.tags().get(1)).isEqualTo(Normalizer.normalize("동시성", Normalizer.Form.NFC));
    }

    @Test
    void 비교용_키는_Locale_ROOT_소문자() {
        assertThat(FrontMatterParser.tagKey("  İSTANBUL ")).isEqualTo("i̇stanbul");
    }

    @Test
    void 빈_tags와_tags_없음은_빈_목록() {
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: []").tags()).isEmpty();
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags:").tags()).isEmpty();
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007").tags()).isEmpty();
    }

    @Test
    void concept_줄은_읽지_않는다() {
        FrontMatterParser.Result r = parse("concept: 옛 이름", "id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: [a]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
    }

    @Test
    void 닫는_대괄호가_없으면_META_ERROR이지만_id는_읽는다() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: [Java, 동시성");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SYNTAX_ERROR);
    }

    @Test
    void YAML_문법이_틀리면_META_ERROR() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "title: [a", "tags: [b]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
    }

    @Test
    void 허용_모양_밖은_META_ERROR() {
        // 여러 줄로 이어지는 값, 블록 스칼라, 중첩, 알 수 없는 이스케이프, 두 줄에 걸친 목록
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: |", "  a").metaError()).isTrue();
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags:", "  - a", "    b").metaError()).isTrue();
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: \"a\\tb\"").metaError()).isTrue();
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: [a,", "  b]").metaError()).isTrue();
        assertThat(parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "tags: [a,,b]").metaError()).isTrue();
        assertThat(parse("id: [3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007]").metaError()).isTrue();
    }

    @Test
    void 허용_모양_밖의_id는_META_ERROR이고_id를_못_읽는다() {
        FrontMatterParser.Result r = parse("id: [3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007]", "tags: [a]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.idLinePresent()).isTrue();
        assertThat(r.id()).isNull();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
    }

    @Test
    void 중복_키는_META_ERROR() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007", "id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0008");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isNull();
    }

    @Test
    void 따옴표_친_키는_허용_모양_밖() {
        FrontMatterParser.Result r = parse("\"id\": 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isNull();
    }

    @Test
    void 형식이_다른_id는_id_줄은_있고_id는_null() {
        for (String bad : List.of("20240311-note", "c-0007", "C-0007", "c-7",
                "3F2B8C1E-9A4D-4E7B-B1C2-7D9E0F6A5B34", // 대문자 UUID
                "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b3", // 한 자리 모자람
                "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34x", // 한 자리 넘침
                "3f2b8c1e9a4d4e7bb1c27d9e0f6a5b34", // 하이픈 없음
                "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5bzz", // 16진수 아님
                "\" 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34\"")) {
            FrontMatterParser.Result r = parse("id: " + bad, "tags: [a]");
            assertThat(r.metaError()).as(bad).isFalse();
            assertThat(r.idLinePresent()).as(bad).isTrue();
            assertThat(r.id()).as(bad).isNull();
        }
    }

    @Test
    void 소문자_UUID만_받고_버전_숫자는_검사하지_않는다() {
        String v4 = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34";
        String noVersion = "00000000-0000-0000-0000-000000000000";
        assertThat(parse("id: " + v4).id()).isEqualTo(v4);
        assertThat(parse("id: " + noVersion).id()).isEqualTo(noVersion);
    }

    @Test
    void 줄_해석기가_찾은_id가_다른_항목의_여러_줄_값_안이면_YAML에_없는_키라_META_ERROR() {
        FrontMatterParser.Result r = parse("title: \"abc", "id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "\"",
                "tags: [Java]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
        assertThat(r.id()).isNull();
        assertThat(r.tags()).isEmpty();
    }

    @Test
    void 여러_줄_flow_목록_안의_id_줄도_META_ERROR() {
        FrontMatterParser.Result r = parse("aliases: [a,", "id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "]",
                "tags: [Java]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
        assertThat(r.id()).isNull();
    }

    @Test
    void 여러_줄_값_안의_tags_줄도_META_ERROR() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "title: \"abc", "tags: [Java]", "\"");
        assertThat(r.metaError()).isTrue();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
        assertThat(r.id()).isNull();
    }

    @Test
    void 블록_스칼라_아래_들여쓴_줄은_줄_해석기가_키로_읽지_않고_들여쓰기_없는_줄은_진짜_키() {
        // 들여쓴 "  id: ..."는 KEY_LINE에 맞지 않아 읽지 않는다
        FrontMatterParser.Result indented = parse("note: |", "  id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "tags: [a]");
        assertThat(indented.metaError()).isFalse();
        assertThat(indented.idLinePresent()).isFalse();
        // 들여쓰기 없는 줄은 블록이 끝난 뒤의 진짜 키다
        FrontMatterParser.Result real = parse("note: |", "  text", "id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "tags: [a]");
        assertThat(real.metaError()).isFalse();
        assertThat(real.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34");
    }

    private static final String UUID1 = "3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34";

    private static void assertShapeErrorWithoutId(FrontMatterParser.Result r) {
        assertThat(r.metaError()).isTrue();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
        assertThat(r.id()).isNull();
        assertThat(r.tags()).isEmpty();
    }

    @Test
    void 가짜_id_줄이_있고_진짜_id_키는_따옴표_키라_줄_해석기가_못_읽으면_META_ERROR() {
        assertShapeErrorWithoutId(parse("summary: \"a", "id: " + UUID1, "\"",
                "\"id\": 11111111-1111-1111-1111-111111111111", "tags: [a]"));
    }

    @Test
    void explicit_key_id는_줄_해석기가_못_읽으므로_META_ERROR() {
        FrontMatterParser.Result r = parse("? id", ": " + UUID1, "tags: [a]");
        assertShapeErrorWithoutId(r);
        assertThat(r.idLinePresent()).isTrue();
    }

    @Test
    void merge_key가_있으면_id가_몰래_들어올_수_있어_META_ERROR() {
        assertShapeErrorWithoutId(parse("base: &a", "  id: " + UUID1, "<<: *a", "tags: [a]"));
    }

    @Test
    void 가짜_tags_줄과_진짜_따옴표_tags_키도_META_ERROR() {
        assertShapeErrorWithoutId(parse("id: " + UUID1, "note: \"a", "tags: [evil]", "\"", "'tags': [b]"));
    }

    @Test
    void 정상_Obsidian_front_matter는_META_ERROR가_아니다() {
        FrontMatterParser.Result r = parse(
                "# 주석",
                "aliases:",
                "  - 별칭 하나",
                "  - 별칭 둘",
                "cssclasses: [wide, \"dark mode\"]",
                "created: 2024-03-11",
                "updated: 2024-03-11T10:20:30",
                "publish: true",
                "summary: >",
                "  여러 줄",
                "  요약",
                "id: " + UUID1 + "  # 주석",
                "tags:",
                "  - Java",
                "  - 동시성");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo(UUID1);
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void CRLF와_BOM이_있어도_줄_번호가_맞는다() {
        String text = "﻿---\r\ntitle: x\r\nid: " + UUID1 + "\r\ntags: [a]\r\n---\r\n본문";
        // BOM은 StudyFolderReader가 떼고 넘기므로 여기서는 뗀 뒤의 모양을 쓴다
        FrontMatterParser.Result r = FrontMatterParser.parse(text.substring(1));
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo(UUID1);
    }

    @Test
    void id_다음_줄이_들여쓰지_않은_항목이면_YAML로는_id가_목록이라_META_ERROR() {
        for (String[] lines : new String[][] {
                {"id:", "- a"},
                {"id:", "# 주석", "", "- a"},
                {"id:", "  - a"},
                {"id: \"\"", "- a"}}) {
            FrontMatterParser.Result r = parse(lines);
            assertThat(r.metaError()).as(String.join("|", lines)).isTrue();
            assertThat(r.id()).isNull();
        }
    }

    @Test
    void id_다음_줄이_다른_키면_빈_id_줄로_본다() {
        FrontMatterParser.Result r = parse("id:", "tags:", "- a");
        assertThat(r.metaError()).isFalse();
        assertThat(r.idLinePresent()).isFalse();
        assertThat(r.tags()).containsExactly("a");
    }

    @Test
    void YAML_문법이_틀리면_줄_해석기가_찾은_키가_있어도_SYNTAX_ERROR() {
        FrontMatterParser.Result r = parse("title: \"abc", "id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "tags: [Java]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SYNTAX_ERROR);
    }

    @Test
    void 줄바꿈이_CRLF여도_읽는다() {
        FrontMatterParser.Result r = FrontMatterParser.parse("---\r\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\r\ntags: [a]\r\n---\r\n본문");
        assertThat(r.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
        assertThat(r.tags()).containsExactly("a");
    }

    @Test
    void 값이_빈_id_줄은_id_줄이_없는_것과_같다() {
        for (String idLine : List.of("id:", "id: ", "id: \"\"", "id: ''", "id: null", "id: Null", "id: NULL", "id: ~", "id: # 나중에")) {
            FrontMatterParser.Result r = parse(idLine, "tags: [a]");
            assertThat(r.metaError()).as(idLine).isFalse();
            assertThat(r.idLinePresent()).as(idLine).isFalse();
            assertThat(r.id()).as(idLine).isNull();
            assertThat(r.tags()).as(idLine).containsExactly("a");
        }
    }

    @Test
    void 따옴표로_감싼_null은_빈_값이_아니라_형식이_다른_id() {
        for (String idLine : List.of("id: \"null\"", "id: '~'")) {
            FrontMatterParser.Result r = parse(idLine, "tags: [a]");
            assertThat(r.metaError()).as(idLine).isFalse();
            assertThat(r.idLinePresent()).as(idLine).isTrue();
            assertThat(r.id()).as(idLine).isNull();
        }
    }

    @Test
    void 값이_빈_id_줄이_두_개면_모양_오류() {
        assertThat(parse("id:", "id:", "tags: [a]").metaError()).isTrue();
    }

    @Test
    void 값이_빈_tags_줄은_태그_없음() {
        for (String tagsLine : List.of("tags: null", "tags: Null", "tags: NULL", "tags: ~", "tags: \"\"", "tags: ''")) {
            FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", tagsLine);
            assertThat(r.metaError()).as(tagsLine).isFalse();
            assertThat(r.tags()).as(tagsLine).isEmpty();
        }
    }

    @Test
    void 따옴표로_감싼_null_태그는_글자_그대로_태그_하나() {
        FrontMatterParser.Result r = parse("id: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34", "tags: \"null\"");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("null");
    }

    // ---- 본문 경계 (parse와 같은 규칙) ----

    @Test
    void bodyStart는_닫는_구분선_줄과_그_줄바꿈_바로_뒤다() {
        assertThat(FrontMatterParser.bodyStart("---\na: 1\n---\n본문")).isEqualTo("---\na: 1\n---\n".length());
        assertThat(FrontMatterParser.bodyStart("---\r\na: 1\r\n---\r\n본문")).isEqualTo("---\r\na: 1\r\n---\r\n".length());
        assertThat(FrontMatterParser.bodyStart("---\ra: 1\r---\r본문")).isEqualTo("---\ra: 1\r---\r".length());
        assertThat(FrontMatterParser.bodyStart("---\n---")).isEqualTo(7);
        assertThat(FrontMatterParser.bodyStart("---\na: 1\n---\n---\n")).isEqualTo("---\na: 1\n---\n".length());
    }

    @Test
    void bodyStart는_front_matter가_없으면_0이다() {
        assertThat(FrontMatterParser.bodyStart("")).isZero();
        assertThat(FrontMatterParser.bodyStart("본문\n---\n")).isZero();
        assertThat(FrontMatterParser.bodyStart("---\n닫지 않음\n")).isZero();
        assertThat(FrontMatterParser.bodyStart("\n---\na: 1\n---\n")).isZero();
    }

    @Test
    void bodyStart가_있는_글은_parse도_front_matter로_읽고_없는_글은_NONE이다() {
        String with = "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [x]\n---\n본문";
        String without = "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\n본문";

        assertThat(FrontMatterParser.bodyStart(with)).isPositive();
        assertThat(FrontMatterParser.parse(with).idLinePresent()).isTrue();
        assertThat(FrontMatterParser.bodyStart(without)).isZero();
        assertThat(FrontMatterParser.parse(without)).isSameAs(FrontMatterParser.Result.NONE);
    }}
