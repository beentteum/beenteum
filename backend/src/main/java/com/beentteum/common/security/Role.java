package com.beentteum.common.security;

/**
 * 서비스 권한. users.role, JWT 의 role claim, Spring Security 권한(ROLE_xxx)에 사용한다.
 */
public enum Role {
    USER,
    ADMIN;

    /** Spring Security hasRole("USER") 검사에 맞는 권한 문자열 */
    public String authority() {
        return "ROLE_" + name();
    }
}
