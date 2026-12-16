package com.doesaegim.studyfolder.domain;

/** 파일 상태 (데이터 설계 5절). 판정 순서: UNREADABLE, META_ERROR, FOREIGN_ID, UNREGISTERED, INCOMPLETE, REGISTERED. */
public enum NoteState {
    UNREADABLE,
    META_ERROR,
    FOREIGN_ID,
    UNREGISTERED,
    INCOMPLETE,
    REGISTERED
}
