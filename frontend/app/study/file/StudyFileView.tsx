"use client";

import Link from "next/link";
import { useRouter, useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import styles from "./file.module.css";
import NoteBody from "./NoteBody";
import {
  STATE_LABELS,
  errorFieldOf,
  isMessageResponse,
  isRegisterForm,
  isStudyFileDetail,
  isTagsResponse,
  type EditRequest,
  type RegisterForm,
  type RegisterRequest,
  type StudyFileDetail,
} from "../../_lib/studyFolder";

const GENERAL_ERROR = "서버에 연결하지 못했습니다.";
const FOLDER_NOT_FOUND = "학습 폴더를 찾을 수 없습니다.";
const HASH_MISMATCH_PREFIX = "다른 곳에서 파일이 바뀌었습니다";
const DELETE_HASH_MISMATCH_PREFIX = "파일이 바뀌었습니다";
const DELETE_ERROR =
  "삭제 중 오류가 났습니다. 학습 폴더를 새로고침해 상태를 확인하세요.";

type Failure = { status: number; message: string; field: string | null };
type Result<T> = { ok: true; data: T } | { ok: false; error: Failure };

async function request<T>(
  url: string,
  init: RequestInit | undefined,
  guard: (value: unknown) => value is T,
): Promise<Result<T>> {
  try {
    const res = await fetch(url, init);
    let body: unknown = null;
    try {
      body = await res.json();
    } catch {
      body = null;
    }
    if (res.ok) {
      if (guard(body)) return { ok: true, data: body };
      return { ok: false, error: { status: 0, message: GENERAL_ERROR, field: null } };
    }
    if (isMessageResponse(body)) {
      return {
        ok: false,
        error: {
          status: res.status,
          message: body.message,
          field: errorFieldOf(body),
        },
      };
    }
    return { ok: false, error: { status: 0, message: GENERAL_ERROR, field: null } };
  } catch {
    return { ok: false, error: { status: 0, message: GENERAL_ERROR, field: null } };
  }
}

// DELETE 요청. 성공(204)은 본문이 없다. 실패는 서버 message를 그대로 쓴다.
async function requestNoContent(
  url: string,
): Promise<{ ok: true } | { ok: false; message: string }> {
  try {
    const res = await fetch(url, { method: "DELETE" });
    if (res.ok) return { ok: true };
    // 500은 파일은 휴지통에 갔는데 DB 반영이 실패한 경우일 수 있다. Spring 기본 본문의 문구 대신 고정 안내를 보여 준다.
    if (res.status >= 500) return { ok: false, message: DELETE_ERROR };
    let body: unknown = null;
    try {
      body = await res.json();
    } catch {
      body = null;
    }
    if (isMessageResponse(body)) return { ok: false, message: body.message };
    return { ok: false, message: DELETE_ERROR };
  } catch {
    return { ok: false, message: GENERAL_ERROR };
  }
}

function normalize(tag: string): string {
  return tag.trim().toLowerCase();
}

function ErrorLine({ message }: { message: string }) {
  return (
    <p role="alert" className={styles.error}>
      {message}
      {message === FOLDER_NOT_FOUND && (
        <>
          {" "}
          <Link href="/settings">설정 화면으로 가기</Link>
        </>
      )}
    </p>
  );
}

function TagEditor({
  tags,
  suggestions,
  onChange,
  disabled,
}: {
  tags: string[];
  suggestions: string[];
  onChange: (tags: string[]) => void;
  disabled: boolean;
}) {
  const [input, setInput] = useState("");

  function addTags(raw: string[]) {
    const next = [...tags];
    for (const r of raw) {
      const t = r.trim();
      if (t === "") continue;
      if (next.some((x) => normalize(x) === normalize(t))) continue;
      next.push(t);
    }
    if (next.length !== tags.length) onChange(next);
  }

  function handleInput(value: string) {
    if (value.includes(",")) {
      const parts = value.split(",");
      const rest = parts.pop() ?? "";
      addTags(parts);
      setInput(rest);
    } else {
      setInput(value);
    }
  }

  function handleKeyDown(e: React.KeyboardEvent<HTMLInputElement>) {
    // 한글 조합 중의 Enter는 글자 확정용이다. 일부 브라우저는 조합이 끝난 직후의
    // keydown에서 isComposing이 false여도 keyCode를 229로 준다.
    if (e.nativeEvent.isComposing || e.keyCode === 229) return;
    if (e.key === "Enter") {
      e.preventDefault();
      addTags([input]);
      setInput("");
    } else if (e.key === "Backspace" && input === "" && tags.length > 0) {
      onChange(tags.slice(0, -1));
    }
  }

  const q = normalize(input);
  const shown =
    q === ""
      ? []
      : suggestions.filter(
          (s) =>
            normalize(s).includes(q) &&
            !tags.some((t) => normalize(t) === normalize(s)),
        );

  return (
    <div>
      <div className={styles.chips}>
        {tags.map((t) => (
          <span key={t} className={styles.chip}>
            {t}
            <button
              type="button"
              aria-label={`${t} 빼기`}
              className={styles.chipRemove}
              disabled={disabled}
              onClick={() => onChange(tags.filter((x) => x !== t))}
            >
              ×
            </button>
          </span>
        ))}
        <input
          id="tagInput"
          type="text"
          value={input}
          disabled={disabled}
          className={styles.tagInput}
          placeholder="태그 입력 후 Enter"
          onChange={(e) => handleInput(e.target.value)}
          onKeyDown={handleKeyDown}
          // 입력 칸에 글자를 남긴 채 [저장]을 누르면 그 글자도 태그로 넣는다(버리지 않는다).
          onBlur={() => {
            if (input.trim() !== "") {
              addTags([input]);
              setInput("");
            }
          }}
        />
      </div>
      {shown.length > 0 && (
        <ul className={styles.suggestions}>
          {shown.map((s) => (
            <li key={s}>
              <button
                type="button"
                className={styles.suggestion}
                disabled={disabled}
                // 입력 칸의 포커스를 잃지 않게 한다. 잃으면 onBlur가 치다 만 글자를 태그로 넣는다.
                onMouseDown={(e) => e.preventDefault()}
                onClick={() => {
                  addTags([s]);
                  setInput("");
                }}
              >
                {s}
              </button>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}

function FileScreen({ path }: { path: string }) {
  const [loading, setLoading] = useState(true);
  const [file, setFile] = useState<StudyFileDetail | null>(null);
  const [loadError, setLoadError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  const [editing, setEditing] = useState(false);
  const [draftBody, setDraftBody] = useState("");
  const [editSuggestions, setEditSuggestions] = useState<string[]>([]);
  const [editSaving, setEditSaving] = useState(false);
  const [editError, setEditError] = useState<string | null>(null);
  const [editTagError, setEditTagError] = useState<string | null>(null);
  const [editBodyError, setEditBodyError] = useState<string | null>(null);

  const [opening, setOpening] = useState(false);
  const [form, setForm] = useState<RegisterForm | null>(null);
  const [tags, setTags] = useState<string[]>([]);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [tagError, setTagError] = useState<string | null>(null);

  const router = useRouter();
  const [deleting, setDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  const fileUrl =`/api/study-folder/file?path=${encodeURIComponent(path)}`;

  useEffect(() => {
    let cancelled = false;
    (async () => {
      const r = await request(
        `/api/study-folder/file?path=${encodeURIComponent(path)}`,
        undefined,
        isStudyFileDetail,
      );
      if (cancelled) return;
      if (r.ok) setFile(r.data);
      else setLoadError(r.error.message);
      setLoading(false);
    })();
    return () => {
      cancelled = true;
    };
  }, [path]);

  function closeForm() {
    setForm(null);
    setFormError(null);
    setTagError(null);
  }

  function closeEdit() {
    setEditing(false);
    setEditError(null);
    setEditTagError(null);
    setEditBodyError(null);
  }

  const tagsEditable =
    file !== null && (file.state === "REGISTERED" || file.state === "INCOMPLETE");
  const canEdit =
    file !== null && file.state !== "UNREADABLE" && file.bodyEditable;

  // 줄바꿈 차이(CRLF/LF)만으로 "고쳤다"고 보지 않는다.
  const lf = (s: string) => s.replace(/\r\n?/g, "\n");
  // 태그를 바꾼 경우에만 서버로 보낸다. 안 바꾼 태그를 보내면 서버가 검사·정리하면서
  // tags 줄을 다시 쓰거나(앞뒤 공백), 쓸 수 없는 문자로 본문 저장까지 막을 수 있다.
  const tagsChanged =
    tagsEditable &&
    file !== null &&
    (tags.length !== file.tags.length || tags.some((t, i) => t !== file.tags[i]));
  const dirty =
    editing &&
    file !== null &&
    (lf(draftBody) !== lf(file.body ?? "") || tagsChanged);

  useEffect(() => {
    if (!dirty) return;
    function warn(e: BeforeUnloadEvent) {
      e.preventDefault();
    }
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  async function openEdit() {
    if (!file) return;
    setSuccess(null);
    setFormError(null);
    setDraftBody(file.body ?? "");
    setTags(file.tags);
    setEditSuggestions([]);
    closeEdit();
    setEditing(true);
    if (tagsEditable) {
      const r = await request("/api/study-folder/tags", undefined, isTagsResponse);
      if (r.ok) setEditSuggestions(r.data.tags);
    }
  }

  function cancelEdit() {
    if (dirty && !window.confirm("고친 내용을 버릴까요?")) return;
    closeEdit();
  }

  async function reloadAfterConflict() {
    if (!window.confirm("고친 내용을 버리고 다시 불러올까요?")) return;
    closeEdit();
    await reload();
  }

  async function saveEdit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!file) return;
    setEditSaving(true);
    setEditError(null);
    setEditTagError(null);
    setEditBodyError(null);
    // 바꾸지 않았으면 원래 본문을 그대로 보낸다. 바꿨고 원래 CRLF였다면 CRLF로 돌려 보낸다.
    const original = file.body ?? "";
    let body = original;
    if (lf(draftBody) !== lf(original)) {
      body = original.includes("\r\n")
        ? lf(draftBody).replace(/\n/g, "\r\n")
        : lf(draftBody);
    }
    const payload: EditRequest = {
      path: file.path,
      hash: file.hash,
      body,
      tags: tagsChanged ? tags : null,
    };
    const r = await request(
      "/api/study-folder/file",
      {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      },
      isStudyFileDetail,
    );
    if (r.ok) {
      setFile(r.data);
      setLoadError(null);
      closeEdit();
      setSuccess("저장했습니다.");
    } else if (r.error.status === 400 && r.error.field === "tags") {
      setEditTagError(r.error.message);
    } else if (r.error.status === 400 && r.error.field === "body") {
      setEditBodyError(r.error.message);
    } else {
      setEditError(r.error.message);
    }
    setEditSaving(false);
  }

  async function handleDelete() {
    if (!file) return;
    const lines = ["이 파일을 휴지통으로 보낼까요?", `파일: ${file.path}`];
    const hasConcept = file.state === "REGISTERED" || file.state === "INCOMPLETE";
    if (hasConcept) {
      if (file.conceptName) lines.push(`개념: ${file.conceptName}`);
      lines.push(
        "개념은 학습 폴더 목록에서 사라집니다. 휴지통에서 파일을 복원하면 다시 나타납니다.",
      );
    }
    if (!window.confirm(lines.join("\n"))) return;
    setDeleting(true);
    setDeleteError(null);
    setSuccess(null);
    const r = await requestNoContent(
      `/api/study-folder/file?path=${encodeURIComponent(file.path)}&hash=${encodeURIComponent(file.hash)}`,
    );
    if (r.ok) {
      router.replace("/study");
      return;
    }
    setDeleteError(r.message);
    setDeleting(false);
  }

  async function reload() {
    closeForm();
    setSuccess(null);
    setDeleteError(null);
    const r = await request(fileUrl, undefined, isStudyFileDetail);
    if (r.ok) {
      setFile(r.data);
      setLoadError(null);
    } else {
      setFile(null);
      setLoadError(r.error.message);
    }
  }

  async function openForm() {
    setOpening(true);
    setSuccess(null);
    setFormError(null);
    setTagError(null);
    const r = await request(
      `/api/study-folder/register-form?path=${encodeURIComponent(path)}`,
      undefined,
      isRegisterForm,
    );
    if (r.ok) {
      setForm(r.data);
      setTags(r.data.tags);
    } else {
      setFormError(r.error.message);
    }
    setOpening(false);
  }

  async function save(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    if (!form) return;
    setSaving(true);
    setFormError(null);
    setTagError(null);
    const body: RegisterRequest = { path: form.path, hash: form.hash, tags };
    const r = await request(
      "/api/study-folder/register",
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
      },
      isStudyFileDetail,
    );
    if (r.ok) {
      setFile(r.data);
      setLoadError(null);
      closeForm();
      setSuccess("등록했습니다.");
    } else if (r.error.status === 400 && r.error.field === "tags") {
      setTagError(r.error.message);
    } else {
      setFormError(r.error.message);
    }
    setSaving(false);
  }

  const conflict = file !== null && file.conflictPaths.length > 0;

  return (
    <>
      <p>
        <Link
          href="/study"
          onClick={(e) => {
            if (dirty && !window.confirm("고친 내용을 버릴까요?")) e.preventDefault();
          }}
        >
          ← 학습 폴더
        </Link>
      </p>
      <h1 className={styles.path}>{path}</h1>

      {loading && <p>불러오는 중…</p>}
      {loadError && <ErrorLine message={loadError} />}

      {file && (
        <section className={styles.meta}>
          <p className={styles.stateLine}>
            {STATE_LABELS[file.state]}
            {conflict && <span className={styles.conflictText}> · id 충돌</span>}
          </p>
          {file.errorMessage && <p className={styles.detail}>{file.errorMessage}</p>}
          {conflict && (
            <p className={styles.conflictText}>
              같은 id를 가진 파일: {file.conflictPaths.join(", ")}
            </p>
          )}
          {file.state === "REGISTERED" && (
            <p>
              태그: {file.tags.length > 0 ? file.tags.join(", ") : "없음"}
            </p>
          )}
          {success && <p className={styles.success}>{success}</p>}

          {!form && !editing && (
            <div className={styles.actions}>
              {canEdit && (
                <button type="button" className={styles.subButton}
                  disabled={deleting}
                  onClick={openEdit}
                >
                  고치기
                </button>
              )}
              {file.state === "UNREGISTERED" && (
                <button
                  type="button"
                  className={styles.button}
                  disabled={opening || deleting}
                  onClick={openForm}
                >
                  {opening ? "불러오는 중…" : "등록"}
                </button>
              )}
              <button
                type="button"
                className={styles.subButton}
                disabled={deleting || opening}
                onClick={handleDelete}
              >
                {deleting ? "삭제 중…" : "삭제"}
              </button>
            </div>
          )}

          {!form && !editing && deleteError && (
            <div className={styles.formError}>
              <ErrorLine message={deleteError} />
              {deleteError.startsWith(DELETE_HASH_MISMATCH_PREFIX) && (
                <button
                  type="button"
                  className={styles.subButton}
                  onClick={reload}
                  disabled={deleting}
                >
                  다시 불러오기
                </button>
              )}
            </div>
          )}

          {file.state === "UNREGISTERED" && !form && !editing && formError && (
            <ErrorLine message={formError} />
          )}
        </section>
      )}

      {file && editing && (
        <form onSubmit={saveEdit} className={styles.editForm}>
          {editError && (
            <div className={styles.formError}>
              <ErrorLine message={editError} />
              {editError.startsWith(HASH_MISMATCH_PREFIX) && (
                <button
                  type="button"
                  className={styles.subButton}
                  onClick={reloadAfterConflict}
                  disabled={editSaving}
                >
                  다시 불러오기
                </button>
              )}
            </div>
          )}

          <p className={styles.muted}>
            이름은 Obsidian에서 바꾼 뒤 새로고침하세요.
          </p>

          {tagsEditable && (
            <div className={styles.field}>
              <label htmlFor="tagInput" className={styles.label}>
                태그
              </label>
              <TagEditor
                tags={tags}
                suggestions={editSuggestions}
                onChange={setTags}
                disabled={editSaving}
              />
              {editTagError && (
                <p role="alert" className={styles.error}>
                  {editTagError}
                </p>
              )}
            </div>
          )}

          <div className={styles.field}>
            <label htmlFor="bodyInput" className={styles.label}>
              본문
            </label>
            <textarea
              id="bodyInput"
              className={styles.bodyInput}
              rows={24}
              value={draftBody}
              disabled={editSaving}
              onChange={(e) => setDraftBody(e.target.value)}
            />
            {editBodyError && (
              <p role="alert" className={styles.error}>
                {editBodyError}
              </p>
            )}
          </div>

          <div className={styles.actions}>
            <button type="submit" className={styles.button} disabled={editSaving}>
              {editSaving ? "저장 중…" : "저장"}
            </button>
            <button
              type="button"
              className={styles.subButton}
              disabled={editSaving}
              onClick={cancelEdit}
            >
              취소
            </button>
          </div>
        </form>
      )}

      {file && !editing && file.body !== null && file.body.trim() !== "" && (
        <NoteBody body={file.body} />
      )}

      {file && form && (
        <form onSubmit={save} className={styles.form}>
          {formError && (
            <div className={styles.formError}>
              <ErrorLine message={formError} />
              {formError.startsWith(HASH_MISMATCH_PREFIX) && (
                <button
                  type="button"
                  className={styles.subButton}
                  onClick={reload}
                  disabled={saving}
                >
                  다시 불러오기
                </button>
              )}
            </div>
          )}

          <div className={styles.field}>
            <span className={styles.label}>개념 이름</span>
            <span>
              {form.conceptName}{" "}
              <small className={styles.muted}>개념 이름은 파일 이름입니다.</small>
            </span>
          </div>

          <div className={styles.field}>
            <label htmlFor="tagInput" className={styles.label}>
              태그
            </label>
            <TagEditor
              tags={tags}
              suggestions={form.tagSuggestions}
              onChange={setTags}
              disabled={saving}
            />
            {tagError && (
              <p role="alert" className={styles.error}>
                {tagError}
              </p>
            )}
          </div>

          <div className={styles.actions}>
            <button type="submit" className={styles.button} disabled={saving}>
              {saving ? "저장 중…" : "저장"}
            </button>
            <button
              type="button"
              className={styles.subButton}
              disabled={saving}
              onClick={closeForm}
            >
              취소
            </button>
          </div>
        </form>
      )}
    </>
  );
}

export default function StudyFileView() {
  const path = useSearchParams().get("path");
  if (path === null || path === "") {
    return (
      <>
        <p>
          <Link href="/study">← 학습 폴더</Link>
        </p>
        <p role="alert" className={styles.error}>
          파일 경로가 없습니다.
        </p>
      </>
    );
  }
  return <FileScreen key={path} path={path} />;
}
