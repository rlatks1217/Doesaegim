"use client";

import { useEffect, useState } from "react";
import styles from "./settings.module.css";
import {
  isSettingsErrorResponse,
  isSettingsResponse,
  isSettingsUpdateResponse,
  type ClaudeCodeStatus,
  type SettingsFieldName,
  type SettingsUpdateRequest,
} from "../_lib/settings";

const GENERAL_ERROR = "서버에 연결하지 못했습니다.";

export default function SettingsForm() {
  const [loading, setLoading] = useState(true);
  const [configured, setConfigured] = useState(true);
  const [claudeCode, setClaudeCode] = useState<ClaudeCodeStatus | null>(null);
  const [studyFolderPath, setStudyFolderPath] = useState("");
  const [projectPath, setProjectPath] = useState("");
  const [saving, setSaving] = useState(false);
  const [generalError, setGeneralError] = useState<string | null>(null);
  const [fieldError, setFieldError] = useState<{
    field: SettingsFieldName;
    message: string;
  } | null>(null);
  const [saved, setSaved] = useState(false);
  const [warnings, setWarnings] = useState<string[]>([]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const res = await fetch("/api/settings");
        const data: unknown = res.ok ? await res.json() : null;
        if (cancelled) return;
        if (!isSettingsResponse(data)) {
          setGeneralError(GENERAL_ERROR);
        } else {
          setConfigured(data.configured);
          setClaudeCode(data.claudeCode);
          setStudyFolderPath(data.studyFolderPath ?? "");
          setProjectPath(data.projectPath ?? "");
        }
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

  async function handleSubmit(e: React.FormEvent<HTMLFormElement>) {
    e.preventDefault();
    setSaving(true);
    setGeneralError(null);
    setFieldError(null);
    setSaved(false);
    setWarnings([]);

    const body: SettingsUpdateRequest = {
      studyFolderPath,
      projectPath: projectPath === "" ? null : projectPath,
    };

    try {
      const res = await fetch("/api/settings", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(body),
      });
      let data: unknown = null;
      try {
        data = await res.json();
      } catch {
        data = null;
      }
      if (res.ok && isSettingsUpdateResponse(data)) {
        setSaved(true);
        setWarnings(data.warnings);
        setConfigured(true);
      } else if (res.status === 400 && isSettingsErrorResponse(data)) {
        setFieldError({ field: data.field, message: data.message });
      } else {
        setGeneralError(GENERAL_ERROR);
      }
    } catch {
      setGeneralError(GENERAL_ERROR);
    } finally {
      setSaving(false);
    }
  }

  if (loading) return <p>불러오는 중…</p>;

  return (
    <form onSubmit={handleSubmit} className={styles.form}>
      {generalError && (
        <p role="alert" className={styles.error}>
          {generalError}
        </p>
      )}
      {!configured && (
        <p className={styles.notice}>
          처음 쓰는 경우 학습 폴더 위치를 먼저 정하세요.
        </p>
      )}

      <div className={styles.field}>
        <label htmlFor="studyFolderPath">학습 폴더 위치</label>
        <input
          id="studyFolderPath"
          type="text"
          value={studyFolderPath}
          onChange={(e) => setStudyFolderPath(e.target.value)}
        />
        <small>폴더의 절대 경로를 붙여 넣으세요. 예: C:\study\notes</small>
        {fieldError?.field === "studyFolderPath" && (
          <p role="alert" className={styles.error}>
            {fieldError.message}
          </p>
        )}
      </div>

      <div className={styles.field}>
        <label htmlFor="projectPath">프로젝트 위치 (선택)</label>
        <input
          id="projectPath"
          type="text"
          value={projectPath}
          onChange={(e) => setProjectPath(e.target.value)}
        />
        <small>폴더의 절대 경로를 붙여 넣으세요. 예: C:\study\notes</small>
        {fieldError?.field === "projectPath" && (
          <p role="alert" className={styles.error}>
            {fieldError.message}
          </p>
        )}
      </div>

      <p>
        Claude Code:{" "}
        {claudeCode?.installed
          ? `설치됨 (${claudeCode.version ?? ""})`
          : "설치되지 않음"}
      </p>

      <button type="submit" disabled={saving} className={styles.button}>
        {saving ? "저장 중…" : "저장"}
      </button>

      {saved && (
        <div className={styles.success}>
          <p>저장했습니다.</p>
          {warnings.length > 0 && (
            <ul>
              {warnings.map((w, i) => (
                <li key={i}>{w}</li>
              ))}
            </ul>
          )}
        </div>
      )}
    </form>
  );
}
