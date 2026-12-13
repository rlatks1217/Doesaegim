-- 1단계: 설정과 학습 폴더 탭 (데이터 설계 문서 3·4절)

CREATE TABLE app_path_setting (
    id                INT           NOT NULL,
    study_folder_path VARCHAR(1000) NOT NULL,
    project_path      VARCHAR(1000) NULL,
    create_dt         DATETIME      NOT NULL,
    update_dt         DATETIME      NULL,
    CONSTRAINT pk_app_path_setting PRIMARY KEY (id),
    CONSTRAINT ck_app_path_setting_single_row CHECK (id = 1)
);

CREATE TABLE concept (
    id              VARCHAR(20) COLLATE utf8mb4_0900_bin NOT NULL,
    concept_name    VARCHAR(200)  NOT NULL,
    last_known_path VARCHAR(1000) NOT NULL,
    create_dt       DATETIME      NOT NULL,
    update_dt       DATETIME      NULL,
    delete_dt       DATETIME      NULL,
    CONSTRAINT pk_concept PRIMARY KEY (id)
);
