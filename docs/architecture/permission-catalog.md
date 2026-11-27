# Permission Catalog v1

## Format
`{module}.{feature}.{action}` with optional data scope.

- **Actions:** `view`, `create`, `update`, `delete`, `approve`, `export`, `import`, `configure`
- **Data scopes:** `own` (my record), `team` (direct + indirect reports), `department` (my org unit subtree), `location`, `legal_entity`, `all` (whole tenant)

A role grants `permission + scope`, e.g. `corehr.employee.view @ department`.
Checks happen in two places: the gateway (module entitled?) and the service (`@RequiresPermission` + scope filter).

## Platform permissions (Product Owner / Platform Support only, not tenant-assignable)

| Permission | Description |
|---|---|
| `platform.tenant.view / create / update` | Tenant management |
| `platform.tenant.suspend` | Suspend/reactivate |
| `platform.plan.configure` | Plans, catalog, entitlements |
| `platform.subscription.view / update` | Subscriptions, invoices, payments |
| `platform.support.access_request` | Request time-boxed access to a tenant |
| `platform.announcement.create` | Platform announcements |
| `platform.audit.view` | Cross-tenant audit |
| `platform.config.configure` | Global platform settings |

## Tenant permissions (Phase 0–1 modules)

| Module | Permissions |
|---|---|
| Organization (02) | `org.profile.view/update`, `org.structure.view/create/update/delete`, `org.position.view/create/update/approve`, `org.calendar.configure`, `org.settings.configure` |
| Access (03) | `access.user.view/create/update/deactivate`, `access.role.view/create/update/delete`, `access.role.assign`, `access.session.view/revoke` |
| Core HR (06) | `corehr.employee.view/create/update/delete/import/export`, `corehr.employee.sensitive.view` (IDs, bank), `corehr.lifecycle.create/approve` (transfer, promotion, confirmation), `corehr.document.view/upload` |
| Workflow (26) | `workflow.template.configure`, `workflow.request.view/approve`, `workflow.delegation.configure` |
| Documents (28) | `document.template.configure`, `document.file.view/upload/delete`, `document.letter.generate` |
| Notifications (37) | `notification.template.configure`, `notification.preference.update` |
| Config (39) | `config.settings.configure`, `config.customfield.configure`, `config.sequence.configure` |
| Audit (40) | `audit.log.view`, `audit.log.export` |

Later modules add their permissions to this catalog in the sprint where they're built.

## Default role templates (tenants can clone and customize)

| Role | Key grants |
|---|---|
| Organization Admin | `org.*`, `access.*`, `config.*`, `workflow.template.configure` @ all |
| Super HR Admin | `corehr.*`, `workflow.*`, `document.*` @ all; `audit.log.view` |
| HR Manager | `corehr.*` @ all except `delete`; `corehr.lifecycle.approve` |
| HR Executive | `corehr.employee.view/create/update` @ assigned locations/legal entities |
| Payroll Admin | `corehr.employee.view`, `corehr.employee.sensitive.view` @ all (+ payroll.* from S11) |
| Recruiter | (recruitment.* from S16) |
| Manager* | `corehr.employee.view @ team`, `workflow.request.approve @ team` |
| Employee* | `corehr.employee.view/update @ own`, `document.file.view @ own`, `workflow.request.view @ own` |
| Auditor | `*.view` and `audit.log.view` @ all; no create/update/delete |

\* Manager, Department Head and Team Lead are **derived** from reporting relationships; the "Manager" grants apply automatically to anyone with reports. "Employee" applies to every user linked to an employee record.
