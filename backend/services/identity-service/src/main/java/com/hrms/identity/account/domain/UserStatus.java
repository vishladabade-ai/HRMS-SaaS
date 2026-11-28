package com.hrms.identity.account.domain;

public enum UserStatus {
    /** Created, invite sent, no password yet. Cannot log in. */
    INVITED,
    ACTIVE,
    /** Deactivated by an admin or on separation. Cannot log in. */
    DISABLED
}
