-- Starter plan catalogue. Prices are placeholders until FRD 01 open question 1 (pricing model) is
-- answered; change them by publishing a new plan version, never by editing these rows.
-- Created by SYSTEM (00000000-0000-0000-0000-000000000001).

SET @system = UUID_TO_BIN('00000000-0000-0000-0000-000000000001');
SET @now = UTC_TIMESTAMP(6);

SET @trial = UUID_TO_BIN('0193f2c4-0000-7000-8000-000000000101');
SET @starter = UUID_TO_BIN('0193f2c4-0000-7000-8000-000000000102');
SET @growth = UUID_TO_BIN('0193f2c4-0000-7000-8000-000000000103');
SET @enterprise = UUID_TO_BIN('0193f2c4-0000-7000-8000-000000000104');

INSERT INTO plan (id, code, plan_version, name, description, pricing_model, price_amount, currency, billing_period,
                  trial, trial_days, max_employees, max_users, max_storage_gb, status,
                  created_at, created_by, updated_at, updated_by, version) VALUES
 (@trial,      'TRIAL',      1, 'Free trial', '14-day trial of the core HR suite', 'FLAT',           0.00, 'INR', 'MONTHLY', TRUE, 14,   50,   60,  2, 'PUBLISHED', @now, @system, @now, @system, 0),
 (@starter,    'STARTER',    1, 'Starter',    'Core HR, attendance and leave',       'PER_EMPLOYEE',  60.00, 'INR', 'MONTHLY', FALSE, NULL, 200,  250, 20, 'PUBLISHED', @now, @system, @now, @system, 0),
 (@growth,     'GROWTH',     1, 'Growth',     'Starter plus payroll and exit',       'PER_EMPLOYEE', 120.00, 'INR', 'MONTHLY', FALSE, NULL, 1500, 1600, 100, 'PUBLISHED', @now, @system, @now, @system, 0),
 (@enterprise, 'ENTERPRISE', 1, 'Enterprise', 'All released modules',                'PER_EMPLOYEE', 200.00, 'INR', 'ANNUAL',  FALSE, NULL, NULL, NULL, NULL, 'PUBLISHED', @now, @system, @now, @system, 0);

-- Always-included modules (ORGANIZATION, ACCESS, NOTIFICATIONS, SYSTEM_CONFIG, SECURITY_AUDIT) are added
-- automatically to every entitlement set and are therefore not listed here.
INSERT INTO plan_module (plan_id, module_code) VALUES
 (@trial, 'CORE_HR'), (@trial, 'ATTENDANCE'), (@trial, 'LEAVE'), (@trial, 'ESS'), (@trial, 'MSS'), (@trial, 'DOCUMENTS'),
 (@starter, 'CORE_HR'), (@starter, 'POSITION'), (@starter, 'ATTENDANCE'), (@starter, 'LEAVE'), (@starter, 'ESS'),
 (@starter, 'MSS'), (@starter, 'DOCUMENTS'),
 (@growth, 'CORE_HR'), (@growth, 'POSITION'), (@growth, 'ATTENDANCE'), (@growth, 'LEAVE'), (@growth, 'SCHEDULING'),
 (@growth, 'PAYROLL'), (@growth, 'ESS'), (@growth, 'MSS'), (@growth, 'DOCUMENTS'), (@growth, 'EXIT'),
 (@enterprise, 'CORE_HR'), (@enterprise, 'POSITION'), (@enterprise, 'ATTENDANCE'), (@enterprise, 'LEAVE'),
 (@enterprise, 'SCHEDULING'), (@enterprise, 'PAYROLL'), (@enterprise, 'ESS'), (@enterprise, 'MSS'),
 (@enterprise, 'DOCUMENTS'), (@enterprise, 'EXIT'), (@enterprise, 'RECRUITMENT'), (@enterprise, 'ONBOARDING');
