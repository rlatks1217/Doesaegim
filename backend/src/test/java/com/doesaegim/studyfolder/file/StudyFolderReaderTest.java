package com.doesaegim.studyfolder.file;

import com.doesaegim.studyfolder.domain.FolderIndex;
import com.doesaegim.studyfolder.domain.NoteFile;
import com.doesaegim.studyfolder.domain.NoteState;
import com.doesaegim.studyfolder.frontmatter.FrontMatterParser;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Assumptions;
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
        write("registered.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [Java]\n---\n본문");
        write("incomplete.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002\ntags: []\n---\n본문");
        write("unregistered.md", "# 제목\n본문");
        write("empty-id.md", "---\nid:\ntags: []\n---\n본문");
        write("foreign.md", "---\nid: 20240311-note\ntags: [a]\n---\n본문");
        write("meta-error.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0005\ntags: [Java, 동시성\n---\n본문");
        write("broken.md", new byte[] {(byte) 0xC3, (byte) 0x28, 'a'});

        FolderIndex index = reader.read(root);

        assertThat(index.isFound()).isTrue();
        assertThat(file(index, "registered.md").state()).isEqualTo(NoteState.REGISTERED);
        assertThat(file(index, "registered.md").id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001");
        assertThat(file(index, "registered.md").tags()).containsExactly("Java");
        assertThat(file(index, "registered.md").errorMessage()).isNull();

        assertThat(file(index, "incomplete.md").state()).isEqualTo(NoteState.INCOMPLETE);
        assertThat(file(index, "incomplete.md").id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0002");

        assertThat(file(index, "unregistered.md").state()).isEqualTo(NoteState.UNREGISTERED);
        assertThat(file(index, "empty-id.md").state()).isEqualTo(NoteState.UNREGISTERED);
        assertThat(file(index, "unregistered.md").id()).isNull();
        assertThat(file(index, "unregistered.md").errorMessage()).isNull();

        NoteFile foreign = file(index, "foreign.md");
        assertThat(foreign.state()).isEqualTo(NoteState.FOREIGN_ID);
        assertThat(foreign.id()).isNull();
        assertThat(foreign.errorMessage()).isEqualTo(StudyFolderReader.FOREIGN_ID_MESSAGE);

        NoteFile metaError = file(index, "meta-error.md");
        assertThat(metaError.state()).isEqualTo(NoteState.META_ERROR);
        assertThat(metaError.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0005");
        assertThat(metaError.errorMessage()).isEqualTo(FrontMatterParser.SYNTAX_ERROR);

        NoteFile broken = file(index, "broken.md");
        assertThat(broken.state()).isEqualTo(NoteState.UNREADABLE);
        assertThat(broken.id()).isNull();
        assertThat(broken.conceptName()).isEqualTo("broken");
        assertThat(broken.errorMessage()).isEqualTo(StudyFolderReader.UNREADABLE_MESSAGE);
    }

    @Test
    void 개념_이름은_파일_이름에서_md를_뺀_값이고_concept_줄은_무시한다() throws Exception {
        write("jpa/JPA N+1 문제.md", "---\nconcept: 옛 이름\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0003\ntags: [JPA]\n---\n본문");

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
        write("assets/3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007/note.md", "본문");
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
    void assets_제외는_대소문자를_가리지_않는다() throws Exception {
        write("keep.md", "본문");
        write("ASSETS/a.md", "본문");
        write("Assets/b.md", "본문");
        write("sub/Assets/inner.md", "본문"); // 바로 아래가 아닌 assets는 읽는다

        assertThat(reader.read(root).files()).extracting(NoteFile::relativePath)
                .containsExactly("keep.md", "sub/Assets/inner.md");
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
        out.write("---\r\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\r\ntags: [Java]\r\n---\r\n본문".getBytes(StandardCharsets.UTF_8));
        byte[] bytes = out.toByteArray();
        write("bom.md", bytes);

        NoteFile f = file(reader.read(root), "bom.md");

        assertThat(f.state()).isEqualTo(NoteState.REGISTERED);
        assertThat(f.id()).isEqualTo("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007");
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
        write("a/one.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\ntags: [a]\n---\n");
        write("b/two.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\ntags: [a]\n---\n");
        write("c/three.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007\ntags: [broken\n---\n"); // META_ERROR여도 id를 읽는다
        write("d/other.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0008\ntags: [a]\n---\n");

        FolderIndex index = reader.read(root);

        assertThat(index.filesById().get("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0007")).extracting(NoteFile::relativePath)
                .containsExactly("a/one.md", "b/two.md", "c/three.md");
        assertThat(index.filesById().get("3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0008")).hasSize(1);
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
    void 옛_c_형식과_대문자_UUID_id는_FOREIGN_ID() throws Exception {
        write("old.md", "---\nid: c-0007\ntags: [a]\n---\n본문");
        write("upper.md", "---\nid: 3F2B8C1E-9A4D-4E7B-B1C2-7D9E0F6A5B34\ntags: [a]\n---\n본문");

        FolderIndex index = reader.read(root);

        for (String name : List.of("old.md", "upper.md")) {
            NoteFile f = file(index, name);
            assertThat(f.state()).as(name).isEqualTo(NoteState.FOREIGN_ID);
            assertThat(f.id()).as(name).isNull();
            assertThat(f.errorMessage()).as(name).isEqualTo(StudyFolderReader.FOREIGN_ID_MESSAGE);
        }
        assertThat(StudyFolderReader.FOREIGN_ID_MESSAGE).isEqualTo(
                "id 형식이 맞지 않습니다. 소문자 UUID여야 합니다. 예: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34");
    }

    @Test
    void 다른_항목의_여러_줄_값_안의_id_줄은_REGISTERED가_아니라_META_ERROR이고_id는_null() throws Exception {
        write("phantom.md", "---\ntitle: \"abc\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34\n\"\ntags: [Java]\n---\n본문");

        FolderIndex index = reader.read(root);

        NoteFile f = file(index, "phantom.md");
        assertThat(f.state()).isEqualTo(NoteState.META_ERROR);
        assertThat(f.id()).isNull();
        assertThat(f.errorMessage()).isEqualTo(FrontMatterParser.SHAPE_ERROR);
        assertThat(index.filesById()).isEmpty();
    }

    @Test
    void 학습_폴더가_심볼릭_링크여도_실제_폴더의_파일을_읽는다() throws Exception {
        Path real = root.resolve("real");
        Files.createDirectories(real.resolve("sub"));
        Files.writeString(real.resolve("sub/note.md"), "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a5b34\ntags: [a]\n---\n");
        Path link = root.resolve("link");
        try {
            Files.createSymbolicLink(link, real);
        } catch (UnsupportedOperationException | java.io.IOException | SecurityException e) {
            Assumptions.assumeTrue(false, "심볼릭 링크를 만들 수 없는 환경: " + e);
        }

        FolderIndex index = reader.read(link);

        assertThat(index.isFound()).isTrue();
        assertThat(index.files()).extracting(NoteFile::relativePath).containsExactly("sub/note.md");
        assertThat(index.files().get(0).state()).isEqualTo(NoteState.REGISTERED);
    }

    @Test
    void 정션_루트도_읽는다_회귀() throws Exception {
        // 정션 루트는 toRealPath 없이도 걷는다. toRealPath를 증명하는 테스트가 아니라 회귀 확인이다.
        Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().contains("win"), "Windows 전용");
        Path real = root.resolve("real");
        Files.createDirectories(real);
        Files.writeString(real.resolve("a.md"), "본문");
        Path junction = makeJunction(root.resolve("junction"), real);

        FolderIndex index = reader.read(junction);

        assertThat(index.files()).extracting(NoteFile::relativePath).containsExactly("a.md");
    }

    @Test
    void 하위_폴더가_정션이면_따라가지_않는다() throws Exception {
        Path study = root.resolve("study");
        Files.createDirectories(study);
        Files.writeString(study.resolve("keep.md"), "본문");
        Path outside = root.resolve("outside");
        Files.createDirectories(outside);
        Files.writeString(outside.resolve("secret.md"), "본문");
        makeJunction(study.resolve("linked"), outside);

        FolderIndex index = reader.read(study);

        assertThat(index.files()).extracting(NoteFile::relativePath).containsExactly("keep.md");
    }

    /** Windows에서 mklink /J로 정션을 만든다. 만들 수 없으면 테스트를 건너뛴다. */
    private static Path makeJunction(Path link, Path target) throws Exception {
        Assumptions.assumeTrue(System.getProperty("os.name").toLowerCase().contains("win"), "Windows 전용");
        Process p = new ProcessBuilder("cmd", "/c", "mklink", "/J", link.toString(), target.toString())
                .redirectErrorStream(true).start();
        p.getInputStream().readAllBytes();
        Assumptions.assumeTrue(p.waitFor() == 0 && Files.isDirectory(link), "정션을 만들 수 없는 환경");
        return link;
    }

    @Test
    void 태그는_한_파일_안에서_중복을_합친다() throws Exception {
        write("t.md", "---\nid: 3f2b8c1e-9a4d-4e7b-b1c2-7d9e0f6a0001\ntags: [Java, java, JAVA]\n---\n");
        assertThat(file(reader.read(root), "t.md").tags()).isEqualTo(List.of("Java"));
    }
}
