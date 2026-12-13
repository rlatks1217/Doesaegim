package com.doesaegim.studyfolder;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** 학습 폴더의 .md 파일을 읽어 메모리 색인을 만든다 (데이터 설계 5·6절). DB는 건드리지 않는다. */
@Component
public class StudyFolderReader {

    static final String ASSETS_DIR = "assets";
    static final String UNREADABLE_MESSAGE = "UTF-8 문서가 아니어서 읽을 수 없습니다.";
    static final String IO_ERROR_MESSAGE = "파일을 읽을 수 없습니다.";
    static final String FOREIGN_ID_MESSAGE = "id 형식이 맞지 않습니다. c- 뒤에 숫자 4자리 이상이어야 합니다. 예: c-0007";

    /** 폴더에 접근할 수 없으면 FolderIndex.notFound()를 돌려준다. */
    public FolderIndex read(Path root) {
        if (root == null || !Files.isDirectory(root)) {
            return FolderIndex.notFound();
        }
        List<Path> notes = new ArrayList<>();
        try {
            Files.walkFileTree(root, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    if (dir.equals(root)) {
                        return FileVisitResult.CONTINUE;
                    }
                    String name = dir.getFileName().toString();
                    if (name.startsWith(".")) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (root.equals(dir.getParent()) && name.equals(ASSETS_DIR)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    if (attrs.isRegularFile() && isNote(file.getFileName().toString())) {
                        notes.add(file);
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                    if (file.equals(root)) {
                        throw exc;
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            return FolderIndex.notFound();
        }

        List<NoteFile> files = new ArrayList<>();
        for (Path path : notes) {
            files.add(readNote(root, path));
        }
        return FolderIndex.of(root, files);
    }

    static boolean isNote(String fileName) {
        return !fileName.startsWith(".")
                && fileName.length() > 3
                && fileName.regionMatches(true, fileName.length() - 3, ".md", 0, 3);
    }

    private NoteFile readNote(Path root, Path file) {
        String fileName = file.getFileName().toString();
        String relativePath = relativePath(root, file);
        String conceptName = Normalizer.normalize(fileName.substring(0, fileName.length() - 3), Normalizer.Form.NFC);

        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            return new NoteFile(relativePath, NoteState.UNREADABLE, null, conceptName, List.of(), null,
                    IO_ERROR_MESSAGE);
        }
        byte[] hash = sha256(bytes);

        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new NoteFile(relativePath, NoteState.UNREADABLE, null, conceptName, List.of(), hash,
                    UNREADABLE_MESSAGE);
        }
        if (!text.isEmpty() && text.charAt(0) == '﻿') {
            text = text.substring(1);
        }

        FrontMatterParser.Result meta = FrontMatterParser.parse(text);
        if (meta.metaError()) {
            return new NoteFile(relativePath, NoteState.META_ERROR, meta.id(), conceptName, List.of(), hash,
                    meta.metaErrorMessage());
        }
        if (meta.idLinePresent() && meta.id() == null) {
            return new NoteFile(relativePath, NoteState.FOREIGN_ID, null, conceptName, meta.tags(), hash,
                    FOREIGN_ID_MESSAGE);
        }
        if (!meta.idLinePresent()) {
            return new NoteFile(relativePath, NoteState.UNREGISTERED, null, conceptName, meta.tags(), hash, null);
        }
        NoteState state = meta.tags().isEmpty() ? NoteState.INCOMPLETE : NoteState.REGISTERED;
        return new NoteFile(relativePath, state, meta.id(), conceptName, meta.tags(), hash, null);
    }

    private static String relativePath(Path root, Path file) {
        Path relative = root.relativize(file);
        List<String> parts = new ArrayList<>();
        for (Path part : relative) {
            parts.add(part.toString());
        }
        return String.join("/", parts);
    }

    private static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
