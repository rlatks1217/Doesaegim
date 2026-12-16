package com.doesaegim.studyfolder.frontmatter;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * 파일 맨 위 front matter의 id·tags 줄만 고쳐 쓴 새 내용을 만든다 (데이터 설계 11절). 파일은 건드리지 않는다.
 * 원래 있던 항목은 그 자리에서 바꾸고(블록 '- ' 목록이던 tags는 그 블록을 한 줄 목록 한 줄로 바꾼다),
 * 없던 항목은 front matter 맨 앞에 id, tags 순서로 넣는다. front matter가 없으면 맨 위에 새로 만든다.
 * 줄바꿈(CRLF/LF)과 BOM은 원래대로 둔다. 만든 결과는 다시 읽어 확인하고, 다르면 UnsafeWriteException이다.
 */
public final class FrontMatterWriter {

    /** 쓰기 전 확인에서 의도와 다른 결과가 나왔다. 파일을 쓰지 않는다. */
    public static final class UnsafeWriteException extends Exception {
        UnsafeWriteException(String message) {
            super(message);
        }
    }

    private static final String BOM = "\uFEFF";

    /** YAML 1.1이 문자열이 아닌 값으로 읽는 낱말. 이런 태그는 큰따옴표로 감싼다. */
    private static final Set<String> YAML_WORDS =
            Set.of("y", "n", "yes", "no", "true", "false", "on", "off", "null", "~");

    private FrontMatterWriter() {
    }

    private record Line(String content, String eol) {
        String full() {
            return content + eol;
        }
    }

    /**
     * @param original BOM을 포함한 파일 전체 내용
     * @param tags     이미 strip·NFC·중복 제거를 마친 태그
     * @return BOM을 포함한 새 파일 내용
     */
    public static String write(String original, String id, List<String> tags) throws UnsafeWriteException {
        boolean bom = original.startsWith(BOM);
        String text = bom ? original.substring(1) : original;
        String eol = detectEol(text);
        List<Line> lines = splitLines(text);

        String idLine = "id: " + id;
        String tagsLine = formatTags(tags);

        int end = closingIndex(lines);
        String result;
        if (end < 0) {
            result = "---" + eol + idLine + eol + tagsLine + eol + "---" + eol + text;
        } else {
            result = rewrite(lines, end, eol, idLine, tagsLine);
        }

        verify(text, result, id, tags, end >= 0, eol);
        return bom ? BOM + result : result;
    }

    /**
     * 이미 id가 있는 front matter에서 tags 줄만 고친다. id 줄은 한 글자도 바꾸지 않는다(따옴표·주석 포함).
     * 쓰기 전 확인(verify)과 같은 방식으로 다시 읽어 확인하고, 어긋나면 UnsafeWriteException이다.
     *
     * @param original BOM을 포함한 파일 전체 내용. front matter와 id 줄이 있어야 한다
     * @param tags     이미 strip·NFC·중복 제거를 마친 태그
     * @return BOM을 포함한 새 파일 내용
     */
    public static String writeTags(String original, List<String> tags) throws UnsafeWriteException {
        boolean bom = original.startsWith(BOM);
        String text = bom ? original.substring(1) : original;
        List<Line> lines = splitLines(text);
        int end = closingIndex(lines);
        if (end < 0 || findKey(lines, end, "id") < 0) {
            throw new UnsafeWriteException("id가 있는 메타정보를 찾을 수 없습니다.");
        }
        String originalId = FrontMatterParser.parse(text).id();
        String result = rewrite(lines, end, detectEol(text), null, formatTags(tags));
        verifyTagsOnly(text, result, originalId, tags);
        return bom ? BOM + result : result;
    }

    private static void verifyTagsOnly(String original, String result, String id, List<String> tags)
            throws UnsafeWriteException {
        FrontMatterParser.Result reread = FrontMatterParser.parse(result);
        List<String> normalized = FrontMatterParser.normalizeTags(tags);
        if (id == null || reread.metaError() || !reread.idLinePresent() || !id.equals(reread.id())
                || !normalized.equals(reread.tags()) || !normalized.equals(tags)) {
            throw new UnsafeWriteException("다시 읽은 id·tags가 의도한 값과 다릅니다.");
        }
        List<Line> originalLines = splitLines(original);
        List<Line> resultLines = splitLines(result);
        int originalEnd = closingIndex(originalLines);
        int resultEnd = closingIndex(resultLines);
        if (originalEnd < 0 || resultEnd < 0) {
            throw new UnsafeWriteException("메타정보 경계가 달라졌습니다.");
        }
        Line originalId = originalLines.get(findKey(originalLines, originalEnd, "id"));
        int resultIdIdx = findKey(resultLines, resultEnd, "id");
        if (resultIdIdx < 0 || !originalId.equals(resultLines.get(resultIdIdx))) {
            throw new UnsafeWriteException("id 줄이 달라졌습니다.");
        }
        if (!originalWithoutKeyLines(originalLines).equals(resultWithoutKeyLines(resultLines))) {
            throw new UnsafeWriteException("id·tags 줄 밖의 내용이 달라졌습니다.");
        }
    }

    // ---- 새 내용 만들기 ----

    /** idLine이 null이면 id 줄은 그대로 둔다(없던 id 줄을 새로 넣지도 않는다). */
    private static String rewrite(List<Line> lines, int end, String eol, String idLine, String tagsLine)
            throws UnsafeWriteException {
        int idIdx = findKey(lines, end, "id");
        int tagsIdx = findKey(lines, end, "tags");
        int tagsEnd = tagsIdx < 0 ? -1 : tagsRangeEnd(lines, tagsIdx, end);

        StringBuilder out = new StringBuilder();
        for (int i = 0; i < lines.size(); i++) {
            Line line = lines.get(i);
            if (i == 0) {
                out.append(line.full());
                if (idLine != null && idIdx < 0) {
                    out.append(idLine).append(eol);
                }
                if (tagsIdx < 0) {
                    out.append(tagsLine).append(eol);
                }
            } else if (idLine != null && i == idIdx) {
                out.append(idLine).append(line.eol());
            } else if (i == tagsIdx) {
                out.append(tagsLine).append(lines.get(tagsEnd).eol());
                i = tagsEnd;
            } else {
                out.append(line.full());
            }
        }
        return out.toString();
    }

    /** 맨 위 수준 key 줄 중 첫 번째. 없으면 -1. */
    private static int findKey(List<Line> lines, int end, String key) {
        for (int i = 1; i < end; i++) {
            Matcher m = FrontMatterParser.KEY_LINE.matcher(lines.get(i).content());
            if (m.matches() && m.group(1).equals(key)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * tags 줄이 차지하는 마지막 줄. 키 줄과 그 바로 아래에 이어지는 '- ' 항목 줄까지다.
     * 항목 앞이나 사이에 주석·빈 줄이 끼어 있고 그 뒤에 항목이 더 있으면, 한 줄로 바꾸면 그 줄이 지워지므로 쓰지 않는다.
     */
    private static int tagsRangeEnd(List<Line> lines, int tagsIdx, int end) throws UnsafeWriteException {
        Matcher m = FrontMatterParser.KEY_LINE.matcher(lines.get(tagsIdx).content());
        m.matches();
        String rest = m.group(2) == null ? "" : m.group(2).strip();
        if (!rest.isEmpty() && !rest.startsWith("#")) {
            return tagsIdx;
        }
        int last = tagsIdx;
        int j = tagsIdx + 1;
        while (j < end && FrontMatterParser.LIST_ITEM.matcher(lines.get(j).content()).matches()) {
            last = j;
            j++;
        }
        for (; j < end; j++) {
            String content = lines.get(j).content();
            if (content.isBlank() || content.strip().startsWith("#")) {
                continue;
            }
            if (FrontMatterParser.LIST_ITEM.matcher(content).matches()) {
                throw new UnsafeWriteException("tags 목록 사이에 주석이나 빈 줄이 있어 한 줄로 바꿀 수 없습니다.");
            }
            break;
        }
        return last;
    }
    // ---- 값 쓰기 ----

    static String formatTags(List<String> tags) {
        List<String> items = new ArrayList<>();
        for (String tag : tags) {
            items.add(needsQuotes(tag) ? quote(tag) : tag);
        }
        return "tags: [" + String.join(", ", items) + "]";
    }

    /** 다시 읽었을 때 같은 문자열이 아니게 되거나 YAML 표시 문자가 있으면 큰따옴표가 필요하다. */
    static boolean needsQuotes(String tag) {
        if (tag.isEmpty() || !tag.equals(tag.strip())) {
            return true;
        }
        for (int i = 0; i < tag.length(); i++) {
            char c = tag.charAt(i);
            if (",[]{}:#@&*".indexOf(c) >= 0 || c < 0x20) {
                return true;
            }
        }
        char first = tag.charAt(0);
        if ("\"'!%`|>?-+.".indexOf(first) >= 0 || Character.isDigit(first)) {
            return true; // 따옴표·YAML 표시 문자로 시작, 또는 숫자·날짜로 읽힐 수 있음
        }
        return tag.equals("<<") || YAML_WORDS.contains(tag.toLowerCase(java.util.Locale.ROOT)); // << 는 merge key
    }

    private static String quote(String tag) {
        return "\"" + tag.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    // ---- 쓰기 전 확인 ----

    private static void verify(String original, String result, String id, List<String> tags, boolean hadFrontMatter,
                               String eol) throws UnsafeWriteException {
        FrontMatterParser.Result reread = FrontMatterParser.parse(result);
        if (reread.metaError() || !reread.idLinePresent() || !id.equals(reread.id())
                || !FrontMatterParser.normalizeTags(tags).equals(reread.tags())
                || !FrontMatterParser.normalizeTags(tags).equals(tags)) {
            throw new UnsafeWriteException("다시 읽은 id·tags가 의도한 값과 다릅니다.");
        }
        List<String> expected = new ArrayList<>();
        List<Line> originalLines = splitLines(original);
        if (hadFrontMatter) {
            expected.addAll(originalWithoutKeyLines(originalLines));
        } else {
            expected.add("---" + eol);
            expected.add("---" + eol);
            originalLines.forEach(l -> expected.add(l.full()));
        }
        if (!expected.equals(resultWithoutKeyLines(splitLines(result)))) {
            throw new UnsafeWriteException("id·tags 줄 밖의 내용이 달라졌습니다.");
        }
    }

    /**
     * 원본에서 id 줄, tags 줄, tags 줄 바로 아래에 이어지는 '- ' 항목 줄만 뺀 나머지.
     * 쓰기 쪽의 범위 계산(tagsRangeEnd)과 따로 계산해서, 범위가 틀려 다른 줄이 지워졌으면 결과와 어긋나게 한다.
     */
    private static List<String> originalWithoutKeyLines(List<Line> lines) {
        List<String> rest = new ArrayList<>();
        int end = closingIndex(lines);
        int idIdx = end < 0 ? -1 : findKey(lines, end, "id");
        int tagsIdx = end < 0 ? -1 : findKey(lines, end, "tags");
        int skipUntil = -1;
        if (tagsIdx >= 0) {
            Matcher m = FrontMatterParser.KEY_LINE.matcher(lines.get(tagsIdx).content());
            m.matches();
            String value = m.group(2) == null ? "" : m.group(2).strip();
            skipUntil = tagsIdx;
            if (value.isEmpty() || value.startsWith("#")) {
                while (skipUntil + 1 < end
                        && FrontMatterParser.LIST_ITEM.matcher(lines.get(skipUntil + 1).content()).matches()) {
                    skipUntil++;
                }
            }
        }
        for (int i = 0; i < lines.size(); i++) {
            if (i == idIdx || (tagsIdx >= 0 && i >= tagsIdx && i <= skipUntil)) {
                continue;
            }
            rest.add(lines.get(i).full());
        }
        return rest;
    }

    /** 결과에서 새로 쓴 id 줄과 한 줄짜리 tags 줄만 뺀 나머지. */
    private static List<String> resultWithoutKeyLines(List<Line> lines) {
        List<String> rest = new ArrayList<>();
        int end = closingIndex(lines);
        int idIdx = end < 0 ? -1 : findKey(lines, end, "id");
        int tagsIdx = end < 0 ? -1 : findKey(lines, end, "tags");
        for (int i = 0; i < lines.size(); i++) {
            if (i != idIdx && i != tagsIdx) {
                rest.add(lines.get(i).full());
            }
        }
        return rest;
    }
    // ---- 줄 나누기 ----

    /** 닫는 --- 줄 번호. 첫 줄이 --- 가 아니거나 닫는 줄이 없으면 -1 (front matter 없음). */
    private static int closingIndex(List<Line> lines) {
        if (lines.isEmpty() || !FrontMatterParser.isDelimiter(lines.get(0).content())) {
            return -1;
        }
        for (int i = 1; i < lines.size(); i++) {
            if (FrontMatterParser.isDelimiter(lines.get(i).content())) {
                return i;
            }
        }
        return -1;
    }

    public static String detectEol(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '\r') {
                return i + 1 < text.length() && text.charAt(i + 1) == '\n' ? "\r\n" : "\r";
            }
            if (c == '\n') {
                return "\n";
            }
        }
        return "\n";
    }

    /** \r\n, \n, \r 로 나눈다(FrontMatterParser와 같다). 줄바꿈 문자는 각 줄에 붙여 둔다. */
    private static List<Line> splitLines(String text) {
        List<Line> lines = new ArrayList<>();
        int start = 0;
        int i = 0;
        while (i < text.length()) {
            char c = text.charAt(i);
            if (c == '\n' || c == '\r') {
                int len = c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n' ? 2 : 1;
                lines.add(new Line(text.substring(start, i), text.substring(i, i + len)));
                i += len;
                start = i;
            } else {
                i++;
            }
        }
        if (start < text.length()) {
            lines.add(new Line(text.substring(start), ""));
        }
        return lines;
    }
}
