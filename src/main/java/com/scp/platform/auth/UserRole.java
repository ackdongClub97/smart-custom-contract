package com.scp.platform.auth;

/**
 * Drives Spring Security's hasAnyRole(...) checks in SecurityConfig 1:1 (role name ==
 * "ROLE_" + name()). ADMIN is a superset role referenced by every rule in SecurityConfig;
 * it exists so those checks aren't dead code, even though PLANNING.md's 요구사항 표 only
 * calls out EDITOR/APPROVER/USER explicitly.
 */
public enum UserRole {
    EDITOR,
    APPROVER,
    USER,
    ADMIN
}
