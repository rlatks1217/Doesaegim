"use client";

import Link from "next/link";
import { useSearchParams } from "next/navigation";
import { useEffect, useState } from "react";
import styles from "./file.module.css";
import {
  STATE_LABELS,
  isMessageResponse,
  isRegisterForm,
  isStudyFileDetail,
  isTagsErrorResponse,
  type RegisterForm,
  type RegisterRequest,
  type StudyFileDetail,
} from "../../_lib/studyFolder";

const GENERAL_ERROR = "서버에 연결하지 못했습니다.";
const FOLDER_NOT_FOUND = "학습 폴더를 찾을 수 없습니다.";
const HASH_MISMATCH_PREFIX = "다른 곳에서 파일이 바뀌었습니다";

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
          field: isTagsErrorResponse(body) ? "tags" : null,
        },
      };
    }
    return { ok: false, error: { status: 0, message: GENERAL_ERROR, field: null } };
  } catch {
    return { ok: false, error: { status: 0, message: GENERAL_ERROR, field: null } };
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
    if (e.nativeEvent.isComposing) return;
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
  const [success, setSuccess] = useState(false);

  const [opening, setOpening] = useState(false);
  const [form, setForm] = useState<RegisterForm | null>(null);
  const [tags, setTags] = useState<string[]>([]);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [tagError, setTagError] = useState<string | null>(null);

  const fileUrl = `/api/study-folder/file?path=${encodeURIComponent(path)}`;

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

  async function reload() {
    closeForm();
    setSuccess(false);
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
    setSuccess(false);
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
      setSuccess(true);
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
        <Link href="/study">← 학습 폴더</Link>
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
          {success && <p className={styles.success}>등록했습니다.</p>}

          {file.state === "UNREGISTERED" && !form && (
            <button
              type="button"
              className={styles.button}
              disabled={opening}
              onClick={openForm}
            >
              {opening ? "불러오는 중…" : "등록"}
            </button>
          )}

          {file.state === "UNREGISTERED" && !form && formError && (
            <ErrorLine message={formError} />
          )}
        </section>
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
