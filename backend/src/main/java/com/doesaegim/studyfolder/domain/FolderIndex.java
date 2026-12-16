package com.doesaegim.studyfolder.domain;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 메모리 색인. 만들고 나면 바꾸지 않고, 새로 읽으면 통째로 바꿔 끼운다.
 * 학습 폴더에 접근할 수 없으면 root가 null이다(notFound).
 *
 * @param files     경로 순으로 정렬
 * @param filesById 형식에 맞는 id를 읽은 파일만. 값은 경로 순. 2개 이상이면 id 충돌
 */
public record FolderIndex(Path root, List<NoteFile> files, Map<String, List<NoteFile>> filesById) {

    public static FolderIndex notFound() {
        return new FolderIndex(null, List.of(), Map.of());
    }

    public static FolderIndex of(Path root, List<NoteFile> unsorted) {
        List<NoteFile> sorted = new ArrayList<>(unsorted);
        sorted.sort(Comparator.comparing(NoteFile::relativePath));
        Map<String, List<NoteFile>> byId = new TreeMap<>();
        for (NoteFile file : sorted) {
            if (file.id() != null) {
                byId.computeIfAbsent(file.id(), k -> new ArrayList<>()).add(file);
            }
        }
        byId.replaceAll((id, list) -> List.copyOf(list));
        return new FolderIndex(root, List.copyOf(sorted), Map.copyOf(byId));
    }

    public boolean isFound() {
        return root != null;
    }
}
