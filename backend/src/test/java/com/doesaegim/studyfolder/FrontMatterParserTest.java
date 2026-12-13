package com.doesaegim.studyfolder;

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
        FrontMatterParser.Result r = FrontMatterParser.parse("---\nid: c-0007\ntags: [a]\n본문");
        assertThat(r.metaError()).isFalse();
        assertThat(r.idLinePresent()).isFalse();
    }

    @Test
    void 모양1_id_한줄_값과_모양2_한줄_목록() {
        FrontMatterParser.Result r = parse("id: c-0007", "tags: [Java, 동시성]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("c-0007");
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void 모양3_아래로_이어지는_목록() {
        FrontMatterParser.Result r = parse("id: c-0007", "tags:", "  - Java", "  - 동시성", "visuals: [a.html]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void 모양3_들여쓰기_없는_목록도_읽는다() {
        FrontMatterParser.Result r = parse("id: c-0007", "tags:", "- Java", "- 동시성");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java", "동시성");
    }

    @Test
    void 따옴표_세_가지() {
        FrontMatterParser.Result r = parse("id: \"c-0007\"", "tags: [No, \"a, b\", 'it''s', \"say \\\"hi\\\"\"]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("c-0007");
        // YAML 1.1이라면 No가 false가 되지만 줄 해석기는 문자열 그대로 읽는다
        assertThat(r.tags()).containsExactly("No", "a, b", "it's", "say \"hi\"");
    }

    @Test
    void 작은따옴표_id와_목록_항목의_따옴표() {
        FrontMatterParser.Result r = parse("id: 'c-0007'", "tags:", "  - \"Java\"", "  - 'x y'");
        assertThat(r.id()).isEqualTo("c-0007");
        assertThat(r.tags()).containsExactly("Java", "x y");
    }

    @Test
    void 줄_끝_주석을_무시한다() {
        FrontMatterParser.Result r = parse("id: c-0007   # 번호", "tags: [Java]  # 분류");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("c-0007");
        assertThat(r.tags()).containsExactly("Java");
    }

    @Test
    void tags가_한줄_문자열이면_태그_1개() {
        FrontMatterParser.Result r = parse("id: c-0007", "tags: Java, 동시성");
        assertThat(r.metaError()).isFalse();
        assertThat(r.tags()).containsExactly("Java, 동시성");
    }

    @Test
    void 태그는_NFC이고_비교용_키가_같으면_처음_표기만_남긴다() {
        String decomposed = Normalizer.normalize("동시성", Normalizer.Form.NFD);
        FrontMatterParser.Result r = parse("id: c-0007", "tags: [Java, java, \" JAVA \", " + decomposed + ", 동시성]");
        assertThat(r.tags()).containsExactly("Java", "동시성");
        assertThat(r.tags().get(1)).isEqualTo(Normalizer.normalize("동시성", Normalizer.Form.NFC));
    }

    @Test
    void 비교용_키는_Locale_ROOT_소문자() {
        assertThat(FrontMatterParser.tagKey("  İSTANBUL ")).isEqualTo("i̇stanbul");
    }

    @Test
    void 빈_tags와_tags_없음은_빈_목록() {
        assertThat(parse("id: c-0007", "tags: []").tags()).isEmpty();
        assertThat(parse("id: c-0007", "tags:").tags()).isEmpty();
        assertThat(parse("id: c-0007").tags()).isEmpty();
    }

    @Test
    void concept_줄은_읽지_않는다() {
        FrontMatterParser.Result r = parse("concept: 옛 이름", "id: c-0007", "tags: [a]");
        assertThat(r.metaError()).isFalse();
        assertThat(r.id()).isEqualTo("c-0007");
    }

    @Test
    void 닫는_대괄호가_없으면_META_ERROR이지만_id는_읽는다() {
        FrontMatterParser.Result r = parse("id: c-0007", "tags: [Java, 동시성");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isEqualTo("c-0007");
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SYNTAX_ERROR);
    }

    @Test
    void YAML_문법이_틀리면_META_ERROR() {
        FrontMatterParser.Result r = parse("id: c-0007", "title: [a", "tags: [b]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isEqualTo("c-0007");
    }

    @Test
    void 허용_모양_밖은_META_ERROR() {
        // 여러 줄로 이어지는 값, 블록 스칼라, 중첩, 알 수 없는 이스케이프, 두 줄에 걸친 목록
        assertThat(parse("id: c-0007", "tags: |", "  a").metaError()).isTrue();
        assertThat(parse("id: c-0007", "tags:", "  - a", "    b").metaError()).isTrue();
        assertThat(parse("id: c-0007", "tags: \"a\\tb\"").metaError()).isTrue();
        assertThat(parse("id: c-0007", "tags: [a,", "  b]").metaError()).isTrue();
        assertThat(parse("id: c-0007", "tags: [a,,b]").metaError()).isTrue();
        assertThat(parse("id: [c-0007]").metaError()).isTrue();
    }

    @Test
    void 허용_모양_밖의_id는_META_ERROR이고_id를_못_읽는다() {
        FrontMatterParser.Result r = parse("id: [c-0007]", "tags: [a]");
        assertThat(r.metaError()).isTrue();
        assertThat(r.idLinePresent()).isTrue();
        assertThat(r.id()).isNull();
        assertThat(r.metaErrorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
    }

    @Test
    void 중복_키는_META_ERROR() {
        FrontMatterParser.Result r = parse("id: c-0007", "id: c-0008");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isNull();
    }

    @Test
    void 따옴표_친_키는_허용_모양_밖() {
        FrontMatterParser.Result r = parse("\"id\": c-0007");
        assertThat(r.metaError()).isTrue();
        assertThat(r.id()).isNull();
    }

    @Test
    void 형식이_다른_id는_id_줄은_있고_id는_null() {
        for (String bad : List.of("20240311-note", "C-0007", "c-7", "c-0007x", "\" c-0007\"", "c-12345678901234567890")) {
            FrontMatterParser.Result r = parse("id: " + bad, "tags: [a]");
            assertThat(r.metaError()).as(bad).isFalse();
            assertThat(r.idLinePresent()).as(bad).isTrue();
            assertThat(r.id()).as(bad).isNull();
        }
    }

    @Test
    void 숫자_4자리_이상_id만_받는다() {
        assertThat(parse("id: c-0007").id()).isEqualTo("c-0007");
        assertThat(parse("id: c-10000").id()).isEqualTo("c-10000");
    }

    @Test
    void 줄바꿈이_CRLF여도_읽는다() {
        FrontMatterParser.Result r = FrontMatterParser.parse("---\r\nid: c-0007\r\ntags: [a]\r\n---\r\n본문");
        assertThat(r.id()).isEqualTo("c-0007");
        assertThat(r.tags()).containsExactly("a");
    }
}
