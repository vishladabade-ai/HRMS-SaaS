import { MailOutlined } from '@ant-design/icons';
import { Button, Popconfirm } from 'antd';
import { useState } from 'react';
import { ApiError } from '@/shared/api/client';
import { formatDateTime } from '@/shared/ui/format';
import { useToast } from '@/shared/ui/toast';
import { platformApi } from './api';

/** Sends the primary admin a fresh set-password link; earlier links stop working. */
export function ResendInvitationButton({ email, name }: { email: string; name: string }) {
  const toast = useToast();
  const [sending, setSending] = useState(false);

  const resend = async () => {
    if (sending) return;
    setSending(true);
    try {
      const { data } = await platformApi.resendInvitation(email);
      toast.success(
        `New invitation sent to ${data.email}. It works until ${formatDateTime(data.expiresAt)}.`,
      );
    } catch (err) {
      if (err instanceof ApiError && err.code === 'USER_NOT_INVITED') {
        toast.error(`${name} has already set a password and can sign in.`);
      } else if (err instanceof ApiError && err.kind === 'notFound') {
        toast.error(`No user account exists for ${email} yet.`);
      } else {
        toast.error(err instanceof ApiError ? err.message : 'Could not send the invitation.');
      }
    } finally {
      setSending(false);
    }
  };

  return (
    <Popconfirm
      title="Send a new invitation?"
      description={`${email} gets a new link. Earlier links stop working.`}
      okText="Send"
      onConfirm={() => void resend()}
    >
      <Button size="small" icon={<MailOutlined />} loading={sending}>
        Resend invitation
      </Button>
    </Popconfirm>
  );
}
