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
    static final String FOREIGN_ID_MESSAGE = "id 형식이 맞지 않습니다. 소문자 UUID여야 합니다. 예: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34";

    /** 폴더에 접근할 수 없으면 FolderIndex.notFound()를 돌려준다. */
    public FolderIndex read(Path configuredRoot) {
        if (configuredRoot == null || !Files.isDirectory(configuredRoot)) {
            return FolderIndex.notFound();
        }
        // root가 심볼릭 링크·정션이면 walkFileTree가 따라가지 않으므로 실제 경로에서 걷는다.
        final Path root;
        try {
            root = configuredRoot.toRealPath();
        } catch (IOException e) {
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
                    // 하위 폴더 링크는 따라가지 않는다. Windows 정션은 isSymbolicLink()가 false이고 isOther()가 true다.
                    if (attrs.isOther() || attrs.isSymbolicLink() || Files.isSymbolicLink(dir)) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    String name = dir.getFileName().toString();
                    if (name.startsWith(".")) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    if (root.equals(dir.getParent()) && name.equalsIgnoreCase(ASSETS_DIR)) {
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

    /** 파일 하나를 읽어 색인 항목을 만든다. root는 실제 학습 폴더 경로다. */
    NoteFile readNote(Path root, Path file) {
        String relativePath = relativePath(root, file);
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(file);
        } catch (IOException e) {
            return new NoteFile(relativePath, NoteState.UNREADABLE, null, conceptNameOf(file.getFileName().toString()),
                    List.of(), null, IO_ERROR_MESSAGE);
        }
        return describe(relativePath, file.getFileName().toString(), bytes);
    }

    static String conceptNameOf(String fileName) {
        return Normalizer.normalize(fileName.substring(0, fileName.length() - 3), Normalizer.Form.NFC);
    }

    /** 이미 읽은 파일 바이트로 색인 항목을 만든다. */
    NoteFile describe(String relativePath, String fileName, byte[] bytes) {
        String conceptName = conceptNameOf(fileName);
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

    static String relativePath(Path root, Path file) {
        Path relative = root.relativize(file);
        List<String> parts = new ArrayList<>();
        for (Path part : relative) {
            parts.add(part.toString());
        }
        return String.join("/", parts);
    }

    static byte[] sha256(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
