import { useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ApiError } from '@/shared/api/client';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useUnsavedChangesWarning } from '@/shared/hooks/useUnsavedChangesWarning';
import { Field, FormError } from '@/shared/ui/form';
import { serverFieldErrors, type FieldErrors } from '@/shared/ui/formErrors';
import { formatMoney } from '@/shared/ui/format';
import { useToast } from '@/shared/ui/toast';
import { platformApi } from './api';
import {
  CODE_FIELDS,
  EMPTY_REGISTER_TENANT as EMPTY,
  SERVER_FIELDS,
  suggestTenantCode as suggestCode,
  toRegisterTenantInput as toInput,
  validateRegisterTenant as validate,
  type RegisterTenantValues as FormValues,
} from './registerTenantForm';

export function RegisterTenantPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const [values, setValues] = useState<FormValues>(EMPTY);
  const [codeEdited, setCodeEdited] = useState(false);
  const [errors, setErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [saved, setSaved] = useState(false);
  const plans = useApiQuery('plans', (signal) => platformApi.listPlans(signal));
  const publishedPlans = plans.data?.filter((p) => p.status === 'PUBLISHED') ?? [];

  const dirty = !saved && JSON.stringify(values) !== JSON.stringify(EMPTY);
  useUnsavedChangesWarning(dirty && !submitting);

  const set = (field: keyof FormValues, value: string) => {
    setValues((v) => {
      const next = { ...v, [field]: value };
      if (field === 'name' && !codeEdited) next.code = suggestCode(value);
      return next;
    });
    if (errors[field]) setErrors((e) => ({ ...e, [field]: undefined }));
  };

  const onSubmit = async (event: FormEvent) => {
    event.preventDefault();
    if (submitting) return; // no duplicate submission
    const clientErrors = validate(values);
    setErrors(clientErrors);
    setFormError(null);
    if (Object.values(clientErrors).some(Boolean)) return;

    setSubmitting(true);
    try {
      const { data } = await platformApi.registerTenant(toInput(values));
      setSaved(true);
      toast.success(`${data.name} registered. An invitation goes to ${data.primaryAdmin.email}.`);
      navigate(`/platform/tenants/${data.id}`, { replace: true });
    } catch (err) {
      if (!(err instanceof ApiError)) throw err;
      const fieldFromCode = err.code ? CODE_FIELDS[err.code] : undefined;
      if (fieldFromCode) {
        setErrors({ [fieldFromCode]: err.message });
      } else if (err.kind === 'validation' && err.details.length) {
        const mapped: FieldErrors = {};
        for (const [path, message] of Object.entries(serverFieldErrors(err))) {
          mapped[SERVER_FIELDS[path] ?? path] = message;
        }
        setErrors(mapped);
        setFormError('Please correct the highlighted fields.');
      } else {
        setFormError(err.message);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const reset = () => {
    setValues(EMPTY);
    setCodeEdited(false);
    setErrors({});
    setFormError(null);
  };

  return (
    <>
      <nav className="breadcrumbs" aria-label="Breadcrumb">
        <Link to="/platform/tenants">Tenants</Link> <span aria-hidden="true">/</span> Register
      </nav>
      <h1 className="page-title">Register tenant</h1>

      <form className="card form" onSubmit={onSubmit} noValidate>
        {formError && <FormError>{formError}</FormError>}

        <fieldset disabled={submitting}>
          <legend>Organisation</legend>
          <Field label="Organisation name" required error={errors.name}>
            <input
              value={values.name}
              maxLength={200}
              autoComplete="organization"
              onChange={(e) => set('name', e.target.value)}
            />
          </Field>
          <Field
            label="Tenant code"
            required
            error={errors.code}
            hint="Permanent short id, e.g. acme-india. It cannot be changed later."
          >
            <input
              value={values.code}
              maxLength={30}
              spellCheck={false}
              onChange={(e) => {
                setCodeEdited(true);
                set('code', e.target.value.toLowerCase());
              }}
            />
          </Field>
          <Field label="Legal name" error={errors.legalName}>
            <input
              value={values.legalName}
              maxLength={200}
              onChange={(e) => set('legalName', e.target.value)}
            />
          </Field>
          <div className="form__row">
            <Field label="Country" required error={errors.country} hint="Two-letter code">
              <input
                value={values.country}
                maxLength={2}
                onChange={(e) => set('country', e.target.value.toUpperCase())}
              />
            </Field>
            <Field
              label="Company domain"
              error={errors.companyDomain}
              hint="Optional, e.g. acme.in"
            >
              <input
                value={values.companyDomain}
                maxLength={253}
                spellCheck={false}
                onChange={(e) => set('companyDomain', e.target.value.toLowerCase().trim())}
              />
            </Field>
          </div>
        </fieldset>

        <fieldset disabled={submitting}>
          <legend>Plan</legend>
          <Field
            label="Plan"
            required
            error={errors.planCode ?? (plans.error ? plans.error.message : undefined)}
          >
            <select value={values.planCode} onChange={(e) => set('planCode', e.target.value)}>
              <option value="">{plans.isLoading ? 'Loading plans…' : 'Choose a plan'}</option>
              {publishedPlans.map((p) => (
                <option key={p.id} value={p.code}>
                  {p.name} — {formatMoney(p.price)}
                  {p.pricingModel === 'PER_EMPLOYEE' ? ' per employee' : ''} /{' '}
                  {p.billingPeriod === 'ANNUAL' ? 'year' : 'month'}
                  {p.trialDays ? ` (${p.trialDays}-day trial)` : ''}
                </option>
              ))}
            </select>
          </Field>
          {plans.error && (
            <button type="button" className="button button--ghost" onClick={plans.reload}>
              Reload plans
            </button>
          )}
        </fieldset>

        <fieldset disabled={submitting}>
          <legend>Primary admin</legend>
          <p className="muted small">
            This person gets an invitation to set a password and manage the organisation.
          </p>
          <div className="form__row">
            <Field label="Full name" required error={errors.adminName}>
              <input
                value={values.adminName}
                maxLength={200}
                autoComplete="off"
                onChange={(e) => set('adminName', e.target.value)}
              />
            </Field>
            <Field label="Work email" required error={errors.adminEmail}>
              <input
                type="email"
                value={values.adminEmail}
                maxLength={254}
                autoComplete="off"
                onChange={(e) => set('adminEmail', e.target.value)}
              />
            </Field>
          </div>
        </fieldset>

        <div className="form__actions">
          <button type="submit" className="button button--primary" disabled={submitting}>
            {submitting ? 'Registering…' : 'Register tenant'}
          </button>
          <button
            type="button"
            className="button button--ghost"
            onClick={reset}
            disabled={submitting || !dirty}
          >
            Clear
          </button>
          <Link className="button button--ghost" to="/platform/tenants">
            Cancel
          </Link>
        </div>
      </form>
    </>
  );
}
