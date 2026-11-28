import { useState, type FormEvent } from 'react';
import { ApiError } from '@/shared/api/client';
import { Dialog } from '@/shared/ui/Dialog';
import { Field, FormError } from '@/shared/ui/form';
import { serverFieldErrors } from '@/shared/ui/formErrors';
import { useToast } from '@/shared/ui/toast';
import { platformApi, type Tenant } from './api';

interface ActionProps {
  tenant: Tenant;
  onDone: (updated: Tenant) => void;
  onClose: () => void;
}

/** Suspend (users can no longer sign in) or reactivate, always with a reason for the audit trail. */
export function StatusChangeDialog({
  tenant,
  action,
  onDone,
  onClose,
}: ActionProps & { action: 'suspend' | 'reactivate' }) {
  const toast = useToast();
  const [reason, setReason] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const suspending = action === 'suspend';

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    const trimmed = reason.trim();
    if (trimmed.length < 5) {
      setError('Give a reason of at least 5 characters.');
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const { data } = suspending
        ? await platformApi.suspend(tenant.id, trimmed)
        : await platformApi.reactivate(tenant.id, trimmed);
      toast.success(suspending ? `${data.name} is suspended.` : `${data.name} is active again.`);
      onDone(data);
    } catch (err) {
      if (!(err instanceof ApiError)) throw err;
      setError(serverFieldErrors(err).reason ?? err.message);
      setBusy(false);
    }
  };

  return (
    <Dialog
      title={suspending ? `Suspend ${tenant.name}?` : `Reactivate ${tenant.name}?`}
      onClose={onClose}
      busy={busy}
    >
      <form onSubmit={submit} noValidate>
        <p className="muted">
          {suspending
            ? 'Users of this organisation will not be able to sign in until it is reactivated. Data is kept.'
            : 'Users can sign in again. The tenant returns to its trial if the trial is still running.'}
        </p>
        <Field
          label="Reason"
          required
          error={error ?? undefined}
          hint="Recorded in the status history."
        >
          <textarea
            rows={3}
            maxLength={500}
            value={reason}
            onChange={(e) => {
              setReason(e.target.value);
              setError(null);
            }}
          />
        </Field>
        <div className="form__actions">
          <button
            type="submit"
            className={`button ${suspending ? 'button--danger' : 'button--primary'}`}
            disabled={busy}
          >
            {busy ? 'Saving…' : suspending ? 'Suspend tenant' : 'Reactivate tenant'}
          </button>
          <button type="button" className="button button--ghost" onClick={onClose} disabled={busy}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}

/** Edit the display and legal name. The version guards against overwriting someone else's change. */
export function EditTenantDialog({ tenant, onDone, onClose }: ActionProps) {
  const toast = useToast();
  const [name, setName] = useState(tenant.name);
  const [legalName, setLegalName] = useState(tenant.legalName ?? '');
  const [errors, setErrors] = useState<Record<string, string | undefined>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const unchanged = name === tenant.name && legalName === (tenant.legalName ?? '');

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    if (busy) return;
    const next = { name: name.trim(), legalName: legalName.trim() };
    if (!next.name) {
      setErrors({ name: 'Enter the organisation name.' });
      return;
    }
    setBusy(true);
    setFormError(null);
    try {
      const { data } = await platformApi.updateTenant(tenant.id, {
        version: tenant.version,
        name: next.name,
        legalName: next.legalName || null,
      });
      toast.success('Tenant details saved.');
      onDone(data);
    } catch (err) {
      if (!(err instanceof ApiError)) throw err;
      if (err.kind === 'conflict') {
        setFormError(
          'Someone else changed this tenant meanwhile. Close this dialog to see the latest details.',
        );
      } else if (err.kind === 'validation') {
        setErrors(serverFieldErrors(err));
      } else {
        setFormError(err.message);
      }
      setBusy(false);
    }
  };

  return (
    <Dialog title="Edit tenant details" onClose={onClose} busy={busy}>
      <form onSubmit={submit} noValidate>
        {formError && <FormError>{formError}</FormError>}
        <Field label="Organisation name" required error={errors.name}>
          <input
            value={name}
            maxLength={200}
            onChange={(e) => {
              setName(e.target.value);
              setErrors({});
            }}
          />
        </Field>
        <Field label="Legal name" error={errors.legalName}>
          <input value={legalName} maxLength={200} onChange={(e) => setLegalName(e.target.value)} />
        </Field>
        <p className="muted small">The tenant code ({tenant.code}) never changes.</p>
        <div className="form__actions">
          <button type="submit" className="button button--primary" disabled={busy || unchanged}>
            {busy ? 'Saving…' : 'Save'}
          </button>
          <button type="button" className="button button--ghost" onClick={onClose} disabled={busy}>
            Cancel
          </button>
        </div>
      </form>
    </Dialog>
  );
}
