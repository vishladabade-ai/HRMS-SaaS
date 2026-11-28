import { theme } from 'antd';

/** The HRMS logo: a mark plus the product name. Decorative (the page title names the product). */
export function BrandMark({
  size = 'default',
  collapsed = false,
  inverted = false,
}: {
  size?: 'default' | 'large';
  collapsed?: boolean;
  inverted?: boolean;
}) {
  const { token } = theme.useToken();
  const box = size === 'large' ? 40 : 32;
  return (
    <span
      aria-hidden="true"
      style={{ display: 'inline-flex', alignItems: 'center', gap: 10, fontWeight: 700 }}
    >
      <span
        style={{
          display: 'grid',
          placeItems: 'center',
          width: box,
          height: box,
          borderRadius: 10,
          background: inverted
            ? 'rgba(255,255,255,0.16)'
            : `linear-gradient(135deg, ${token.colorPrimary}, #6d4fd8)`,
          color: '#fff',
          fontSize: size === 'large' ? 18 : 15,
          letterSpacing: '0.02em',
        }}
      >
        H
      </span>
      {!collapsed && (
        <span
          style={{
            fontSize: size === 'large' ? 22 : 18,
            letterSpacing: '0.04em',
            color: inverted ? '#fff' : token.colorText,
          }}
        >
          HRMS
        </span>
      )}
    </span>
  );
}
