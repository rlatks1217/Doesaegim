# Doesaegim
학습 기록을 실제 프로젝트 코드 속 문제로 바꿔 복습하는 프로그램

## 한눈에 보기
- 학습 기록(마크다운 파일)이 들어 있는 폴더를 "학습 폴더"로 지정해 읽는다. 기록 본문과 메타정보는 파일이 원본이다.
- DB(MySQL)에는 설정, 등록한 개념 목록, (3단계부터) 문제와 풀이 기록을 둔다.
- 백엔드는 Spring Boot(8080), 화면은 Next.js(3000). 화면의 `/api/*` 요청은 8080으로 넘어간다.
- 지금은 1단계(설정, 학습 폴더 탭)까지 만들었다. 문제 풀기와 돌아보기 탭은 비어 있다.

## 스택
| 구분 | 사용 |
|---|---|
| 백엔드 | Java 25, Spring Boot 4.2, Gradle 9.9 (wrapper), Spring Data JPA, Flyway |
| DB | MySQL 8.4 (Docker) |
| 화면 | Next.js 16, React 19, CSS Modules, react-markdown, mermaid |

## 실행
Windows 기준이다. 파일을 휴지통으로 보내는 기능이 Windows 휴지통을 쓴다.

1. 저장소 루트의 `.env.example`을 `.env`로 복사하고 `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD`를 채운다.
2. DB를 띄운다.
   ```
   docker compose up -d
   ```
3. 백엔드를 띄운다. 테이블은 처음 켤 때 Flyway가 만든다.
   ```
   cd backend
   .\gradlew.bat bootRun
   ```
4. 화면을 띄우고 http://localhost:3000 을 연다. 처음 켜면 설정 화면부터 나온다.
   ```
   cd frontend
   npm install
   npm run dev
   ```

- 테스트: `backend`에서 `.\gradlew.bat test`. DB를 쓰는 테스트가 있어 2번이 먼저 떠 있어야 한다.
- 화면 검사: `frontend`에서 `npm run lint`, `npm run build`.

## 폴더 구조
```
Doesaegim/
├─ docker-compose.yml        MySQL
├─ .env.example              DB 비밀번호 양식 (.env는 git에 올리지 않음)
├─ backend/
│  └─ src/main/
│     ├─ java/com/doesaegim/
│     │  ├─ common/          여러 기능이 같이 쓰는 것
│     │  │  ├─ command/      외부 명령(git, claude, PowerShell) 실행. 10초 제한
│     │  │  ├─ config/       JPA Auditing 설정
│     │  │  └─ entity/       create_dt·update_dt를 가진 공통 엔티티
│     │  ├─ setting/         설정 화면 API (학습 폴더·프로젝트 위치, git·Claude Code 확인)
│     │  ├─ concept/         concept 테이블 엔티티와 저장소
│     │  └─ studyfolder/     학습 폴더 탭의 모든 API
│     └─ resources/
│        ├─ application.yml
│        └─ db/migration/    Flyway SQL (V1, V2 …)
└─ frontend/app/
   ├─ _components/           위 탭 메뉴, 설정 전 화면 막기
   ├─ _lib/                  API 호출과 응답 타입
   ├─ settings/              설정 화면
   ├─ study/                 학습 폴더 목록
   │  └─ file/               파일 화면 (보기·고치기·등록·삭제, mermaid 그리기)
   ├─ practice/              문제 풀기 탭 (비어 있음)
   └─ review/                돌아보기 탭 (비어 있음)
```

### `studyfolder` 패키지
| 클래스 | 하는 일 |
|---|---|
| `StudyFolderController` / `StudyFolderService` | API 입구와 흐름. 메모리 색인을 들고 있고, 쓰기·읽기가 겹치지 않게 잠근다 |
| `StudyFolderReader` | 폴더의 `.md` 파일을 읽어 메모리 색인(`FolderIndex`, `NoteFile`)을 만든다 |
| `StudyFolderStartupReader` | 서버가 켜질 때 한 번 읽는다 |
| `FrontMatterParser` / `FrontMatterWriter` | front matter의 `id`·`tags` 줄을 읽고 고쳐 쓴다 |
| `NoteText` / `NoteEditor` | 파일을 BOM·front matter·본문으로 나누고, 본문·태그 저장 결과를 만든다 |
| `NoteFilePaths` | 화면이 보낸 경로가 학습 폴더 안인지 확인한다 |
| `NoteState` | 파일 상태 (등록됨, 아직 등록되지 않은 기록, 메타정보가 깨짐 …) |
| `TagSuggester` | 태그 자동완성 후보와 등록할 때 미리 채우는 태그 |
| `ConceptSyncService` | 읽은 결과로 concept 테이블을 맞춘다 (새 행, 이름·경로 갱신, 되살리기) |
| `ConceptDeleteService` / `FileTrash` / `DesktopFileTrash` | 삭제. 파일은 휴지통으로 보내고, 내장 디스크가 아니면 막는다 |

## 설계 문서
기획서, 기능 정의, 데이터 설계는 `docs/`에 두고 git에는 올리지 않는다.
