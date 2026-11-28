import { ClearOutlined, PlusOutlined, ReloadOutlined, SearchOutlined } from '@ant-design/icons';
import {
  Button,
  Card,
  Flex,
  Input,
  Select,
  Space,
  Table,
  Tooltip,
  Typography,
  theme,
  type TableColumnsType,
  type TablePaginationConfig,
} from 'antd';
import type { SorterResult } from 'antd/es/table/interface';
import { useEffect, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useAuth } from '@/shared/auth/useAuth';
import { useDebouncedValue } from '@/shared/hooks/useDebouncedValue';
import { formatDate, formatDateTime, humanize } from '@/shared/ui/format';
import { PageHeader } from '@/shared/ui/PageHeader';
import { EmptyState, ErrorState } from '@/shared/ui/states';
import { StatusBadge } from '@/shared/ui/StatusBadge';
import {
  PERMS,
  platformApi,
  TENANT_STATUSES,
  type TenantSort,
  type TenantStatus,
  type TenantSummary,
} from './api';
import { PAGE_SIZES, readTenantQuery } from './tenantListQuery';

export function TenantsPage() {
  const { hasPermission } = useAuth();
  const { token } = theme.useToken();
  const navigate = useNavigate();
  const [params, setParams] = useSearchParams();
  const query = readTenantQuery(params);
  const [search, setSearch] = useState(query.q ?? '');
  const debouncedSearch = useDebouncedValue(search.trim());
  const canCreate = hasPermission(PERMS.tenantCreate);

  const update = (changes: Record<string, string | number | undefined>, resetPage = true) => {
    const next = new URLSearchParams(params);
    for (const [k, v] of Object.entries(changes)) {
      if (v === undefined || v === '') next.delete(k);
      else next.set(k, String(v));
    }
    if (resetPage) next.delete('page');
    setParams(next, { replace: true });
  };

  // Apply the search once typing pauses (debounced, coding standards 12.5).
  useEffect(() => {
    if (debouncedSearch !== (query.q ?? '')) update({ q: debouncedSearch || undefined });
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [debouncedSearch]);

  const { data, meta, error, isLoading, isRefreshing, reload } = useApiQuery(
    JSON.stringify(query),
    (signal) => platformApi.listTenants(query, signal),
  );

  const order = (column: TenantSort) =>
    query.sort === column ? (query.direction === 'asc' ? 'ascend' : 'descend') : null;

  const columns: TableColumnsType<TenantSummary> = [
    {
      title: 'Organisation',
      dataIndex: 'name',
      key: 'name',
      sorter: true,
      sortOrder: order('name'),
      ellipsis: true,
      render: (_: unknown, t) => (
        <Link to={`/platform/tenants/${t.id}`} style={{ fontWeight: 600 }}>
          {t.name}
        </Link>
      ),
    },
    {
      title: 'Code',
      dataIndex: 'code',
      key: 'code',
      sorter: true,
      sortOrder: order('code'),
      width: 190,
      responsive: ['sm'],
      render: (code: string) => <Typography.Text code>{code}</Typography.Text>,
    },
    {
      title: 'Status',
      dataIndex: 'status',
      key: 'status',
      sorter: true,
      sortOrder: order('status'),
      width: 140,
      render: (status: string) => <StatusBadge status={status} />,
    },
    { title: 'Country', dataIndex: 'country', key: 'country', width: 100, responsive: ['md'] },
    {
      title: 'Source',
      dataIndex: 'signupSource',
      key: 'signupSource',
      width: 120,
      responsive: ['lg'],
      render: (s: string) => humanize(s),
    },
    {
      title: 'Created',
      dataIndex: 'createdAt',
      key: 'createdAt',
      sorter: true,
      sortOrder: order('createdAt'),
      width: 150,
      responsive: ['md'],
      render: (iso: string) => (
        <Tooltip title={formatDateTime(iso)}>
          <span className="tabular">{formatDate(iso)}</span>
        </Tooltip>
      ),
    },
  ];

  const onTableChange = (
    pagination: TablePaginationConfig,
    _filters: unknown,
    sorter: SorterResult<TenantSummary> | SorterResult<TenantSummary>[],
  ) => {
    const s = Array.isArray(sorter) ? sorter[0] : sorter;
    const sortField = s?.order ? (s.columnKey as TenantSort) : undefined;
    const direction = s?.order === 'ascend' ? 'asc' : 'desc';
    const size = pagination.pageSize ?? query.size;
    const sortChanged =
      (sortField ?? 'createdAt') !== query.sort ||
      (sortField ? direction : 'desc') !== query.direction;
    // A new sort or page size starts again at page 1.
    const page = size !== query.size || sortChanged ? 1 : (pagination.current ?? 1);
    update(
      {
        page: page > 1 ? page : undefined,
        size: size === 20 ? undefined : size,
        sort: sortField,
        dir: sortField ? direction : undefined,
      },
      false,
    );
  };

  const filtered = Boolean(query.q || query.status);
  const clearFilters = () => {
    setSearch('');
    update({ q: undefined, status: undefined });
  };
  const total = meta?.totalElements ?? 0;

  return (
    <>
      <PageHeader
        title="Tenants"
        subtitle="Organisations using HRMS, their plans and their status."
        breadcrumb={[{ label: 'Platform' }, { label: 'Tenants' }]}
        extra={
          canCreate && (
            <Button
              type="primary"
              icon={<PlusOutlined />}
              onClick={() => navigate('/platform/tenants/new')}
            >
              Register tenant
            </Button>
          )
        }
      />

      <Card styles={{ body: { padding: 0 } }}>
        <Flex
          gap={12}
          wrap
          align="center"
          role="search"
          style={{ padding: 16, borderBottom: `1px solid ${token.colorBorderSecondary}` }}
        >
          <Input
            allowClear
            prefix={<SearchOutlined style={{ color: token.colorTextTertiary }} />}
            placeholder="Search by name or code"
            aria-label="Search tenants"
            value={search}
            maxLength={100}
            onChange={(e) => setSearch(e.target.value)}
            style={{ width: 300, maxWidth: '100%' }}
          />
          <Select
            allowClear
            aria-label="Status"
            placeholder="All statuses"
            value={query.status}
            onChange={(v?: TenantStatus) => update({ status: v })}
            options={TENANT_STATUSES.map((s) => ({ value: s, label: humanize(s) }))}
            style={{ width: 180 }}
          />
          {filtered && (
            <Button icon={<ClearOutlined />} onClick={clearFilters}>
              Clear filters
            </Button>
          )}
          <div style={{ flex: 1 }} />
          <Space size={12}>
            {meta && (
              <Typography.Text type="secondary" className="tabular" aria-live="polite">
                {total.toLocaleString()} {total === 1 ? 'tenant' : 'tenants'}
              </Typography.Text>
            )}
            <Tooltip title="Refresh">
              <Button
                aria-label="Refresh"
                icon={<ReloadOutlined />}
                onClick={reload}
                loading={isRefreshing}
              />
            </Tooltip>
          </Space>
        </Flex>

        {error && !data ? (
          <ErrorState error={error} onRetry={reload} />
        ) : (
          <>
            {error && <ErrorState error={error} onRetry={reload} compact />}
            <Table<TenantSummary>
              rowKey="id"
              columns={columns}
              dataSource={(data ?? []).slice(0, query.size)}
              loading={isLoading || isRefreshing}
              onChange={onTableChange}
              showSorterTooltip={{ target: 'sorter-icon' }}
              scroll={{ x: 'max-content' }}
              onRow={(t) => ({
                onClick: (e) => {
                  if ((e.target as HTMLElement).closest('a,button')) return;
                  navigate(`/platform/tenants/${t.id}`);
                },
                style: { cursor: 'pointer' },
              })}
              locale={{
                emptyText: isLoading ? (
                  <div style={{ height: 160 }} />
                ) : (
                  <EmptyState
                    title={filtered ? 'No tenants match these filters.' : 'No tenants yet.'}
                  >
                    {filtered ? (
                      <Button onClick={clearFilters}>Clear filters</Button>
                    ) : (
                      canCreate && (
                        <Button type="primary" onClick={() => navigate('/platform/tenants/new')}>
                          Register the first tenant
                        </Button>
                      )
                    )}
                  </EmptyState>
                ),
              }}
              pagination={{
                current: query.page + 1,
                pageSize: query.size,
                total,
                showSizeChanger: true,
                pageSizeOptions: PAGE_SIZES,
                showQuickJumper: (meta?.totalPages ?? 0) > 5,
                showTotal: (all, [from, to]) =>
                  `${from.toLocaleString()}–${to.toLocaleString()} of ${all.toLocaleString()} tenants`,
                locale: { items_per_page: '/ page' },
                placement: ['bottomEnd'],
                style: { padding: '0 16px' },
              }}
            />
          </>
        )}
      </Card>
    </>
  );
}
