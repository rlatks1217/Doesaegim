package com.doesaegim.studyfolder.file;

import com.doesaegim.studyfolder.domain.NoteFile;
import com.doesaegim.studyfolder.exception.StudyFolderException;
import com.doesaegim.studyfolder.frontmatter.FrontMatterWriter;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 기록 고치기의 새 파일 내용을 만든다 (데이터 설계 11절). 파일은 건드리지 않는다.
 * 새 내용 = BOM(있었으면) + front matter 블록(원문, 태그가 바뀌면 tags 줄만 고친 것) + 본문.
 */
public final class NoteEditor {

    private static final Logger log = LoggerFactory.getLogger(NoteEditor.class);

    private NoteEditor() {
    }

    /**
     * @param original 원래 파일 내용(UTF-8로 읽은 것)
     * @param before   원래 내용으로 만든 색인 항목. REGISTERED, INCOMPLETE 이어야 tags를 바꿀 수 있다
     * @param tags     검사를 마친 새 태그. null이면 건드리지 않는다
     * @param body     화면이 보낸 본문. null이면 건드리지 않는다
     * @return 새 파일 내용. 바뀐 게 없으면 original과 같은 값
     */
    public static String edit(String original, NoteFile before, List<String> tags, String body) {
        String current = original;
        if (tags != null && !tags.equals(before.tags())) {
            try {
                current = FrontMatterWriter.writeTags(current, tags);
            } catch (FrontMatterWriter.UnsafeWriteException e) {
                log.warn("메타정보를 안전하게 쓸 수 없어 저장하지 않았습니다: {} ({})", before.relativePath(), e.getMessage());
                throw StudyFolderException.conflict(StudyFolderException.UNSAFE_META);
            }
        }
        if (body == null) {
            return current;
        }

        NoteText.Parts parts = NoteText.split(current);
        String lf = NoteText.toLf(body);
        if (lf.equals(NoteText.toLf(parts.body()))) {
            return current; // 본문을 안 고친 것으로 본다. 원래 본문 바이트를 그대로 둔다.
        }

        String eol = FrontMatterWriter.detectEol(
                original.startsWith(NoteText.BOM) ? original.substring(1) : original);
        String newBody = lf.replace("\n", eol);
        String frontMatter = parts.frontMatter();
        // 닫는 --- 줄이 파일 끝이라 줄바꿈이 없었으면, 본문을 붙이기 전에 줄바꿈을 하나 넣어야 --- 가 그대로 읽힌다
        if (!frontMatter.isEmpty() && !newBody.isEmpty() && !endsWithLineBreak(frontMatter)) {
            frontMatter = frontMatter + eol;
        }
        String result = new NoteText.Parts(parts.bom(), frontMatter, newBody).join();

        // 본문 때문에 front matter 경계가 달라지면(예: 맨 앞에 --- 줄) 쓰지 않는다.
        // 다시 읽을 때와 같은 방법(split)으로 나눠 비교한다. 본문 맨 앞의 U+FEFF가 BOM으로 읽혀
        // 그 뒤의 --- 줄이 front matter가 되는 경우도 여기서 막힌다.
        NoteText.Parts reread = NoteText.split(result);
        if (reread.bom() != parts.bom() || !reread.frontMatter().equals(frontMatter)) {
            throw StudyFolderException.conflict(parts.frontMatter().isEmpty()
                    ? StudyFolderException.BODY_STARTS_WITH_DELIMITER : StudyFolderException.UNSAFE_BODY);
        }
        return result;
    }

    public static byte[] bytes(String content) {
        return content.getBytes(StandardCharsets.UTF_8);
    }

    private static boolean endsWithLineBreak(String s) {
        char last = s.charAt(s.length() - 1);
        return last == '\n' || last == '\r';
    }
}
