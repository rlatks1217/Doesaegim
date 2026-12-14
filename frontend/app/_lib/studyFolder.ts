export type FolderStatus = "OK" | "NOT_FOUND";

export type FileState =
  | "UNREADABLE"
  | "META_ERROR"
  | "FOREIGN_ID"
  | "UNREGISTERED"
  | "INCOMPLETE"
  | "REGISTERED";

export type StudyFile = {
  path: string;
  state: FileState;
  id: string | null;
  conceptName: string | null;
  tags: string[];
  errorMessage: string | null;
  conflictPaths: string[];
};

export type MissingConcept = {
  id: string;
  conceptName: string;
  lastKnownPath: string | null;
};

export type StudyFolderResponse = {
  folderStatus: FolderStatus;
  files: StudyFile[];
  missingConcepts: MissingConcept[];
};

const FILE_STATES: readonly string[] = [
  "UNREADABLE",
  "META_ERROR",
  "FOREIGN_ID",
  "UNREGISTERED",
  "INCOMPLETE",
  "REGISTERED",
];

function isStringArray(value: unknown): value is string[] {
  return Array.isArray(value) && value.every((x) => typeof x === "string");
}

function isStringOrNull(value: unknown): value is string | null {
  return value === null || typeof value === "string";
}

function isStudyFile(value: unknown): value is StudyFile {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.path === "string" &&
    typeof v.state === "string" &&
    FILE_STATES.includes(v.state) &&
    isStringOrNull(v.id) &&
    isStringOrNull(v.conceptName) &&
    isStringArray(v.tags) &&
    isStringOrNull(v.errorMessage) &&
    isStringArray(v.conflictPaths)
  );
}

/** 파일 한 개 조회·등록 응답. 목록의 파일 항목에 hash가 더해진 모양. */
export type StudyFileDetail = StudyFile & {
  hash: string;
  body: string | null;
  bodyEditable: boolean;
};

export type TagsResponse = { tags: string[] };

/** body나 tags가 null이면 서버는 그것을 건드리지 않는다. */
export type EditRequest = {
  path: string;
  hash: string;
  body: string | null;
  tags: string[] | null;
};

export type RegisterForm = {
  path: string;
  conceptName: string;
  tags: string[];
  tagSuggestions: string[];
  hash: string;
};

export type RegisterRequest = {
  path: string;
  hash: string;
  tags: string[];
};

export type MessageResponse = { message: string };
export type TagsErrorResponse = { field: "tags"; message: string };

export function isStudyFileDetail(value: unknown): value is StudyFileDetail {
  if (!isStudyFile(value)) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.hash === "string" &&
    isStringOrNull(v.body) &&
    typeof v.bodyEditable === "boolean"
  );
}

export function isTagsResponse(value: unknown): value is TagsResponse {
  if (typeof value !== "object" || value === null) return false;
  return isStringArray((value as Record<string, unknown>).tags);
}

export function isRegisterForm(value: unknown): value is RegisterForm {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.path === "string" &&
    typeof v.conceptName === "string" &&
    isStringArray(v.tags) &&
    isStringArray(v.tagSuggestions) &&
    typeof v.hash === "string"
  );
}

export function isMessageResponse(value: unknown): value is MessageResponse {
  if (typeof value !== "object" || value === null) return false;
  return typeof (value as Record<string, unknown>).message === "string";
}

export function isTagsErrorResponse(value: unknown): value is TagsErrorResponse {
  if (!isMessageResponse(value)) return false;
  return (value as Record<string, unknown>).field === "tags";
}

/** 400 응답의 field 값. "tags"나 "body"가 아니면 null. */
export function errorFieldOf(value: unknown): "tags" | "body" | null {
  if (!isMessageResponse(value)) return null;
  const f = (value as Record<string, unknown>).field;
  return f === "tags" || f === "body" ? f : null;
}

function isMissingConcept(value: unknown): value is MissingConcept {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    typeof v.id === "string" &&
    typeof v.conceptName === "string" &&
    isStringOrNull(v.lastKnownPath)
  );
}

export function isStudyFolderResponse(
  value: unknown,
): value is StudyFolderResponse {
  if (typeof value !== "object" || value === null) return false;
  const v = value as Record<string, unknown>;
  return (
    (v.folderStatus === "OK" || v.folderStatus === "NOT_FOUND") &&
    Array.isArray(v.files) &&
    v.files.every(isStudyFile) &&
    Array.isArray(v.missingConcepts) &&
    v.missingConcepts.every(isMissingConcept)
  );
}

export const STATE_LABELS: Record<FileState, string> = {
  REGISTERED: "등록됨",
  UNREGISTERED: "아직 등록되지 않은 기록",
  INCOMPLETE: "메타정보 없음",
  META_ERROR: "메타정보가 깨짐",
  FOREIGN_ID: "형식이 다른 id",
  UNREADABLE: "읽을 수 없음",
};

/** 마지막 '/' 앞부분. '/'가 없으면 빈 문자열. */
export function folderOf(path: string): string {
  const i = path.lastIndexOf("/");
  return i < 0 ? "" : path.slice(0, i);
}

/** 마지막 '/' 뒷부분. */
export function fileNameOf(path: string): string {
  return path.slice(path.lastIndexOf("/") + 1);
}
