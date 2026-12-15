"use client";

import Link from "next/link";
import { useEffect, useState } from "react";
import styles from "./study.module.css";
import {
  STATE_LABELS,
  fileNameOf,
  folderOf,
  isMessageResponse,
  isStudyFolderResponse,
  type MissingConcept,
  type StudyFile,
  type StudyFolderResponse,
} from "../_lib/studyFolder";

const GENERAL_ERROR = "서버에 연결하지 못했습니다.";
// 서버가 응답은 했지만 실패한 경우(예: 읽은 결과를 DB에 반영하지 못함). 목록은 보여 주지 않는다.
const READ_ERROR = "학습 폴더를 읽지 못했습니다. 잠시 뒤 새로고침하세요.";
const DELETE_ERROR =
  "삭제 중 오류가 났습니다. 학습 폴더를 새로고침해 상태를 확인하세요.";

type Group = { folder: string; files: StudyFile[] };

// 학습 폴더 바로 아래 파일(folder "")을 맨 앞에 두고,
// 나머지는 받은 순서대로 처음 나온 폴더 차례를 따른다.
function groupByFolder(files: StudyFile[]): Group[] {
  const map = new Map<string, StudyFile[]>();
  for (const f of files) {
    const folder = folderOf(f.path);
    const list = map.get(folder);
    if (list) list.push(f);
    else map.set(folder, [f]);
  }
  const groups: Group[] = [];
  const root = map.get("");
  if (root) groups.push({ folder: "", files: root });
  // 폴더 이름순. path 순서만 따르면 "java/concurrency"가 "java"보다 먼저 나온다.
  const folders = [...map.keys()].filter((f) => f !== "").sort();
  for (const folder of folders) {
    groups.push({ folder, files: map.get(folder)! });
  }
  return groups;
}

function FileRow({ file }: { file: StudyFile }) {
  const conflict = file.conflictPaths.length > 0;
  return (
    <li className={styles.item}>
      <div className={styles.row}>
        <Link href={`/study/file?path=${encodeURIComponent(file.path)}`}>
          {fileNameOf(file.path)}
        </Link>
        <span className={styles.state}>
          {STATE_LABELS[file.state]}
          {conflict && <span className={styles.conflictTag}> · id 충돌</span>}
        </span>
      </div>
      {file.errorMessage && <p className={styles.detail}>{file.errorMessage}</p>}
      {conflict && (
        <p className={styles.conflict}>
          같은 id를 가진 파일: {file.conflictPaths.join(", ")}
        </p>
      )}
    </li>
  );
}

export default function StudyFolderView() {
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [data, setData] = useState<StudyFolderResponse | null>(null);
  const [generalError, setGeneralError] = useState<string | null>(null);
  const [deletingId, setDeletingId] = useState<string | null>(null);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  async function load(url: string, init?: RequestInit): Promise<void> {
    try {
      const res = await fetch(url, init);
      const body: unknown = res.ok ? await res.json() : null;
      if (isStudyFolderResponse(body)) {
        setData(body);
        setGeneralError(null);
      } else {
        setData(null);
        setGeneralError(res.ok ? GENERAL_ERROR : READ_ERROR);
      }
    } catch {
      setData(null);
      setGeneralError(GENERAL_ERROR);
    }
  }

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await fetch("/api/study-folder");
        const body: unknown = res.ok ? await res.json() : null;
        if (cancelled) return;
        if (isStudyFolderResponse(body)) setData(body);
        else setGeneralError(res.ok ? GENERAL_ERROR : READ_ERROR);
      } catch {
        if (!cancelled) setGeneralError(GENERAL_ERROR);
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  async function handleRefresh() {
    setRefreshing(true);
    setDeleteError(null);
    await load("/api/study-folder/refresh", { method: "POST" });
    setRefreshing(false);
  }

  async function handleDeleteMissing(m: MissingConcept) {
    if (
      !window.confirm(
        `‘${m.conceptName}’를 목록에서 지울까요?\n파일은 이미 학습 폴더에 없습니다. 같은 파일을 학습 폴더에 다시 넣으면 다시 나타납니다.`,
      )
    )
      return;
    setDeletingId(m.id);
    setDeleteError(null);
    try {
      const res = await fetch(
        `/api/study-folder/missing-concepts/${encodeURIComponent(m.id)}`,
        { method: "DELETE" },
      );
      if (res.ok) {
        await load("/api/study-folder");
      } else {
        let body: unknown = null;
        try {
          body = await res.json();
        } catch {
          body = null;
        }
        setDeleteError(isMessageResponse(body) ? body.message : DELETE_ERROR);
      }
    } catch {
      setDeleteError(GENERAL_ERROR);
    }
    setDeletingId(null);
  }

  const groups = data ? groupByFolder(data.files) : [];

  return (
    <>
      <div className={styles.header}>
        <h1>학습 폴더</h1>
        <button
          type="button"
          onClick={handleRefresh}
          disabled={loading || refreshing}
          className={styles.button}
        >
          {refreshing ? "읽는 중…" : "새로고침"}
        </button>
      </div>

      {loading && <p>불러오는 중…</p>}

      {generalError && (
        <p role="alert" className={styles.error}>
          {generalError}
        </p>
      )}

      {deleteError && (
        <p role="alert" className={styles.error}>
          {deleteError}
        </p>
      )}

      {data && data.folderStatus === "NOT_FOUND" && (
        <p>
          학습 폴더를 찾을 수 없음 <Link href="/settings">설정 화면으로 가기</Link>
        </p>
      )}

      {data &&
        data.folderStatus === "OK" &&
        data.files.length === 0 &&
        data.missingConcepts.length === 0 && (
          <p>학습 폴더에 .md 파일이 없습니다.</p>
        )}

      {data && data.folderStatus === "OK" && (
        <>
          {groups.map((g) => (
            <section key={g.folder} className={styles.group}>
              {g.folder !== "" && <h2 className={styles.groupTitle}>{g.folder}</h2>}
              <ul className={styles.list}>
                {g.files.map((f) => (
                  <FileRow key={f.path} file={f} />
                ))}
              </ul>
            </section>
          ))}

          {data.missingConcepts.length > 0 && (
            <section className={styles.group}>
              <h2 className={styles.groupTitle}>기록을 찾을 수 없음</h2>
              <ul className={styles.list}>
                {data.missingConcepts.map((m) => {
                  const folder = m.lastKnownPath ? folderOf(m.lastKnownPath) : "";
                  return (
                    <li key={m.id} className={`${styles.item} ${styles.row}`}>
                      <span>
                        {m.conceptName}
                        {folder !== "" && (
                          <span className={styles.muted}> ({folder} 폴더)</span>
                        )}
                      </span>
                      <button
                        type="button"
                        className={styles.smallButton}
                        disabled={deletingId !== null}
                        onClick={() => handleDeleteMissing(m)}
                      >
                        {deletingId === m.id ? "삭제 중…" : "삭제"}
                      </button>
                    </li>
                  );
                })}
              </ul>
            </section>
          )}
        </>
      )}
    </>
  );
}
