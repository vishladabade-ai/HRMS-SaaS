package com.hrms.identity.account.domain;

import java.util.List;

/**
 * Default roles (docs/architecture/permission-catalog.md). Platform roles are created once; tenant
 * templates are copied into each new tenant, which can then adjust or clone them.
 */
public final class RoleTemplates {

    public record Template(String code, String name, String description, List<String> permissions) {}

    public static final Template PRODUCT_OWNER = new Template(
            "PRODUCT_OWNER",
            "Product Owner",
            "Full control of the SaaS platform",
            List.of(
                    "platform.tenant.view",
                    "platform.tenant.create",
                    "platform.tenant.update",
                    "platform.tenant.suspend",
                    "platform.plan.configure",
                    "platform.subscription.view",
                    "platform.subscription.update",
                    "platform.support.access_request",
                    "platform.announcement.create",
                    "platform.audit.view",
                    "platform.config.configure"));

    public static final Template PLATFORM_SUPPORT = new Template(
            "PLATFORM_SUPPORT",
            "Platform Support",
            "Read-only platform view; can request time-boxed tenant access",
            List.of("platform.tenant.view", "platform.subscription.view", "platform.support.access_request"));

    public static final Template ORG_ADMIN = new Template(
            "ORG_ADMIN",
            "Organization Admin",
            "Company configuration, users and roles",
            List.of(
                    "org.profile.view",
                    "org.profile.update",
                    "org.structure.view",
                    "org.structure.create",
                    "org.structure.update",
                    "org.structure.delete",
                    "org.position.view",
                    "org.position.create",
                    "org.position.update",
                    "org.position.approve",
                    "org.calendar.configure",
                    "org.settings.configure",
                    "access.user.view",
                    "access.user.create",
                    "access.user.update",
                    "access.user.deactivate",
                    "access.role.view",
                    "access.role.create",
                    "access.role.update",
                    "access.role.delete",
                    "access.role.assign",
                    "access.session.view",
                    "access.session.revoke",
                    "config.settings.configure",
                    "config.customfield.configure",
                    "config.sequence.configure",
                    "workflow.template.configure",
                    "audit.log.view"));

    public static final Template SUPER_HR_ADMIN = new Template(
            "SUPER_HR_ADMIN",
            "Super HR Admin",
            "Complete HR operations",
            List.of(
                    "corehr.employee.view",
                    "corehr.employee.create",
                    "corehr.employee.update",
                    "corehr.employee.delete",
                    "corehr.employee.import",
                    "corehr.employee.export",
                    "corehr.employee.sensitive.view",
                    "corehr.lifecycle.create",
                    "corehr.lifecycle.approve",
                    "corehr.document.view",
                    "corehr.document.upload",
                    "workflow.request.view",
                    "workflow.request.approve",
                    "document.file.view",
                    "document.file.upload",
                    "document.letter.generate",
                    "audit.log.view"));

    public static final Template EMPLOYEE = new Template(
            "EMPLOYEE",
            "Employee",
            "Self-service",
            List.of("corehr.employee.view", "document.file.view", "workflow.request.view"));

    public static final List<Template> PLATFORM = List.of(PRODUCT_OWNER, PLATFORM_SUPPORT);
    public static final List<Template> TENANT = List.of(ORG_ADMIN, SUPER_HR_ADMIN, EMPLOYEE);

    private RoleTemplates() {}
}
