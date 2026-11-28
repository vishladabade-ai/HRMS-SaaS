import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { RequirePermission } from '@/shared/auth/RequirePermission';
import { setSession } from '@/shared/auth/session';
import { fail, mockApi, ok, renderPage, renderRoutes } from '@/test/render';
import { PLATFORM_CLAIMS, signIn } from '@/test/tokens';
import { entitlements, history, plan, tenant, TENANT_ID, tenantSummary } from './fixtures';
import { PlansPage } from './PlansPage';
import { RegisterTenantPage } from './RegisterTenantPage';
import {
  suggestTenantCode,
  validateRegisterTenant,
  EMPTY_REGISTER_TENANT,
} from './registerTenantForm';
import { TenantDetailPage } from './TenantDetailPage';
import { TenantsPage } from './TenantsPage';

const ALL_PLATFORM_PERMS = [
  'platform.tenant.view',
  'platform.tenant.create',
  'platform.tenant.update',
  'platform.tenant.suspend',
  'platform.plan.configure',
];

function signInWith(perms: string[]) {
  signIn({ ...PLATFORM_CLAIMS, perms });
}

const PAGE = (total: number, page = 0, size = 20) => ({
  page,
  size,
  totalElements: total,
  totalPages: Math.ceil(total / size),
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  setSession(null);
});

describe('tenant list', () => {
  it('shows tenants and asks the server for page, sort and filters', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      'GET /api/v1/platform/tenants': () =>
        ok(
          [
            tenantSummary(),
            tenantSummary({ id: 'g', code: 'globex', name: 'Globex', status: 'SUSPENDED' }),
          ],
          PAGE(2),
        ),
    });
    renderPage(<TenantsPage />, '/platform/tenants');

    expect(await screen.findByRole('link', { name: 'Initech Ltd' })).toHaveAttribute(
      'href',
      `/platform/tenants/${TENANT_ID}`,
    );
    expect(within(screen.getByRole('table')).getByText('Suspended')).toBeInTheDocument();
    expect(screen.getByText('1–2 of 2')).toBeInTheDocument();
    const first = requests[0]?.url.searchParams;
    expect(first?.get('sort')).toBe('createdAt,desc');
    expect(first?.get('size')).toBe('20');
    expect(first?.has('filter')).toBe(false);

    fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'SUSPENDED' } });
    await waitFor(() =>
      expect(requests.at(-1)?.url.searchParams.get('filter')).toBe('status:eq:SUSPENDED'),
    );

    fireEvent.click(screen.getByRole('button', { name: /^Name/ }));
    await waitFor(() => expect(requests.at(-1)?.url.searchParams.get('sort')).toBe('name,asc'));
    expect(screen.getByRole('columnheader', { name: /Name/ })).toHaveAttribute(
      'aria-sort',
      'ascending',
    );
  });

  it('debounces search and sends it as q', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({ 'GET /api/v1/platform/tenants': () => ok([], PAGE(0)) });
    renderPage(<TenantsPage />, '/platform/tenants');
    await screen.findByText('No tenants yet.');

    vi.useFakeTimers();
    try {
      fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'ini' } });
      fireEvent.change(screen.getByRole('searchbox'), { target: { value: 'init' } });
      await act(async () => {
        vi.advanceTimersByTime(400);
      });
    } finally {
      vi.useRealTimers();
    }
    await waitFor(() => expect(requests.at(-1)?.url.searchParams.get('q')).toBe('init'));
    expect(requests.filter((r) => r.url.searchParams.get('q') === 'ini')).toHaveLength(0);
    expect(await screen.findByText('No tenants match these filters.')).toBeInTheDocument();
  });

  it('pages through results on the server', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      'GET /api/v1/platform/tenants': (r) =>
        ok([tenantSummary()], PAGE(45, Number(r.url.searchParams.get('page')))),
    });
    renderPage(<TenantsPage />, '/platform/tenants');
    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled();

    fireEvent.click(screen.getByRole('button', { name: 'Next' }));
    expect(await screen.findByText('Page 2 of 3')).toBeInTheDocument();
    expect(requests.at(-1)?.url.searchParams.get('page')).toBe('1');
  });

  it('shows an error with retry, and hides Register without permission', async () => {
    signInWith(['platform.tenant.view']);
    let calls = 0;
    mockApi({
      'GET /api/v1/platform/tenants': () => {
        calls += 1;
        return calls === 1 ? fail(503, 'INTERNAL_ERROR', 'down') : ok([tenantSummary()], PAGE(1));
      },
    });
    renderPage(<TenantsPage />, '/platform/tenants');

    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('Something went wrong on our side');
    expect(alert).toHaveTextContent('trace-1');
    fireEvent.click(within(alert).getByRole('button', { name: 'Try again' }));
    expect(await screen.findByRole('link', { name: 'Initech Ltd' })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Register tenant' })).not.toBeInTheDocument();
  });
});

describe('register tenant', () => {
  function fillValid() {
    fireEvent.change(screen.getByLabelText(/Organisation name/), {
      target: { value: 'Umbrella Corp' },
    });
    fireEvent.change(screen.getByLabelText(/^Plan/), { target: { value: 'STARTER' } });
    fireEvent.change(screen.getByLabelText(/Full name/), { target: { value: 'Alice Abernathy' } });
    fireEvent.change(screen.getByLabelText(/Work email/), {
      target: { value: 'alice@umbrella.in' },
    });
  }

  function renderForm() {
    return renderRoutes(
      [
        { path: '/platform/tenants/new', element: <RegisterTenantPage /> },
        { path: '/platform/tenants/:id', element: <p>Detail page</p> },
        { path: '/platform/tenants', element: <p>List page</p> },
      ],
      '/platform/tenants/new',
    );
  }

  it('suggests a code from the name and only offers published plans', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      'GET /api/v1/platform/plans': () =>
        ok([plan(), plan({ id: 'd', code: 'NEW', name: 'Draft plan', status: 'DRAFT' })]),
    });
    renderForm();
    await screen.findByRole('option', { name: /Starter/ });
    expect(screen.queryByRole('option', { name: /Draft plan/ })).not.toBeInTheDocument();

    fireEvent.change(screen.getByLabelText(/Organisation name/), {
      target: { value: 'Umbrella Corp' },
    });
    expect(screen.getByLabelText(/Tenant code/)).toHaveValue('umbrella-corp');
  });

  it('checks fields before sending', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({ 'GET /api/v1/platform/plans': () => ok([plan()]) });
    renderForm();
    await screen.findByRole('option', { name: /Starter/ });

    fireEvent.change(screen.getByLabelText(/Work email/), { target: { value: 'not-an-email' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register tenant' }));

    expect(screen.getByText('Enter the organisation name.')).toBeInTheDocument();
    expect(screen.getByText('Enter a valid email address.')).toBeInTheDocument();
    expect(screen.getByLabelText(/Organisation name/)).toHaveAttribute('aria-invalid', 'true');
    expect(requests.filter((r) => r.method === 'POST')).toHaveLength(0);
  });

  it('registers once, confirms and opens the new tenant', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      'GET /api/v1/platform/plans': () => ok([plan()]),
      'POST /api/v1/platform/tenants': () => ({
        status: 201,
        body: { data: tenant({ name: 'Umbrella Corp' }) },
      }),
    });
    const { router } = renderForm();
    await screen.findByRole('option', { name: /Starter/ });
    fillValid();

    const submit = screen.getByRole('button', { name: 'Register tenant' });
    fireEvent.click(submit);
    fireEvent.click(submit); // double click

    expect(await screen.findByText('Detail page')).toBeInTheDocument();
    expect(router.state.location.pathname).toBe(`/platform/tenants/${TENANT_ID}`);
    const posts = requests.filter((r) => r.method === 'POST');
    expect(posts).toHaveLength(1);
    expect(posts[0]?.body).toEqual({
      code: 'umbrella-corp',
      name: 'Umbrella Corp',
      country: 'IN',
      planCode: 'STARTER',
      primaryAdmin: { email: 'alice@umbrella.in', name: 'Alice Abernathy' },
    });
    expect(screen.getByRole('status')).toHaveTextContent('Umbrella Corp registered');
  });

  it('puts server errors on the right fields', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    let attempt = 0;
    mockApi({
      'GET /api/v1/platform/plans': () => ok([plan()]),
      'POST /api/v1/platform/tenants': () => {
        attempt += 1;
        return attempt === 1
          ? fail(409, 'TENANT_CODE_TAKEN', "Tenant code 'umbrella-corp' is already in use")
          : fail(400, 'VALIDATION_FAILED', 'Validation failed', [
              {
                field: 'primaryAdmin.email',
                code: 'Email',
                message: 'must be a well-formed email address',
              },
            ]);
      },
    });
    renderForm();
    await screen.findByRole('option', { name: /Starter/ });
    fillValid();

    fireEvent.click(screen.getByRole('button', { name: 'Register tenant' }));
    expect(
      await screen.findByText("Tenant code 'umbrella-corp' is already in use"),
    ).toBeInTheDocument();
    expect(screen.getByLabelText(/Tenant code/)).toHaveAttribute('aria-invalid', 'true');

    fireEvent.change(screen.getByLabelText(/Tenant code/), { target: { value: 'umbrella-in' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register tenant' }));
    expect(await screen.findByText('must be a well-formed email address')).toBeInTheDocument();
    expect(screen.getByLabelText(/Work email/)).toHaveAttribute('aria-invalid', 'true');
  });

  it('warns before leaving with unsaved changes', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({ 'GET /api/v1/platform/plans': () => ok([plan()]) });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const { router } = renderForm();
    await screen.findByRole('option', { name: /Starter/ });
    fireEvent.change(screen.getByLabelText(/Organisation name/), {
      target: { value: 'Half typed' },
    });

    fireEvent.click(screen.getByRole('link', { name: 'Cancel' }));

    await waitFor(() => expect(confirm).toHaveBeenCalled());
    expect(router.state.location.pathname).toBe('/platform/tenants/new');
    expect(screen.getByLabelText(/Organisation name/)).toHaveValue('Half typed');
  });

  it('mirrors the backend rules', () => {
    const errors = validateRegisterTenant({
      ...EMPTY_REGISTER_TENANT,
      name: 'Acme',
      code: '1acme',
      country: 'india',
      planCode: 'STARTER',
      adminName: 'A',
      adminEmail: 'a@acme.in',
      companyDomain: 'acme',
    });
    expect(Object.keys(errors).filter((k) => errors[k])).toEqual([
      'code',
      'country',
      'companyDomain',
    ]);
    expect(suggestTenantCode('  Café Délice & Co. ')).toBe('cafe-delice-co');
    expect(suggestTenantCode('123 Logistics')).toBe('logistics');
  });
});

describe('tenant detail', () => {
  function renderDetail() {
    return renderPage(
      <TenantDetailPage />,
      `/platform/tenants/${TENANT_ID}`,
      '/platform/tenants/:id',
    );
  }

  it('shows the organisation, subscription, entitlements and history', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () => ok(tenant()),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () => ok(entitlements()),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () => ok(history),
    });
    renderDetail();

    expect(await screen.findByRole('heading', { name: /Initech Ltd/ })).toBeInTheDocument();
    expect(screen.getByText('bill@initech.in')).toBeInTheDocument();
    expect(screen.getByText('STARTER v1')).toBeInTheDocument();
    expect(await screen.findByText('Modules (2)')).toBeInTheDocument();
    expect(screen.getByText('Core hr')).toBeInTheDocument();
    expect(await screen.findByText('Tenant registered on plan STARTER')).toBeInTheDocument();
  });

  it('suspends with a reason and refreshes', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    let status: 'ACTIVE' | 'SUSPENDED' = 'ACTIVE';
    const requests = mockApi({
      [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () => ok(tenant({ status })),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () =>
        ok(entitlements({ tenantStatus: status, loginAllowed: status === 'ACTIVE' })),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () => ok(history),
      [`POST /api/v1/platform/tenants/${TENANT_ID}/actions/suspend`]: () => {
        status = 'SUSPENDED';
        return ok(tenant({ status }));
      },
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: 'Suspend' }));

    const dialog = screen.getByRole('dialog', { name: 'Suspend Initech Ltd?' });
    expect(within(dialog).getByLabelText(/Reason/)).toHaveFocus();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Suspend tenant' }));
    expect(within(dialog).getByText('Give a reason of at least 5 characters.')).toBeInTheDocument();

    fireEvent.change(within(dialog).getByLabelText(/Reason/), {
      target: { value: 'Unpaid invoices' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Suspend tenant' }));

    expect(await screen.findByRole('button', { name: 'Reactivate' })).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(await screen.findByText('Blocked')).toBeInTheDocument();
    expect(requests.find((r) => r.method === 'POST')?.body).toEqual({ reason: 'Unpaid invoices' });
    expect(screen.getByRole('status')).toHaveTextContent('Initech Ltd is suspended.');
  });

  it('explains an edit conflict instead of overwriting', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () => ok(tenant({ version: 3 })),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () => ok(entitlements()),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () => ok(history),
      [`PATCH /api/v1/platform/tenants/${TENANT_ID}`]: () =>
        fail(409, 'VERSION_CONFLICT', 'The record was changed by someone else'),
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: 'Edit details' }));
    const dialog = screen.getByRole('dialog', { name: 'Edit tenant details' });
    fireEvent.change(within(dialog).getByLabelText(/Organisation name/), {
      target: { value: 'Initech' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent(
      'Someone else changed this tenant',
    );
    expect(requests.find((r) => r.method === 'PATCH')?.body).toEqual({
      version: 3,
      name: 'Initech',
      legalName: null,
    });
  });

  it('shows only the actions the user may take', async () => {
    signInWith(['platform.tenant.view']);
    mockApi({
      [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () => ok(tenant()),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () => ok(entitlements()),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () => ok(history),
    });
    renderDetail();
    await screen.findByRole('heading', { name: /Initech Ltd/ });
    expect(screen.queryByRole('button', { name: 'Suspend' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Edit details' })).not.toBeInTheDocument();
  });

  it('says clearly when a tenant does not exist', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () =>
        fail(404, 'NOT_FOUND', 'Tenant not found'),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () =>
        fail(404, 'NOT_FOUND', 'Tenant not found'),
      [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () =>
        fail(404, 'NOT_FOUND', 'Tenant not found'),
    });
    renderDetail();
    expect(await screen.findByRole('alert')).toHaveTextContent('Tenant not found');
    expect(screen.queryByRole('button', { name: 'Try again' })).not.toBeInTheDocument();
  });
});

describe('plans', () => {
  it('lists plans with price and limits, hiding retired versions by default', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      'GET /api/v1/platform/plans': () =>
        ok([
          plan(),
          plan({
            id: 'e',
            code: 'ENTERPRISE',
            name: 'Enterprise',
            limits: { maxEmployees: null, maxUsers: null, maxStorageGb: null },
          }),
          plan({ id: 'old', name: 'Starter', version: 0, status: 'RETIRED' }),
        ]),
    });
    renderPage(<PlansPage />, '/platform/plans');

    expect(await screen.findByRole('heading', { name: /Enterprise/ })).toBeInTheDocument();
    expect(screen.getAllByText('Unlimited')).toHaveLength(3);
    expect(screen.getAllByRole('article')).toHaveLength(2);
    fireEvent.click(screen.getByLabelText(/Show retired versions/));
    expect(screen.getAllByRole('article')).toHaveLength(3);
  });

  it('publishes a draft after confirmation', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    let status: 'DRAFT' | 'PUBLISHED' = 'DRAFT';
    mockApi({
      'GET /api/v1/platform/plans': () => ok([plan({ id: 'd', status })]),
      'POST /api/v1/platform/plans/d/actions/publish': () => {
        status = 'PUBLISHED';
        return ok(plan({ id: 'd', status }));
      },
    });
    vi.spyOn(window, 'confirm').mockReturnValue(true);
    renderPage(<PlansPage />, '/platform/plans');

    fireEvent.click(await screen.findByRole('button', { name: 'Publish' }));
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: 'Publish' })).not.toBeInTheDocument(),
    );
    expect(screen.getByText('Published')).toBeInTheDocument();
  });
});

describe('resend invitation', () => {
  function renderDetail() {
    return renderPage(
      <TenantDetailPage />,
      `/platform/tenants/${TENANT_ID}`,
      '/platform/tenants/:id',
    );
  }
  const detailHandlers = {
    [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () => ok(tenant()),
    [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () => ok(entitlements()),
    [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () => ok(history),
  };

  it('sends a new link to the primary admin', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      ...detailHandlers,
      'POST /api/v1/identity/invitations': () => ({
        status: 202,
        body: {
          data: { userId: 'u', email: 'bill@initech.in', expiresAt: '2026-12-01T10:00:00Z' },
        },
      }),
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: 'Resend invitation' }));

    expect(await screen.findByText(/New invitation sent to bill@initech.in/)).toBeInTheDocument();
    expect(requests.find((r) => r.method === 'POST')?.body).toEqual({ email: 'bill@initech.in' });
  });

  it('explains when the admin has already set a password', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      ...detailHandlers,
      'POST /api/v1/identity/invitations': () =>
        fail(409, 'USER_NOT_INVITED', 'This user has already accepted an invitation'),
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: 'Resend invitation' }));
    expect(
      await screen.findByText('Bill Lumbergh has already set a password and can sign in.'),
    ).toBeInTheDocument();
  });

  it('is hidden without platform.tenant.update', async () => {
    signInWith(['platform.tenant.view']);
    mockApi(detailHandlers);
    renderDetail();
    await screen.findByRole('heading', { name: /Initech Ltd/ });
    expect(screen.queryByRole('button', { name: 'Resend invitation' })).not.toBeInTheDocument();
  });
});

describe('permission guard', () => {
  it('shows "No access" instead of the page', () => {
    signInWith([]);
    renderPage(
      <RequirePermission anyOf={['platform.tenant.view']}>
        <p>Secret list</p>
      </RequirePermission>,
    );
    expect(screen.getByRole('heading', { name: 'No access' })).toBeInTheDocument();
    expect(screen.queryByText('Secret list')).not.toBeInTheDocument();
  });
});
