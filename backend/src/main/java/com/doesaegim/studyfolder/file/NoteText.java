package com.doesaegim.studyfolder.file;

import com.doesaegim.studyfolder.frontmatter.FrontMatterParser;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** 파일 내용을 BOM, front matter 블록, 본문으로 나눈다. 경계는 FrontMatterParser가 정한 것을 그대로 쓴다. */
public final class NoteText {

    static final String BOM = "﻿";

    private NoteText() {
    }

    /**
     * @param bom         파일 맨 앞에 BOM이 있었는가
     * @param frontMatter 여는 --- 줄부터 닫는 --- 줄과 그 줄바꿈까지. front matter가 없으면 ""
     * @param body        그 뒤의 나머지 원문 그대로
     */
    public record Parts(boolean bom, String frontMatter, String body) {
        String join() {
            return (bom ? BOM : "") + frontMatter + body;
        }
    }

    /** UTF-8로 읽는다. 올바른 UTF-8이 아니면 null. */
    public static String decode(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return null;
        }
    }

    public static Parts split(String decoded) {
        boolean bom = decoded.startsWith(BOM);
        String text = bom ? decoded.substring(1) : decoded;
        int start = FrontMatterParser.bodyStart(text);
        return new Parts(bom, text.substring(0, start), text.substring(start));
    }

    /** \r\n, \r, \n 을 모두 \n 으로. */
    static String toLf(String s) {
        return s.replace("\r\n", "\n").replace('\r', '\n');
    }

    /** UTF-8로 저장할 수 없는 문자(짝 없는 surrogate)가 있으면 true. */
    public static boolean hasUnencodable(String s) {
        return !StandardCharsets.UTF_8.newEncoder().canEncode(s);
    }
}
