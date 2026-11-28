import { cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { RequirePermission } from '@/shared/auth/RequirePermission';
import { setSession } from '@/shared/auth/session';
import { fail, mockApi, ok, renderPage, renderRoutes } from '@/test/render';
import { desktopScreen, phoneScreen } from '@/test/screen';
import { PLATFORM_CLAIMS, signIn } from '@/test/tokens';
import { entitlements, history, plan, tenant, TENANT_ID, tenantSummary } from './fixtures';
import { PlansPage } from './PlansPage';
import { RegisterTenantPage } from './RegisterTenantPage';
import {
  EMPTY_REGISTER_TENANT,
  suggestTenantCode,
  validateRegisterTenant,
} from './registerTenantForm';
import { readTenantQuery } from './tenantListQuery';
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

/** Opens an antd Select by its accessible name and picks an option. */
async function choose(label: string, option: string) {
  fireEvent.mouseDown(screen.getByRole('combobox', { name: label }));
  const item = await waitFor(() => {
    const el = document.querySelector<HTMLElement>(`.ant-select-item-option[title="${option}"]`);
    if (!el) throw new Error(`option ${option} not shown`);
    return el;
  });
  fireEvent.click(item);
}

const fieldError = (name: string) =>
  document
    .querySelector(`#${name}`)
    ?.closest('.ant-form-item')
    ?.querySelector('.ant-form-item-explain-error')?.textContent;

beforeEach(() => desktopScreen());
afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  setSession(null);
  phoneScreen();
});

describe('tenant list', () => {
  it('shows tenants with their status and links to each one', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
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
    expect(screen.getByText('1–2 of 2 tenants')).toBeInTheDocument();
  });

  it('asks the server for the page, page size, sort and status', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      'GET /api/v1/platform/tenants': (r) => {
        const page = Number(r.url.searchParams.get('page'));
        const size = Number(r.url.searchParams.get('size'));
        return ok([tenantSummary({ id: `t${page}` })], PAGE(137, page, size));
      },
    });
    const { router } = renderPage(<TenantsPage />, '/platform/tenants');
    await screen.findByText('1–20 of 137 tenants');
    expect(requests[0]?.url.searchParams.get('sort')).toBe('createdAt,desc');

    fireEvent.click(within(screen.getByTitle('3')).getByText('3')); // the handler is on the inner link
    await screen.findByText('41–60 of 137 tenants');
    expect(requests.at(-1)?.url.searchParams.get('page')).toBe('2');
    expect(router.state.location.search).toContain('page=3');

    fireEvent.click(document.querySelector('.ant-pagination-next button') as HTMLElement);
    await screen.findByText('61–80 of 137 tenants');

    fireEvent.click(screen.getByRole('columnheader', { name: /Organisation/ }));
    await waitFor(() => expect(requests.at(-1)?.url.searchParams.get('sort')).toBe('name,asc'));
    expect(requests.at(-1)?.url.searchParams.get('page')).toBe('0'); // new sort starts at page 1

    await choose('Status', 'Suspended');
    await waitFor(() =>
      expect(requests.at(-1)?.url.searchParams.get('filter')).toBe('status:eq:SUSPENDED'),
    );
  });

  it('debounces search and sends it as q', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({ 'GET /api/v1/platform/tenants': () => ok([], PAGE(0)) });
    renderPage(<TenantsPage />, '/platform/tenants');
    await screen.findByText('No tenants yet.');

    const box = screen.getByRole('textbox', { name: 'Search tenants' });
    fireEvent.change(box, { target: { value: 'ini' } });
    fireEvent.change(box, { target: { value: 'init' } });

    await waitFor(() => expect(requests.at(-1)?.url.searchParams.get('q')).toBe('init'));
    expect(requests.filter((r) => r.url.searchParams.get('q') === 'ini')).toHaveLength(0);
    expect(await screen.findByText('No tenants match these filters.')).toBeInTheDocument();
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
    expect(alert).toHaveTextContent('Something went wrong');
    expect(alert).toHaveTextContent('Reference: trace-1');
    fireEvent.click(within(alert).getByRole('button', { name: /Try again/ }));
    expect(await screen.findByRole('link', { name: 'Initech Ltd' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Register tenant/ })).not.toBeInTheDocument();
  });

  it('reads list state from the URL safely', () => {
    const q = readTenantQuery(new URLSearchParams('page=3&size=50&sort=name&dir=asc&status=TRIAL'));
    expect(q).toMatchObject({ page: 2, size: 50, sort: 'name', direction: 'asc', status: 'TRIAL' });
    const bad = readTenantQuery(new URLSearchParams('page=-4&size=7&sort=password&status=HACKED'));
    expect(bad).toMatchObject({ page: 0, size: 20, sort: 'createdAt', direction: 'desc' });
    expect(bad.status).toBeUndefined();
  });
});

describe('register tenant', () => {
  async function fillValid() {
    fireEvent.change(screen.getByLabelText('Organisation name'), {
      target: { value: 'Umbrella Corp' },
    });
    fireEvent.click(screen.getByRole('radio', { name: /Starter/ }));
    fireEvent.change(screen.getByLabelText('Full name'), { target: { value: 'Alice Abernathy' } });
    fireEvent.change(screen.getByLabelText('Work email'), {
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

  it('suggests a code from the name and offers published plans, smallest first', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      'GET /api/v1/platform/plans': () =>
        ok([
          plan({
            id: 'e',
            code: 'ENTERPRISE',
            name: 'Enterprise',
            entitledModules: ['A', 'B', 'C', 'D'],
          }),
          plan(),
          plan({ id: 'd', code: 'NEW', name: 'Draft plan', status: 'DRAFT' }),
        ]),
    });
    renderForm();
    const radios = await screen.findAllByRole('radio');
    expect(radios.map((r) => r.getAttribute('aria-label')?.split(',')[0])).toEqual([
      'Starter',
      'Enterprise',
    ]);

    fireEvent.change(screen.getByLabelText('Organisation name'), {
      target: { value: 'Umbrella Corp' },
    });
    expect(screen.getByLabelText('Tenant code')).toHaveValue('umbrella-corp');
  });

  it('checks fields before sending', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({ 'GET /api/v1/platform/plans': () => ok([plan()]) });
    renderForm();
    await screen.findAllByRole('radio');

    // An invalid type=email value must not let the browser silently block the submit (noValidate).
    fireEvent.change(screen.getByLabelText('Work email'), { target: { value: 'not-an-email' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register tenant' }));

    await waitFor(() => expect(fieldError('name')).toBe('Enter the organisation name.'));
    expect(fieldError('adminEmail')).toBe('Enter a valid email address.');
    expect(fieldError('planCode')).toBe('Choose a plan.');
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
    await screen.findAllByRole('radio');
    await fillValid();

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
    expect(await screen.findByText(/Umbrella Corp registered/)).toBeInTheDocument();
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
    await screen.findAllByRole('radio');
    await fillValid();

    fireEvent.click(screen.getByRole('button', { name: 'Register tenant' }));
    await waitFor(() =>
      expect(fieldError('code')).toBe("Tenant code 'umbrella-corp' is already in use"),
    );

    fireEvent.change(screen.getByLabelText('Tenant code'), { target: { value: 'umbrella-in' } });
    fireEvent.click(screen.getByRole('button', { name: 'Register tenant' }));
    await waitFor(() =>
      expect(fieldError('adminEmail')).toBe('must be a well-formed email address'),
    );
  });

  it('warns before leaving with unsaved changes, but not after Clear', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({ 'GET /api/v1/platform/plans': () => ok([plan()]) });
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false);
    const { router } = renderForm();
    await screen.findAllByRole('radio');
    fireEvent.change(screen.getByLabelText('Organisation name'), {
      target: { value: 'Half typed' },
    });
    // The form has registered the change once Clear is enabled.
    await waitFor(() => expect(screen.getByRole('button', { name: 'Clear' })).toBeEnabled());

    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    await waitFor(() => expect(confirm).toHaveBeenCalledTimes(1));
    expect(router.state.location.pathname).toBe('/platform/tenants/new');
    expect(screen.getByLabelText('Organisation name')).toHaveValue('Half typed');

    fireEvent.click(screen.getByRole('button', { name: 'Clear' }));
    await waitFor(() => expect(screen.getByLabelText('Organisation name')).toHaveValue(''));
    fireEvent.click(screen.getByRole('button', { name: 'Cancel' }));
    expect(await screen.findByText('List page')).toBeInTheDocument();
    expect(confirm).toHaveBeenCalledTimes(1);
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
  const detail = (over: Parameters<typeof tenant>[0] = {}) => ({
    [`GET /api/v1/platform/tenants/${TENANT_ID}`]: () => ok(tenant(over)),
    [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: () => ok(entitlements()),
    [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: () => ok(history),
  });

  it('shows the organisation, subscription, entitlements and history', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi(detail());
    renderDetail();

    expect(await screen.findByRole('heading', { name: 'Initech Ltd' })).toBeInTheDocument();
    expect(screen.getByText('bill@initech.in')).toBeInTheDocument();
    expect(screen.getByText('STARTER')).toBeInTheDocument();
    expect(await screen.findByText('Core HR')).toBeInTheDocument();
    expect(screen.getByText('Sign-in allowed')).toBeInTheDocument();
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
    fireEvent.click(await screen.findByRole('button', { name: /Suspend/ }));

    const dialog = await screen.findByRole('dialog');
    expect(dialog).toHaveTextContent('Suspend Initech Ltd?');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Suspend tenant' }));
    expect(
      await within(dialog).findByText('Give a reason of at least 5 characters.'),
    ).toBeInTheDocument();

    fireEvent.change(within(dialog).getByLabelText('Reason'), {
      target: { value: 'Unpaid invoices' },
    });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Suspend tenant' }));

    expect(await screen.findByRole('button', { name: /Reactivate/ })).toBeInTheDocument();
    expect(await screen.findByText('Sign-in blocked')).toBeInTheDocument();
    expect(requests.find((r) => r.method === 'POST')?.body).toEqual({ reason: 'Unpaid invoices' });
    expect(await screen.findByText('Initech Ltd is suspended.')).toBeInTheDocument();
  });

  it('explains an edit conflict instead of overwriting', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      ...detail({ version: 3 }),
      [`PATCH /api/v1/platform/tenants/${TENANT_ID}`]: () =>
        fail(409, 'VERSION_CONFLICT', 'The record was changed by someone else'),
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: /Edit details/ }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByRole('button', { name: 'Save' })).toBeDisabled();
    fireEvent.change(within(dialog).getByLabelText('Organisation name'), {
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
    mockApi(detail());
    renderDetail();
    await screen.findByRole('heading', { name: 'Initech Ltd' });
    expect(screen.queryByRole('button', { name: /Suspend/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Edit details/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /Resend invitation/ })).not.toBeInTheDocument();
  });

  it('says clearly when a tenant does not exist', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const missing = () => fail(404, 'NOT_FOUND', 'Tenant not found');
    mockApi({
      [`GET /api/v1/platform/tenants/${TENANT_ID}`]: missing,
      [`GET /api/v1/platform/tenants/${TENANT_ID}/entitlements`]: missing,
      [`GET /api/v1/platform/tenants/${TENANT_ID}/status-history`]: missing,
    });
    renderDetail();
    expect(await screen.findByRole('alert')).toHaveTextContent('Tenant not found');
    expect(screen.queryByRole('button', { name: /Try again/ })).not.toBeInTheDocument();
  });

  it('resends the invitation after confirmation', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    const requests = mockApi({
      ...detail(),
      'POST /api/v1/identity/invitations': () => ({
        status: 202,
        body: {
          data: { userId: 'u', email: 'bill@initech.in', expiresAt: '2026-12-01T10:00:00Z' },
        },
      }),
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: /Resend invitation/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'Send' }));

    expect(await screen.findByText(/New invitation sent to bill@initech.in/)).toBeInTheDocument();
    expect(requests.find((r) => r.method === 'POST')?.body).toEqual({ email: 'bill@initech.in' });
  });

  it('explains when the admin has already set a password', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      ...detail(),
      'POST /api/v1/identity/invitations': () =>
        fail(409, 'USER_NOT_INVITED', 'This user has already accepted an invitation'),
    });
    renderDetail();
    fireEvent.click(await screen.findByRole('button', { name: /Resend invitation/ }));
    fireEvent.click(await screen.findByRole('button', { name: 'Send' }));
    expect(
      await screen.findByText('Bill Lumbergh has already set a password and can sign in.'),
    ).toBeInTheDocument();
  });
});

describe('plans', () => {
  it('lists plans smallest tier first, hiding retired versions by default', async () => {
    signInWith(ALL_PLATFORM_PERMS);
    mockApi({
      'GET /api/v1/platform/plans': () =>
        ok([
          plan({
            id: 'e',
            code: 'ENTERPRISE',
            name: 'Enterprise',
            entitledModules: ['A', 'B', 'C', 'D'],
            limits: { maxEmployees: null, maxUsers: null, maxStorageGb: null },
          }),
          plan(),
          plan({ id: 'old', name: 'Starter', version: 0, status: 'RETIRED' }),
        ]),
    });
    renderPage(<PlansPage />, '/platform/plans');

    await screen.findByRole('heading', { name: /Enterprise/ });
    const titles = screen
      .getAllByRole('article')
      .map((a) => within(a).getByRole('heading').textContent);
    expect(titles).toEqual(['Starter v1', 'Enterprise v1']);
    expect(screen.getAllByText('Unlimited')).toHaveLength(3);

    fireEvent.click(screen.getByRole('switch', { name: /Show retired versions/ }));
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
    renderPage(<PlansPage />, '/platform/plans');

    fireEvent.click(await screen.findByRole('button', { name: /Publish/ }));
    const popup = await screen.findByRole('tooltip');
    fireEvent.click(within(popup).getByRole('button', { name: 'Publish' }));
    await waitFor(() =>
      expect(screen.queryByRole('button', { name: /Publish/ })).not.toBeInTheDocument(),
    );
    expect(await screen.findByText('Starter v1 is published.')).toBeInTheDocument();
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
    expect(screen.getByText('No access')).toBeInTheDocument();
    expect(screen.queryByText('Secret list')).not.toBeInTheDocument();
  });
});
