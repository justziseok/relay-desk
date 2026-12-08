package com.relaydesk.auth.domain.member;

/** 위 역할이 아래 역할의 권한을 모두 가집니다(ADMIN ⊃ DEPT_ADMIN ⊃ MEMBER). */
public enum MemberRole { MEMBER, DEPT_ADMIN, ADMIN }
