package com.doesaegim.studyfolder;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class StudyFolderReaderTest {

    @TempDir
    Path root;

    final StudyFolderReader reader = new StudyFolderReader();

    Path write(String relative, String content) throws Exception {
        return write(relative, content.getBytes(StandardCharsets.UTF_8));
    }

    Path write(String relative, byte[] content) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.write(file, content);
    }

    NoteFile file(FolderIndex index, String path) {
        Optional<NoteFile> found = index.files().stream().filter(f -> f.relativePath().equals(path)).findFirst();
        assertThat(found).as(path).isPresent();
        return found.get();
    }

    @Test
    void 각_파일_상태() throws Exception {
        write("registered.md", "---\nid: c-0001\ntags: [Java]\n---\n본문");
        write("incomplete.md", "---\nid: c-0002\ntags: []\n---\n본문");
        write("unregistered.md", "# 제목\n본문");
        write("foreign.md", "---\nid: 20240311-note\ntags: [a]\n---\n본문");
        write("meta-error.md", "---\nid: c-0005\ntags: [Java, 동시성\n---\n본문");
        write("broken.md", new byte[] {(byte) 0xC3, (byte) 0x28, 'a'});

        FolderIndex index = reader.read(root);

        assertThat(index.isFound()).isTrue();
        assertThat(file(index, "registered.md").state()).isEqualTo(NoteState.REGISTERED);
        assertThat(file(index, "registered.md").id()).isEqualTo("c-0001");
        assertThat(file(index, "registered.md").tags()).containsExactly("Java");
        assertThat(file(index, "registered.md").errorMessage()).isNull();

        assertThat(file(index, "incomplete.md").state()).isEqualTo(NoteState.INCOMPLETE);
        assertThat(file(index, "incomplete.md").id()).isEqualTo("c-0002");

        assertThat(file(index, "unregistered.md").state()).isEqualTo(NoteState.UNREGISTERED);
        assertThat(file(index, "unregistered.md").id()).isNull();
        assertThat(file(index, "unregistered.md").errorMessage()).isNull();

        NoteFile foreign = file(index, "foreign.md");
        assertThat(foreign.state()).isEqualTo(NoteState.FOREIGN_ID);
        assertThat(foreign.id()).isNull();
        assertThat(foreign.errorMessage()).isEqualTo(StudyFolderReader.FOREIGN_ID_MESSAGE);

        NoteFile metaError = file(index, "meta-error.md");
        assertThat(metaError.state()).isEqualTo(NoteState.META_ERROR);
        assertThat(metaError.id()).isEqualTo("c-0005");
        assertThat(metaError.errorMessage()).isEqualTo(FrontMatterParser.SYNTAX_ERROR);

        NoteFile broken = file(index, "broken.md");
        assertThat(broken.state()).isEqualTo(NoteState.UNREADABLE);
        assertThat(broken.id()).isNull();
        assertThat(broken.conceptName()).isEqualTo("broken");
        assertThat(broken.errorMessage()).isEqualTo(StudyFolderReader.UNREADABLE_MESSAGE);
    }

    @Test
    void 개념_이름은_파일_이름에서_md를_뺀_값이고_concept_줄은_무시한다() throws Exception {
        write("jpa/JPA N+1 문제.md", "---\nconcept: 옛 이름\nid: c-0003\ntags: [JPA]\n---\n본문");

        FolderIndex index = reader.read(root);

        NoteFile f = file(index, "jpa/JPA N+1 문제.md");
        assertThat(f.conceptName()).isEqualTo("JPA N+1 문제");
        assertThat(f.state()).isEqualTo(NoteState.REGISTERED);
    }

    @Test
    void 개념_이름은_NFC이고_경로는_파일_이름_그대로() throws Exception {
        String nfd = Normalizer.normalize("가상 스레드", Normalizer.Form.NFD);
        write(nfd + ".md", "본문");

        FolderIndex index = reader.read(root);

        assertThat(index.files()).hasSize(1);
        assertThat(index.files().get(0).conceptName()).isEqualTo(Normalizer.normalize("가상 스레드", Normalizer.Form.NFC));
    }

    @Test
    void 확장자_대소문자는_무시하고_md가_아닌_파일은_뺀다() throws Exception {
        write("a.MD", "본문");
        write("b.Md", "본문");
        write("c.txt", "본문");
        write("d.md.bak", "본문");
        write("e", "본문");

        FolderIndex index = reader.read(root);

        assertThat(index.files()).extracting(NoteFile::relativePath).containsExactly("a.MD", "b.Md");
        assertThat(index.files().get(0).conceptName()).isEqualTo("a");
    }

    @Test
    void assets와_점으로_시작하는_폴더_파일은_뺀다() throws Exception {
        write("keep.md", "본문");
        write("assets/c-0007/note.md", "본문");
        write(".obsidian/x.md", "본문");
        write(".git/y.md", "본문");
        write("sub/.hidden.md", "본문");
        write("sub/.cache/z.md", "본문");
        write(".tmp.md", "본문");
        // 학습 폴더 바로 아래가 아닌 assets는 읽는다
        write("sub/assets/inner.md", "본문");

        FolderIndex index = reader.read(root);

        assertThat(index.files()).extracting(NoteFile::relativePath)
                .containsExactly("keep.md", "sub/assets/inner.md");
    }

    @Test
    void 경로는_상대_경로이고_슬래시로_구분하며_경로_순으로_정렬한다() throws Exception {
        write("spring/트랜잭션 메모.md", "본문");
        write("java/concurrency/락.md", "본문");
        write("java/가상 스레드.md", "본문");

        FolderIndex index = reader.read(root);

        assertThat(index.files()).extracting(NoteFile::relativePath)
                .containsExactly("java/concurrency/락.md", "java/가상 스레드.md", "spring/트랜잭션 메모.md");
    }

    @Test
    void BOM이_있어도_front_matter를_읽고_해시는_BOM_포함_원본_바이트() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
        out.write("---\r\nid: c-0007\r\ntags: [Java]\r\n---\r\n본문".getBytes(StandardCharsets.UTF_8));
        byte[] bytes = out.toByteArray();
        write("bom.md", bytes);

        NoteFile f = file(reader.read(root), "bom.md");

        assertThat(f.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(f.id()).isEqualTo("c-0007");
        assertThat(MessageDigest.isEqual(f.hash(), MessageDigest.getInstance("SHA-256").digest(bytes))).isTrue();
        assertThat(f.hash()).hasSize(32);
    }

    @Test
    void UTF8이_아니면_UNREADABLE이고_해시는_있다() throws Exception {
        // CP949로 저장한 한글
        write("legacy.md", "한글".getBytes("MS949"));

        NoteFile f = file(reader.read(root), "legacy.md");

        assertThat(f.state()).isEqualTo(NoteState.UNREADABLE);
        assertThat(f.hash()).hasSize(32);
    }

    @Test
    void 같은_id를_가진_파일은_filesById에_함께_묶인다_상태와_별개() throws Exception {
        write("a/one.md", "---\nid: c-0007\ntags: [a]\n---\n");
        write("b/two.md", "---\nid: c-0007\ntags: [a]\n---\n");
        write("c/three.md", "---\nid: c-0007\ntags: [broken\n---\n"); // META_ERROR여도 id를 읽는다
        write("d/other.md", "---\nid: c-0008\ntags: [a]\n---\n");

        FolderIndex index = reader.read(root);

        assertThat(index.filesById().get("c-0007")).extracting(NoteFile::relativePath)
                .containsExactly("a/one.md", "b/two.md", "c/three.md");
        assertThat(index.filesById().get("c-0008")).hasSize(1);
    }

    @Test
    void 폴더가_없거나_폴더가_아니면_NOT_FOUND() throws Exception {
        assertThat(reader.read(root.resolve("nope")).isFound()).isFalse();
        Path file = write("file.md", "본문");
        assertThat(reader.read(file).isFound()).isFalse();
        assertThat(reader.read(null).isFound()).isFalse();
    }

    @Test
    void 파일이_하나도_없는_폴더는_찾음이고_파일_목록이_비어_있다() {
        FolderIndex index = reader.read(root);
        assertThat(index.isFound()).isTrue();
        assertThat(index.files()).isEmpty();
    }

    @Test
    void 태그는_한_파일_안에서_중복을_합친다() throws Exception {
        write("t.md", "---\nid: c-0001\ntags: [Java, java, JAVA]\n---\n");
        assertThat(file(reader.read(root), "t.md").tags()).isEqualTo(List.of("Java"));
    }
}
