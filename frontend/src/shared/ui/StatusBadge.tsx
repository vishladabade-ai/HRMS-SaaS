import {
  CheckCircleOutlined,
  ClockCircleOutlined,
  CloseCircleOutlined,
  EditOutlined,
  ExclamationCircleOutlined,
  MinusCircleOutlined,
  StopOutlined,
} from '@ant-design/icons';
import { Tag } from 'antd';
import type { ReactNode } from 'react';
import { humanize } from './format';

const STYLES: Record<string, { color: string; icon: ReactNode }> = {
  ACTIVE: { color: 'success', icon: <CheckCircleOutlined /> },
  PUBLISHED: { color: 'success', icon: <CheckCircleOutlined /> },
  TRIAL: { color: 'processing', icon: <ClockCircleOutlined /> },
  TRIALING: { color: 'processing', icon: <ClockCircleOutlined /> },
  GRACE: { color: 'warning', icon: <ExclamationCircleOutlined /> },
  READ_ONLY: { color: 'warning', icon: <ExclamationCircleOutlined /> },
  SUSPENDED: { color: 'error', icon: <StopOutlined /> },
  CLOSED: { color: 'default', icon: <CloseCircleOutlined /> },
  DRAFT: { color: 'default', icon: <EditOutlined /> },
  RETIRED: { color: 'default', icon: <MinusCircleOutlined /> },
};

/** Status as a tag with text and icon (never colour alone). */
export function StatusBadge({ status }: { status: string }) {
  const style = STYLES[status] ?? { color: 'default', icon: null };
  return (
    <Tag color={style.color} icon={style.icon} style={{ marginInlineEnd: 0 }}>
      {humanize(status)}
    </Tag>
  );
}
