package com.doesaegim.studyfolder.frontmatter;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;

/**
 * front matter에서 id, tags만 줄 단위로 읽는다 (데이터 설계 6절).
 * 허용 모양: id 한 줄 값 / tags 한 줄 목록 / tags 아래로 이어지는 '- ' 목록. 값은 따옴표 없음, 큰따옴표, 작은따옴표.
 * SnakeYAML은 front matter 전체의 문법 검사에만 쓰고 값은 읽지 않는다(YAML 1.1이 값을 바꿔 읽기 때문).
 */
public final class FrontMatterParser {

    public static final String SYNTAX_ERROR = "메타정보(맨 위 --- 사이)의 문법이 올바르지 않습니다.";
    public static final String SHAPE_ERROR = "id 또는 tags의 모양이 올바르지 않습니다.";

    /** 소문자 UUID만. 길이는 정규식이 정한다(36자). 버전 숫자는 검사하지 않는다. */
    static final Pattern ID_FORMAT =
            Pattern.compile("^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$");

    static final Pattern KEY_LINE = Pattern.compile("^(id|tags)[ \\t]*:(?:[ \\t](.*))?$");
    static final Pattern LIST_ITEM = Pattern.compile("^[ \\t]*-(?:[ \\t]+(.*))?$");

    private FrontMatterParser() {
    }

    /**
     * @param metaError       YAML 문법 오류이거나 id·tags가 허용 모양 밖
     * @param idLinePresent   id 줄이 있음(값이 형식 밖이어도)
     * @param id              형식에 맞고 읽을 수 있는 id. 아니면 null (META_ERROR 파일에서도 읽을 수 있으면 값이 있다)
     * @param tags            NFC, 한 파일 안의 중복 제거. metaError이면 빈 목록
     */
    public record Result(boolean metaError, String metaErrorMessage, boolean idLinePresent, String id, List<String> tags) {
        static final Result NONE = new Result(false, null, false, null, List.of());
    }

    /** text는 BOM을 뺀 파일 전체 내용. */
    public static Result parse(String text) {
        Boundary boundary = locate(text);
        if (boundary == null) {
            return Result.NONE; // 첫 줄이 ---가 아니거나 닫는 ---가 없으면 front matter가 없는 파일
        }
        String[] split = text.split("\r\n|\n|\r", -1);
        int end = boundary.closeLine();
        List<String> body = List.of(split).subList(1, end);

        YamlCheck yaml = checkYaml(String.join("\n", body));

        boolean shapeError = false;
        int idLines = 0;
        int tagsLines = 0;
        Set<Integer> lineIdLines = new java.util.TreeSet<>();
        Set<Integer> lineTagsLines = new java.util.TreeSet<>();
        boolean idLinePresent = false;
        boolean idBad = false;
        boolean idEmpty = false;
        String idValue = null;
        List<String> tags = new ArrayList<>();

        for (int i = 0; i < body.size(); i++) {
            Matcher m = KEY_LINE.matcher(body.get(i));
            if (!m.matches()) {
                continue;
            }
            String rest = m.group(2) == null ? "" : m.group(2);
            if (m.group(1).equals("id")) {
                lineIdLines.add(i);
                idLines++;
                idLinePresent = true;
                if (idLines > 1) {
                    idBad = true;
                    continue;
                }
                String value = parseLineScalar(rest);
                // 다음 줄이 '- ' 항목이면(들여쓰기 0 포함) YAML로는 id 값이 목록이다
                if (value == null || nextLineIsIndented(body, i + 1) || nextLineIsListItem(body, i + 1)) {
                    idBad = true;
                } else if (isEmptyValue(rest)) {
                    idEmpty = true;
                } else {
                    idValue = value;
                }
            } else {
                lineTagsLines.add(i);
                tagsLines++;
                if (tagsLines > 1) {
                    shapeError = true;
                    continue;
                }
                List<String> parsed = parseTags(body, i, rest);
                if (parsed == null) {
                    shapeError = true;
                } else {
                    tags.addAll(parsed);
                }
            }
        }

        // 줄 해석기가 읽은 id·tags 줄 번호와 YAML이 키로 보는 줄 번호가 같아야 한다(어느 방향이든).
        // 다르면: YAML 키인데 줄 해석기가 못 읽음("id": x, ? id), 또는 다른 항목의 여러 줄 값 안의 가짜 줄.
        // merge key(<<)는 id·tags가 몰래 들어올 수 있어 그 자체로 모양 오류다. 이 경우 id는 쓰지 않는다.
        boolean phantomKey = false;
        if (yaml.valid()) {
            if (!yaml.idLines().equals(lineIdLines)) {
                if (yaml.idLines().size() > 0 && lineIdLines.isEmpty()) {
                    idLinePresent = true;
                }
                phantomKey = true;
                idBad = true;
            }
            if (!yaml.tagsLines().equals(lineTagsLines) || yaml.hasMergeKey()) {
                phantomKey = true;
                shapeError = true;
            }
            if (yaml.hasMergeKey()) {
                idBad = true;
            }
        }

        // 값이 빈 id 줄(id:, id: "", id: null, id: ~)은 id가 없는 것과 같다. 등록할 때 그 줄에 값을 채운다.
        if (idEmpty && !idBad) {
            idLinePresent = false;
        }

        String id = null;
        if (!phantomKey && !idBad && idValue != null && ID_FORMAT.matcher(idValue).matches()) {
            id = idValue;
        }
        boolean metaError = !yaml.valid() || idBad || shapeError;
        // 값이 형식 밖인 것(FOREIGN_ID)은 모양 오류가 아니다. idBad는 모양 오류다.
        if (metaError) {
            String message = !yaml.valid() ? SYNTAX_ERROR : SHAPE_ERROR;
            return new Result(true, message, idLinePresent, id, List.of());
        }
        return new Result(false, null, idLinePresent, id, normalizeTags(tags));
    }

    private static final Pattern LINE_BREAK = Pattern.compile("\r\n|\n|\r");

    /** front matter의 닫는 --- 줄 번호(0부터)와, 본문이 시작하는 위치(그 줄의 줄바꿈 바로 뒤, 줄바꿈이 없으면 text 끝). */
    private record Boundary(int closeLine, int bodyStart) {
    }

    /** front matter 경계를 찾는 유일한 곳이다. parse와 bodyStart가 같이 쓴다. 없으면 null. */
    private static Boundary locate(String text) {
        Matcher m = LINE_BREAK.matcher(text);
        int pos = 0;
        int lineNo = 0;
        while (true) {
            boolean found = m.find(pos);
            int lineEnd = found ? m.start() : text.length();
            int next = found ? m.end() : text.length();
            String line = text.substring(pos, lineEnd);
            if (lineNo == 0) {
                if (!isDelimiter(line)) {
                    return null;
                }
            } else if (isDelimiter(line)) {
                return new Boundary(lineNo, next);
            }
            if (!found) {
                return null;
            }
            pos = next;
            lineNo++;
        }
    }

    /** 본문이 시작하는 위치. text는 BOM을 뺀 파일 전체 내용이다. front matter가 없으면 0. */
    public static int bodyStart(String text) {
        Boundary boundary = locate(text);
        return boundary == null ? 0 : boundary.bodyStart();
    }

    /** 비교용 키: trim → NFC → 소문자(Locale.ROOT). */
    public static String tagKey(String tag) {
        return Normalizer.normalize(tag.strip(), Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
    }

    /** NFC로 바꾸고, 비교용 키가 같은 태그는 처음 표기만 남긴다. 빈 태그는 뺀다. */
    public static List<String> normalizeTags(List<String> raw) {
        Map<String, String> byKey = new LinkedHashMap<>();
        for (String tag : raw) {
            String key = tagKey(tag);
            if (!key.isEmpty()) {
                byKey.putIfAbsent(key, Normalizer.normalize(tag, Normalizer.Form.NFC));
            }
        }
        return List.copyOf(byKey.values());
    }

    static boolean isDelimiter(String line) {
        return line.stripTrailing().equals("---");
    }

    // ---- YAML 문법 검사 ----

    /** idLines·tagsLines: 맨 위 매핑에서 키가 id·tags인 노드의 시작 줄(0부터, front matter 본문 기준). */
    private record YamlCheck(boolean valid, Set<Integer> idLines, Set<Integer> tagsLines, boolean hasMergeKey) {
        static final YamlCheck INVALID = new YamlCheck(false, Set.of(), Set.of(), false);
    }

    private static YamlCheck checkYaml(String content) {
        try {
            LoaderOptions options = new LoaderOptions();
            options.setAllowDuplicateKeys(false);
            options.setMaxAliasesForCollections(10);
            Yaml yaml = new Yaml(new SafeConstructor(options), new Representer(new DumperOptions()),
                    new DumperOptions(), options);
            Object loaded = yaml.load(content);
            if (loaded == null) {
                return new YamlCheck(true, Set.of(), Set.of(), false);
            }
            if (!(loaded instanceof Map<?, ?>)) {
                return YamlCheck.INVALID;
            }
            // 위치(줄 번호)는 노드 트리에서 읽는다.
            Node root = yaml.compose(new java.io.StringReader(content));
            Set<Integer> idLines = new java.util.TreeSet<>();
            Set<Integer> tagsLines = new java.util.TreeSet<>();
            boolean merge = false;
            if (root instanceof MappingNode mapping) {
                for (NodeTuple tuple : mapping.getValue()) {
                    if (!(tuple.getKeyNode() instanceof ScalarNode key)) {
                        continue;
                    }
                    if (Tag.MERGE.equals(key.getTag())) {
                        merge = true;
                    } else if (key.getValue().equals("id")) {
                        idLines.add(key.getStartMark().getLine());
                    } else if (key.getValue().equals("tags")) {
                        tagsLines.add(key.getStartMark().getLine());
                    }
                }
            }
            return new YamlCheck(true, idLines, tagsLines, merge);
        } catch (RuntimeException e) {
            return YamlCheck.INVALID;
        }
    }

    // ---- tags ----

    /** 모양이 허용 밖이면 null. */
    private static List<String> parseTags(List<String> body, int index, String rest) {
        String stripped = rest.strip();
        if (stripped.isEmpty() || stripped.startsWith("#")) {
            return parseTagBlock(body, index + 1);
        }
        if (nextLineIsIndented(body, index + 1)) {
            return null;
        }
        if (stripped.startsWith("[")) {
            return parseFlowList(stripped);
        }
        // tags: null, tags: ~, tags: "" 는 YAML에서 값 없음이다. 태그 없음으로 본다.
        if (isEmptyValue(stripped)) {
            return List.of();
        }
        String value = parseLineScalar(stripped);
        return value == null ? null : List.of(value);
    }

    /** tags: 아래로 이어지는 '- ' 목록. 비어 있으면 빈 목록. */
    private static List<String> parseTagBlock(List<String> body, int from) {
        List<String> items = new ArrayList<>();
        for (int j = from; j < body.size(); j++) {
            String line = body.get(j);
            if (line.isBlank() || line.strip().startsWith("#")) {
                continue;
            }
            Matcher m = LIST_ITEM.matcher(line);
            if (m.matches()) {
                String item = m.group(1) == null ? "" : m.group(1);
                if (item.strip().isEmpty() || item.strip().startsWith("#")) {
                    return null; // 빈 항목
                }
                String value = parseLineScalar(item);
                if (value == null) {
                    return null;
                }
                items.add(value);
            } else if (Character.isWhitespace(line.charAt(0))) {
                return null; // 목록이 아닌 들여쓴 내용
            } else {
                break; // 다음 항목
            }
        }
        return items;
    }

    /** [a, b, "c"] 한 줄 목록. 닫는 ]가 없거나 빈 항목이 있으면 null. */
    private static List<String> parseFlowList(String s) {
        List<String> items = new ArrayList<>();
        int i = 1;
        i = skipWhitespace(s, i);
        if (i < s.length() && s.charAt(i) == ']') {
            i++;
            return tailIsEmpty(s, i) ? items : null;
        }
        while (true) {
            i = skipWhitespace(s, i);
            if (i >= s.length()) {
                return null;
            }
            String item;
            char c = s.charAt(i);
            if (c == '"' || c == '\'') {
                Quoted q = readQuoted(s, i);
                if (q == null) {
                    return null;
                }
                item = q.value();
                i = q.end();
            } else {
                int start = i;
                while (i < s.length() && s.charAt(i) != ',' && s.charAt(i) != ']') {
                    if ("[{}".indexOf(s.charAt(i)) >= 0) {
                        return null;
                    }
                    i++;
                }
                String plain = s.substring(start, i).strip();
                if (plain.isEmpty() || parsePlain(plain) == null) {
                    return null;
                }
                item = plain;
            }
            items.add(item);
            i = skipWhitespace(s, i);
            if (i >= s.length()) {
                return null;
            }
            char next = s.charAt(i);
            if (next == ',') {
                i++;
            } else if (next == ']') {
                i++;
                break;
            } else {
                return null;
            }
        }
        return tailIsEmpty(s, i) ? items : null;
    }

    /** ']' 뒤에는 공백과 주석만 올 수 있다. */
    private static boolean tailIsEmpty(String s, int from) {
        if (from >= s.length()) {
            return true;
        }
        if (!Character.isWhitespace(s.charAt(from))) {
            return false;
        }
        String rest = s.substring(from).strip();
        return rest.isEmpty() || rest.startsWith("#");
    }

    private static int skipWhitespace(String s, int i) {
        while (i < s.length() && Character.isWhitespace(s.charAt(i))) {
            i++;
        }
        return i;
    }

    // ---- 값 ----

    /** 값 줄 아래 첫 내용 줄(빈 줄·주석 제외)이 '- ' 항목이면 true. */
    private static boolean nextLineIsListItem(List<String> body, int from) {
        for (int j = from; j < body.size(); j++) {
            String line = body.get(j);
            if (line.isBlank() || line.strip().startsWith("#")) {
                continue;
            }
            return LIST_ITEM.matcher(line).matches();
        }
        return false;
    }

    /** 값 줄 바로 아래가 들여쓴 내용이면(값이 여러 줄로 이어짐) 허용 모양 밖이다. */
    private static boolean nextLineIsIndented(List<String> body, int from) {
        for (int j = from; j < body.size(); j++) {
            String line = body.get(j);
            if (line.isBlank() || line.strip().startsWith("#")) {
                continue;
            }
            return Character.isWhitespace(line.charAt(0));
        }
        return false;
    }

    /** 한 줄 값(따옴표 없음, 큰따옴표, 작은따옴표)과 뒤에 붙은 주석. 모양이 허용 밖이면 null. 값이 없으면 "". */
    private static String parseLineScalar(String raw) {
        String s = raw.strip();
        if (s.isEmpty() || s.startsWith("#")) {
            return "";
        }
        char c = s.charAt(0);
        if (c == '"' || c == '\'') {
            Quoted q = readQuoted(s, 0);
            if (q == null) {
                return null;
            }
            if (!tailIsEmpty(s, q.end())) {
                return null;
            }
            return q.value();
        }
        return parsePlain(stripComment(s));
    }

    private static String stripComment(String s) {
        for (int i = 1; i < s.length(); i++) {
            if (s.charAt(i) == '#' && Character.isWhitespace(s.charAt(i - 1))) {
                return s.substring(0, i).strip();
            }
        }
        return s;
    }

    /** 따옴표 없는 값. YAML 표시 문자로 시작하면 허용 모양 밖(null). */
    /** 한 줄 값이 비었는가: 아무것도 없음, "", '', 따옴표 없는 null·Null·NULL·~ (YAML에서 값 없음). */
    private static boolean isEmptyValue(String raw) {
        String s = raw.strip();
        if (s.isEmpty() || s.startsWith("#")) {
            return true;
        }
        if (s.charAt(0) == '"' || s.charAt(0) == '\'') {
            String quoted = parseLineScalar(raw);
            return quoted != null && quoted.isEmpty();
        }
        String plain = parsePlain(stripComment(s));
        return plain != null && (plain.isEmpty() || EMPTY_WORDS.contains(plain));
    }

    private static final Set<String> EMPTY_WORDS = Set.of("null", "Null", "NULL", "~");

    private static String parsePlain(String s) {
        if (s.isEmpty()) {
            return "";
        }
        if ("[{|>&*!%@`'\"".indexOf(s.charAt(0)) >= 0) {
            return null;
        }
        if (s.equals("-") || s.startsWith("- ") || s.equals("?") || s.startsWith("? ")) {
            return null;
        }
        return s;
    }

    private record Quoted(String value, int end) {
    }

    /** s[start]의 따옴표로 시작하는 값을 읽는다. 큰따옴표 안에서는 \" 와 \\ 만 쓸 수 있다. 닫히지 않으면 null. */
    private static Quoted readQuoted(String s, int start) {
        char quote = s.charAt(start);
        StringBuilder sb = new StringBuilder();
        int i = start + 1;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (quote == '"') {
                if (c == '\\') {
                    if (i + 1 >= s.length()) {
                        return null;
                    }
                    char n = s.charAt(i + 1);
                    if (n != '"' && n != '\\') {
                        return null;
                    }
                    sb.append(n);
                    i += 2;
                    continue;
                }
                if (c == '"') {
                    return new Quoted(sb.toString(), i + 1);
                }
            } else if (c == '\'') {
                if (i + 1 < s.length() && s.charAt(i + 1) == '\'') {
                    sb.append('\'');
                    i += 2;
                    continue;
                }
                return new Quoted(sb.toString(), i + 1);
            }
            sb.append(c);
            i++;
        }
        return null;
    }
}
