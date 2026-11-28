import { App as AntApp, ConfigProvider } from 'antd';
import enGB from 'antd/locale/en_GB';
import type { ReactNode } from 'react';
import { AuthProvider } from '@/shared/auth/AuthProvider';
import { ToastProvider } from '@/shared/ui/ToastProvider';
import { hrmsTheme, usePrefersDark } from './theme';

/** Theme, locale, notifications and auth: everything a page needs, for the app and for tests. */
export function Providers({ children }: { children: ReactNode }) {
  const dark = usePrefersDark();
  return (
    <ConfigProvider theme={hrmsTheme(dark)} locale={enGB}>
      <AntApp>
        <AuthProvider>
          <ToastProvider>{children}</ToastProvider>
        </AuthProvider>
      </AntApp>
    </ConfigProvider>
  );
}
