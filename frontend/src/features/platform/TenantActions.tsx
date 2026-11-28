import { Alert, Form, Input, Modal, Typography } from 'antd';
import { useState } from 'react';
import { ApiError } from '@/shared/api/client';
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
  const [form] = Form.useForm<{ reason: string }>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const suspending = action === 'suspend';

  const submit = async () => {
    if (busy) return;
    let reason: string;
    try {
      reason = (await form.validateFields()).reason.trim();
    } catch {
      return; // field errors are shown by the form
    }
    setBusy(true);
    setError(null);
    try {
      const { data } = suspending
        ? await platformApi.suspend(tenant.id, reason)
        : await platformApi.reactivate(tenant.id, reason);
      toast.success(suspending ? `${data.name} is suspended.` : `${data.name} is active again.`);
      onDone(data);
    } catch (err) {
      if (!(err instanceof ApiError)) throw err;
      const fieldError = serverFieldErrors(err).reason;
      if (fieldError) form.setFields([{ name: 'reason', errors: [fieldError] }]);
      else setError(err.message);
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      title={suspending ? `Suspend ${tenant.name}?` : `Reactivate ${tenant.name}?`}
      okText={suspending ? 'Suspend tenant' : 'Reactivate tenant'}
      okButtonProps={{ danger: suspending, loading: busy }}
      cancelButtonProps={{ disabled: busy }}
      onOk={() => void submit()}
      onCancel={() => !busy && onClose()}
      closable={!busy}
      mask={{ closable: !busy }}
      destroyOnHidden
    >
      <Alert
        type={suspending ? 'warning' : 'info'}
        showIcon
        style={{ marginBottom: 16 }}
        title={
          suspending
            ? 'Users of this organisation will not be able to sign in until it is reactivated. Data is kept.'
            : 'Users can sign in again. The tenant returns to its trial if the trial is still running.'
        }
      />
      {error && (
        <Alert type="error" showIcon title={error} style={{ marginBottom: 16 }} role="alert" />
      )}
      <Form form={form} layout="vertical" requiredMark noValidate onFinish={() => void submit()}>
        <Form.Item
          label="Reason"
          name="reason"
          extra="Recorded in the status history."
          rules={[
            {
              validator: (_, value?: string) =>
                (value ?? '').trim().length >= 5
                  ? Promise.resolve()
                  : Promise.reject(new Error('Give a reason of at least 5 characters.')),
            },
          ]}
          required
        >
          <Input.TextArea rows={3} maxLength={500} showCount autoFocus />
        </Form.Item>
      </Form>
    </Modal>
  );
}

/** Edit the display and legal name. The version guards against overwriting someone else's change. */
export function EditTenantDialog({ tenant, onDone, onClose }: ActionProps) {
  const toast = useToast();
  const [form] = Form.useForm<{ name: string; legalName: string }>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [unchanged, setUnchanged] = useState(true);

  const submit = async () => {
    if (busy) return;
    let values: { name: string; legalName: string };
    try {
      values = await form.validateFields();
    } catch {
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const { data } = await platformApi.updateTenant(tenant.id, {
        version: tenant.version,
        name: values.name.trim(),
        legalName: values.legalName?.trim() || null,
      });
      toast.success('Tenant details saved.');
      onDone(data);
    } catch (err) {
      if (!(err instanceof ApiError)) throw err;
      if (err.kind === 'conflict') {
        setError(
          'Someone else changed this tenant meanwhile. Close this dialog to see the latest details.',
        );
      } else if (err.kind === 'validation') {
        form.setFields(
          Object.entries(serverFieldErrors(err)).map(([name, message]) => ({
            name: name as 'name' | 'legalName',
            errors: [message ?? 'Invalid value'],
          })),
        );
      } else {
        setError(err.message);
      }
      setBusy(false);
    }
  };

  return (
    <Modal
      open
      title="Edit tenant details"
      okText="Save"
      okButtonProps={{ loading: busy, disabled: unchanged }}
      cancelButtonProps={{ disabled: busy }}
      onOk={() => void submit()}
      onCancel={() => !busy && onClose()}
      closable={!busy}
      mask={{ closable: !busy }}
      destroyOnHidden
    >
      {error && (
        <Alert type="error" showIcon title={error} style={{ marginBottom: 16 }} role="alert" />
      )}
      <Form
        form={form}
        noValidate
        layout="vertical"
        requiredMark
        initialValues={{ name: tenant.name, legalName: tenant.legalName ?? '' }}
        onValuesChange={(_, all) =>
          setUnchanged(
            all.name === tenant.name && (all.legalName ?? '') === (tenant.legalName ?? ''),
          )
        }
        onFinish={() => void submit()}
      >
        <Form.Item
          label="Organisation name"
          name="name"
          required
          rules={[
            {
              validator: (_, v?: string) =>
                (v ?? '').trim()
                  ? Promise.resolve()
                  : Promise.reject(new Error('Enter the organisation name.')),
            },
          ]}
        >
          <Input maxLength={200} autoFocus />
        </Form.Item>
        <Form.Item label="Legal name" name="legalName">
          <Input maxLength={200} />
        </Form.Item>
      </Form>
      <Typography.Text type="secondary">
        The tenant code <Typography.Text code>{tenant.code}</Typography.Text> never changes.
      </Typography.Text>
    </Modal>
  );
}
