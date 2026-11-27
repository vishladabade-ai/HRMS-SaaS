-- One database + one dedicated user per service (ADR 0002).
-- Each user can only touch its own database. LOCAL DEVELOPMENT PASSWORDS ONLY.
-- Runs automatically on first start of the MySQL container (empty volume),
-- or manually: mysql -uroot -p < 01-create-databases.sql
-- Add a block here whenever a new service is created.

CREATE DATABASE IF NOT EXISTS hrms_hello        CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_platform     CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_identity     CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_audit        CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_config       CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_organization CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_core_hr      CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_workflow     CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_document     CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_notification CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_time         CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS hrms_payroll      CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS keycloak          CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'hello_svc'@'%'        IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'platform_svc'@'%'     IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'identity_svc'@'%'     IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'audit_svc'@'%'        IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'config_svc'@'%'       IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'organization_svc'@'%' IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'core_hr_svc'@'%'      IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'workflow_svc'@'%'     IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'document_svc'@'%'     IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'notification_svc'@'%' IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'time_svc'@'%'         IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'payroll_svc'@'%'      IDENTIFIED BY 'hrms_local';
CREATE USER IF NOT EXISTS 'keycloak'@'%'         IDENTIFIED BY 'hrms_local';

GRANT ALL PRIVILEGES ON hrms_hello.*        TO 'hello_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_platform.*     TO 'platform_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_identity.*     TO 'identity_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_audit.*        TO 'audit_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_config.*       TO 'config_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_organization.* TO 'organization_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_core_hr.*      TO 'core_hr_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_workflow.*     TO 'workflow_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_document.*     TO 'document_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_notification.* TO 'notification_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_time.*         TO 'time_svc'@'%';
GRANT ALL PRIVILEGES ON hrms_payroll.*      TO 'payroll_svc'@'%';
GRANT ALL PRIVILEGES ON keycloak.*          TO 'keycloak'@'%';

FLUSH PRIVILEGES;
