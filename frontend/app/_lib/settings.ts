export type ClaudeCodeStatus = {
  installed: boolean;
  version: string | null;
};

export type SettingsResponse = {
  configured: boolean;
  studyFolderPath: string | null;
  projectPath: string | null;
  claudeCode: ClaudeCodeStatus;
};

export type SettingsUpdateRequest = {
  studyFolderPath: string;
  projectPath: string | null;
};

export type SettingsUpdateResponse = {
  warnings: string[];
};

export type SettingsFieldName = "studyFolderPath" | "projectPath";

export type SettingsErrorResponse = {
  field: SettingsFieldName;
  message: string;
};

export function isSettingsResponse(value: unknown): value is SettingsResponse {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  const cc = v.claudeCode as Record<string, unknown> | null | undefined;
  return (
    typeof v.configured === "boolean" &&
    typeof cc === "object" &&
    cc !== null &&
    typeof cc.installed === "boolean"
  );
}

export function isSettingsUpdateResponse(
  value: unknown,
): value is SettingsUpdateResponse {
  if (typeof value !== "object" || value === null) return false;
  const w = (value as Record<string, unknown>).warnings;
  return Array.isArray(w) && w.every((x) => typeof x === "string");
}

export function isSettingsErrorResponse(
  value: unknown,
): value is SettingsErrorResponse {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    (v.field === "studyFolderPath" || v.field === "projectPath") &&
    typeof v.message === "string"
  );
}
