package com.hrms.common.security;

public enum UserType {
    /** A user of one tenant (HR, managers, employees, tenant admins). Token carries tenant_id. */
    TENANT,
    /** Product Owner / Platform Support. No tenant; tenant data only via approved support access (S7). */
    PLATFORM
}
