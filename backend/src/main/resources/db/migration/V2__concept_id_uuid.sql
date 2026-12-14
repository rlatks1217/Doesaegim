-- 개념 id를 소문자 UUID(36자)로 바꾸면서 컬럼을 늘린다.

ALTER TABLE concept
    MODIFY COLUMN id VARCHAR(36) COLLATE utf8mb4_0900_bin NOT NULL;
