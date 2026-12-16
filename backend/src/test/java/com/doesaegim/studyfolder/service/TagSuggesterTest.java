package com.doesaegim.studyfolder.service;

import com.doesaegim.studyfolder.domain.NoteFile;
import com.doesaegim.studyfolder.domain.NoteState;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class TagSuggesterTest {

    static NoteFile file(String path, String... tags) {
        return new NoteFile(path, NoteState.REGISTERED, null, "n", List.of(tags), new byte[32], null);
    }

    @Test
    void 표기는_가장_많이_쓴_것이고_같으면_처음_발견한_것() {
        Map<String, String> display = TagSuggester.displayForms(List.of(
                file("a.md", "java", "go"),
                file("b.md", "Java", "Go"),
                file("c.md", "Java")));

        assertThat(display).containsEntry("java", "Java") // Java 2회 > java 1회
                .containsEntry("go", "go");               // 1회씩이면 처음 발견한 go
    }

    @Test
    void 후보에는_등록하지_않은_파일의_태그도_들어간다() {
        NoteFile unregistered = new NoteFile("u.md", NoteState.UNREGISTERED, null, "u", List.of("새태그"), new byte[32],
                null);
        assertThat(TagSuggester.displayForms(List.of(unregistered, file("a.md", "x")))).containsKeys("새태그", "x");
    }

    @Test
    void 영문_숫자_태그는_단어_경계와_대소문자_무시() {
        assertThat(TagSuggester.appearsIn("java", "java is fun")).isTrue();
        assertThat(TagSuggester.appearsIn("java", "javascript")).isFalse();
        assertThat(TagSuggester.appearsIn("java", "nonjava")).isFalse();
        assertThat(TagSuggester.appearsIn("java", "java8")).isFalse();
        assertThat(TagSuggester.appearsIn("java", "(java)")).isTrue();
        assertThat(TagSuggester.appearsIn("java", "java의 장점")).isTrue(); // 한글 조사가 붙어도 맞는다
        assertThat(TagSuggester.appearsIn("c#", "c# 문법")).isTrue();
        assertThat(TagSuggester.appearsIn("c++", "c++/java")).isTrue();
    }

    @Test
    void 한글이_들어간_태그는_부분_일치() {
        assertThat(TagSuggester.appearsIn("동시성", "동시성문제")).isTrue();
        assertThat(TagSuggester.appearsIn("동시성", "비동시성")).isTrue();
        assertThat(TagSuggester.appearsIn("락", "스레드")).isFalse();
        assertThat(TagSuggester.appearsIn("java 스레드", "javaz스레드")).isFalse(); // 한글 태그 전체가 부분 문자열로 있어야 한다
        assertThat(TagSuggester.appearsIn("java 스레드", "java 스레드란")).isTrue();
    }

    @Test
    void 본문_매칭은_NFC와_대소문자를_맞춘다() {
        String nfdBody = java.text.Normalizer.normalize("동시성 문제", java.text.Normalizer.Form.NFD);
        Map<String, String> display = Map.of("동시성", "동시성", "java", "Java");
        assertThat(TagSuggester.prefill(List.of(), display, nfdBody + " JAVA")).containsExactlyInAnyOrder("동시성", "Java");
    }

    @Test
    void 원래_tags를_먼저_넣고_같은_키는_다시_넣지_않는다() {
        Map<String, String> display = Map.of("java", "Java", "spring", "Spring");
        assertThat(TagSuggester.prefill(List.of("JAVA"), display, "java spring"))
                .containsExactly("JAVA", "Spring");
    }

    @Test
    void 본문은_front_matter를_뺀_것이다() {
        assertThat(TagSuggester.body("---\ntitle: x\n---\n본문\r\n둘째")).isEqualTo("본문\r\n둘째");
        assertThat(TagSuggester.body("﻿---\r\ntitle: x\r\n---\r\n본문")).isEqualTo("본문");
        assertThat(TagSuggester.body("---\n---\n본문")).isEqualTo("본문");
        assertThat(TagSuggester.body("그냥 본문\n---\n구분선")).isEqualTo("그냥 본문\n---\n구분선");
        assertThat(TagSuggester.body("---\n닫지 않음\n본문")).isEqualTo("---\n닫지 않음\n본문");
        assertThat(TagSuggester.body("---\nid: x\n---")).isEmpty();
        assertThat(TagSuggester.body("")).isEmpty();
    }
}
