import { CheckCircleFilled, InfoCircleOutlined } from '@ant-design/icons';
import {
  Alert,
  Button,
  Card,
  Col,
  Empty,
  Flex,
  Form,
  Input,
  Radio,
  Row,
  Skeleton,
  Space,
  Tag,
  Typography,
  theme,
} from 'antd';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ApiError } from '@/shared/api/client';
import { useApiQuery } from '@/shared/api/useApiQuery';
import { useUnsavedChangesWarning } from '@/shared/hooks/useUnsavedChangesWarning';
import { formatLimit, formatMoney } from '@/shared/ui/format';
import { serverFieldErrors } from '@/shared/ui/formErrors';
import { PageHeader } from '@/shared/ui/PageHeader';
import { ErrorState } from '@/shared/ui/states';
import { useToast } from '@/shared/ui/toast';
import { byTier, platformApi, type Plan } from './api';
import {
  CODE_FIELDS,
  EMPTY_REGISTER_TENANT,
  SERVER_FIELDS,
  suggestTenantCode,
  toRegisterTenantInput,
  validateRegisterTenant,
  type RegisterTenantValues,
} from './registerTenantForm';

type Field = keyof RegisterTenantValues;

/** Every field uses the same rules as the backend request, from one module. */
function rule(field: Field) {
  return ({ getFieldsValue }: { getFieldsValue: () => RegisterTenantValues }) => ({
    validator: () => {
      const message = validateRegisterTenant({ ...EMPTY_REGISTER_TENANT, ...getFieldsValue() })[
        field
      ];
      return message ? Promise.reject(new Error(message)) : Promise.resolve();
    },
  });
}

function priceText(p: Plan): string {
  const per = p.pricingModel === 'PER_EMPLOYEE' ? ' / employee' : '';
  return `${formatMoney(p.price)}${per} / ${p.billingPeriod === 'ANNUAL' ? 'year' : 'month'}`;
}

function PlanOption({ plan, selected }: { plan: Plan; selected: boolean }) {
  const { token } = theme.useToken();
  return (
    <Card
      size="small"
      style={{
        height: '100%',
        borderColor: selected ? token.colorPrimary : undefined,
        boxShadow: selected ? `0 0 0 1px ${token.colorPrimary}` : undefined,
      }}
      styles={{ body: { padding: 16 } }}
    >
      <Flex justify="space-between" align="flex-start" gap={8}>
        <Typography.Text strong style={{ fontSize: 15 }}>
          {plan.name}
        </Typography.Text>
        {selected ? (
          <CheckCircleFilled style={{ color: token.colorPrimary, fontSize: 18 }} />
        ) : (
          plan.trialDays && <Tag color="processing">{plan.trialDays}-day trial</Tag>
        )}
      </Flex>
      <Typography.Text style={{ display: 'block', margin: '6px 0', fontWeight: 600 }}>
        {priceText(plan)}
      </Typography.Text>
      <Typography.Text type="secondary" style={{ fontSize: 12 }}>
        {formatLimit(plan.limits.maxEmployees)} employees · {plan.entitledModules.length} modules
      </Typography.Text>
    </Card>
  );
}

export function RegisterTenantPage() {
  const navigate = useNavigate();
  const toast = useToast();
  const [form] = Form.useForm<RegisterTenantValues>();
  const [codeEdited, setCodeEdited] = useState(false);
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  // Unsaved = the current values differ from the empty form (so Clear makes it clean again).
  const allValues = Form.useWatch([], form) as Partial<RegisterTenantValues> | undefined;
  const dirty = (Object.keys(EMPTY_REGISTER_TENANT) as Field[]).some(
    (k) => (allValues?.[k] ?? EMPTY_REGISTER_TENANT[k]) !== EMPTY_REGISTER_TENANT[k],
  );
  const [saved, setSaved] = useState(false);
  const plans = useApiQuery('plans', (signal) => platformApi.listPlans(signal));
  const publishedPlans = (plans.data?.filter((p) => p.status === 'PUBLISHED') ?? []).sort(byTier);
  const selectedPlan = Form.useWatch('planCode', form);

  useUnsavedChangesWarning(dirty && !saved && !submitting);

  const onValuesChange = (changed: Partial<RegisterTenantValues>) => {
    setFormError(null);
    if (changed.name !== undefined && !codeEdited) {
      form.setFieldValue('code', suggestTenantCode(changed.name));
    }
  };

  const onFinish = async (values: RegisterTenantValues) => {
    if (submitting) return; // no duplicate submission
    setSubmitting(true);
    setFormError(null);
    try {
      const { data } = await platformApi.registerTenant(
        toRegisterTenantInput({ ...EMPTY_REGISTER_TENANT, ...values }),
      );
      setSaved(true);
      toast.success(`${data.name} registered. An invitation goes to ${data.primaryAdmin.email}.`);
      navigate(`/platform/tenants/${data.id}`, { replace: true });
    } catch (err) {
      if (!(err instanceof ApiError)) throw err;
      const fieldFromCode = err.code ? CODE_FIELDS[err.code] : undefined;
      if (fieldFromCode) {
        form.setFields([{ name: fieldFromCode, errors: [err.message] }]);
        form.scrollToField(fieldFromCode);
      } else if (err.kind === 'validation' && err.details.length) {
        const fields = Object.entries(serverFieldErrors(err)).map(([path, message]) => ({
          name: (SERVER_FIELDS[path] ?? path) as Field,
          errors: [message ?? 'Invalid value'],
        }));
        form.setFields(fields);
        setFormError('Please correct the highlighted fields.');
      } else {
        setFormError(err.message);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const reset = () => {
    form.resetFields();
    setCodeEdited(false);
    setFormError(null);
  };

  return (
    <>
      <PageHeader
        title="Register tenant"
        subtitle="Create an organisation, choose its plan and invite its first administrator."
        breadcrumb={[
          { label: 'Platform' },
          { label: 'Tenants', to: '/platform/tenants' },
          { label: 'Register' },
        ]}
      />

      {/* noValidate: our rules decide; the browser must not silently block submit (type=email) */}
      <Form<RegisterTenantValues>
        noValidate
        form={form}
        layout="vertical"
        requiredMark
        initialValues={EMPTY_REGISTER_TENANT}
        onValuesChange={onValuesChange}
        onFinish={(v) => void onFinish(v)}
        onFinishFailed={() => setFormError('Please correct the highlighted fields.')}
        disabled={submitting}
        scrollToFirstError={{ behavior: 'smooth', block: 'center' }}
        style={{ maxWidth: 960 }}
      >
        <Space orientation="vertical" size={16} style={{ width: '100%' }}>
          {formError && <Alert type="error" showIcon title={formError} role="alert" />}

          <Card title="Organisation">
            <Row gutter={16}>
              <Col xs={24} md={12}>
                <Form.Item label="Organisation name" name="name" required rules={[rule('name')]}>
                  <Input
                    maxLength={200}
                    autoComplete="organization"
                    placeholder="e.g. Umbrella Corporation"
                  />
                </Form.Item>
              </Col>
              <Col xs={24} md={12}>
                <Form.Item
                  label="Tenant code"
                  name="code"
                  required
                  rules={[rule('code')]}
                  tooltip={{
                    title: 'Permanent short id. It cannot be changed later.',
                    icon: <InfoCircleOutlined />,
                  }}
                  extra="Lower-case letters, digits and '-', e.g. acme-india."
                  normalize={(v: string) => v.toLowerCase()}
                >
                  <Input maxLength={30} spellCheck={false} onChange={() => setCodeEdited(true)} />
                </Form.Item>
              </Col>
              <Col xs={24} md={12}>
                <Form.Item label="Legal name" name="legalName" rules={[rule('legalName')]}>
                  <Input maxLength={200} placeholder="As registered, if different" />
                </Form.Item>
              </Col>
              <Col xs={12} md={4}>
                <Form.Item
                  label="Country"
                  name="country"
                  required
                  rules={[rule('country')]}
                  normalize={(v: string) => v.toUpperCase()}
                  extra="ISO code"
                >
                  <Input maxLength={2} />
                </Form.Item>
              </Col>
              <Col xs={24} md={8}>
                <Form.Item
                  label="Company domain"
                  name="companyDomain"
                  rules={[rule('companyDomain')]}
                  normalize={(v: string) => v.toLowerCase().trim()}
                >
                  <Input maxLength={253} spellCheck={false} placeholder="acme.in" />
                </Form.Item>
              </Col>
            </Row>
          </Card>

          <Card title="Plan">
            {plans.isLoading && <Skeleton active paragraph={{ rows: 2 }} />}
            {plans.error && <ErrorState error={plans.error} onRetry={plans.reload} compact />}
            {plans.data && publishedPlans.length === 0 && (
              <Empty description="No published plans. Publish a plan first." />
            )}
            {publishedPlans.length > 0 && (
              <Form.Item
                name="planCode"
                required
                rules={[rule('planCode')]}
                style={{ marginBottom: 0 }}
              >
                <Radio.Group style={{ width: '100%' }} aria-label="Plan">
                  <Row gutter={[12, 12]}>
                    {publishedPlans.map((p) => (
                      <Col key={p.id} xs={24} sm={12} lg={6}>
                        <Radio
                          value={p.code}
                          aria-label={`${p.name}, ${priceText(p)}`}
                          style={{ display: 'block', width: '100%', height: '100%', margin: 0 }}
                          className="plan-radio"
                        >
                          <PlanOption plan={p} selected={selectedPlan === p.code} />
                        </Radio>
                      </Col>
                    ))}
                  </Row>
                </Radio.Group>
              </Form.Item>
            )}
          </Card>

          <Card title="Primary administrator">
            <Typography.Paragraph type="secondary" style={{ marginTop: -4 }}>
              This person receives an invitation to set a password and manage the organisation.
            </Typography.Paragraph>
            <Row gutter={16}>
              <Col xs={24} md={12}>
                <Form.Item label="Full name" name="adminName" required rules={[rule('adminName')]}>
                  <Input maxLength={200} autoComplete="off" />
                </Form.Item>
              </Col>
              <Col xs={24} md={12}>
                <Form.Item
                  label="Work email"
                  name="adminEmail"
                  required
                  rules={[rule('adminEmail')]}
                >
                  <Input type="email" maxLength={254} autoComplete="off" />
                </Form.Item>
              </Col>
            </Row>
          </Card>

          <Card size="small">
            <Flex gap={8} justify="flex-end" wrap>
              <Button onClick={() => navigate('/platform/tenants')} disabled={false}>
                Cancel
              </Button>
              <Button onClick={reset} disabled={submitting || !dirty}>
                Clear
              </Button>
              <Button type="primary" htmlType="submit" loading={submitting}>
                {submitting ? 'Registering…' : 'Register tenant'}
              </Button>
            </Flex>
          </Card>
        </Space>
      </Form>
    </>
  );
}
