package com.doesaegim.studyfolder;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 태그 자동완성 후보와 등록할 때 미리 채우는 태그 (데이터 설계 8절). */
final class TagSuggester {

    private static final Pattern LINE_BREAK = Pattern.compile("\r\n|\n|\r");

    private TagSuggester() {
    }

    /**
     * 학습 폴더 모든 파일의 태그. 비교용 키 → 보여 줄 표기. 가장 많이 쓴 표기, 같으면 처음 발견한 표기.
     * 키 순으로 정렬한다.
     */
    static Map<String, String> displayForms(List<NoteFile> files) {
        Map<String, Map<String, Integer>> counts = new LinkedHashMap<>();
        for (NoteFile file : files) {
            for (String tag : file.tags()) {
                String key = FrontMatterParser.tagKey(tag);
                if (!key.isEmpty()) {
                    counts.computeIfAbsent(key, k -> new LinkedHashMap<>()).merge(tag, 1, Integer::sum);
                }
            }
        }
        Map<String, String> display = new TreeMap<>();
        counts.forEach((key, spellings) -> {
            String best = null;
            int bestCount = 0;
            for (Map.Entry<String, Integer> e : spellings.entrySet()) {
                if (e.getValue() > bestCount) { // 같으면 처음 발견한 표기를 둔다
                    best = e.getKey();
                    bestCount = e.getValue();
                }
            }
            display.put(key, best);
        });
        return display;
    }

    /** 그 파일에 원래 있던 태그를 먼저, 그다음 후보 중 본문에 나오는 태그를 넣는다. */
    static List<String> prefill(List<String> existing, Map<String, String> display, String body) {
        List<String> result = new ArrayList<>();
        List<String> seen = new ArrayList<>();
        for (String tag : existing) {
            seen.add(FrontMatterParser.tagKey(tag));
            result.add(tag);
        }
        String text = Normalizer.normalize(body, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        for (Map.Entry<String, String> e : display.entrySet()) {
            if (!seen.contains(e.getKey()) && appearsIn(e.getKey(), text)) {
                result.add(e.getValue());
            }
        }
        return result;
    }

    /**
     * 한글이 들어간 태그는 부분 일치, 그 밖의 태그는 단어 경계 + 대소문자 무시다.
     * 단어 경계는 앞뒤가 영문·숫자·_ 가 아닌 것으로 본다(한글 조사가 붙은 "Java의"는 맞는다).
     *
     * @param key       비교용 키(NFC, 소문자)
     * @param lowerBody NFC, 소문자로 바꾼 본문
     */
    static boolean appearsIn(String key, String lowerBody) {
        if (hasHangul(key)) {
            return lowerBody.contains(key);
        }
        return Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(key) + "(?![A-Za-z0-9_])")
                .matcher(lowerBody).find();
    }

    private static boolean hasHangul(String s) {
        return s.codePoints().anyMatch(cp -> Character.UnicodeScript.of(cp) == Character.UnicodeScript.HANGUL);
    }

    /** BOM과 front matter(첫 줄 --- 부터 닫는 --- 까지)를 뺀 본문. front matter가 없으면 전체. */
    static String body(String text) {
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        Matcher m = LINE_BREAK.matcher(text);
        int pos = 0;
        boolean first = true;
        while (true) {
            int lineEnd = m.find(pos) ? m.start() : text.length();
            int next = lineEnd < text.length() ? m.end() : text.length();
            String line = text.substring(pos, lineEnd);
            if (first) {
                if (!FrontMatterParser.isDelimiter(line)) {
                    return text;
                }
                first = false;
            } else if (FrontMatterParser.isDelimiter(line)) {
                return text.substring(next);
            }
            if (lineEnd >= text.length()) {
                return text; // 닫는 ---가 없으면 front matter가 없는 파일
            }
            pos = next;
        }
    }
}
