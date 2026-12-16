package com.doesaegim.studyfolder.file;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/** 화면이 보낸 상대 경로를 학습 폴더 안의 읽을 수 있는 .md 파일로 바꾼다 (데이터 설계 11절 "경로 안전"). */
public final class NoteFilePaths {

    private NoteFilePaths() {
    }

    /**
     * @param root 실제 학습 폴더 경로(toRealPath)
     * @param rel  '/'로 구분한 상대 경로
     * @return 실제 경로의 파일. 아래 중 하나면 null이다.
     *         학습 폴더 밖, 없는 파일, .md가 아님, assets·'.' 폴더나 파일, 링크(정션·심볼릭 링크) 폴더 안의 파일
     */
    public static Path resolve(Path root, String rel) {
        if (rel == null || rel.isBlank() || rel.indexOf('\\') >= 0 || rel.indexOf('\0') >= 0) {
            return null;
        }
        Path target;
        try {
            Path relPath = Path.of(rel);
            if (relPath.isAbsolute() || relPath.getRoot() != null) {
                return null;
            }
            target = root.resolve(relPath).normalize();
        } catch (InvalidPathException e) {
            return null;
        }
        // Windows의 Path.startsWith는 대소문자를 구분하지 않는다.
        if (!target.startsWith(root) || target.equals(root)) {
            return null;
        }
        Path rest = root.relativize(target);
        int count = rest.getNameCount();
        Path current = root;
        try {
            for (int i = 0; i < count; i++) {
                String name = rest.getName(i).toString();
                current = current.resolve(name);
                BasicFileAttributes attrs = Files.readAttributes(current, BasicFileAttributes.class,
                        LinkOption.NOFOLLOW_LINKS);
                if (attrs.isSymbolicLink() || attrs.isOther()) {
                    return null; // 링크 폴더(Windows 정션 포함)는 읽기 때 따라가지 않았다
                }
                if (i < count - 1) {
                    if (!attrs.isDirectory()) {
                        return null;
                    }
                } else if (!attrs.isRegularFile()) {
                    return null;
                }
            }
            // 요청 문자열이 아니라 실제 이름으로 검사한다(8.3 짧은 이름, 대소문자로 우회하지 못하게)
            Path real = current.toRealPath();
            if (!real.startsWith(root) || real.equals(root)) {
                return null;
            }
            Path realRest = root.relativize(real);
            int realCount = realRest.getNameCount();
            for (int i = 0; i < realCount; i++) {
                String name = realRest.getName(i).toString();
                if (name.startsWith(".")) {
                    return null; // 읽기에서 뺀 폴더·파일
                }
                if (i == 0 && realCount > 1 && name.equalsIgnoreCase(StudyFolderReader.ASSETS_DIR)) {
                    return null;
                }
                if (i == realCount - 1 && !StudyFolderReader.isNote(name)) {
                    return null;
                }
            }
            return real;
        } catch (IOException e) {
            return null;
        }
    }
}
