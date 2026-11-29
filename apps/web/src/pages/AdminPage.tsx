import React, { useState } from 'react';
import {
  Alert,
  Button,
  DatePicker,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Table,
  Tabs,
  Tag,
  message,
} from 'antd';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch, ApiError } from '../api/client';
import { useAuth } from '../app/AuthContext';
import type { Customer, PageResponse, RecoveryAction, Role, ServiceItem } from '../types/api';
import { Lozenge } from '../components/Lozenge';
import { TimeAgo } from '../components/TimeAgo';

interface AdminUser {
  id: string;
  username: string;
  displayName: string;
  email: string;
  role: Role;
  enabled: boolean;
  failedLogins: number;
}

interface MaintenanceWindow {
  id: string;
  scope: string;
  customerId: string;
  serviceId: string | null;
  startsAt: string;
  endsAt: string;
  reason: string;
  alertmanagerSilenceId: string | null;
  status: string;
}

interface SlaPolicy {
  priority: string;
  ackMinutes: number;
  resolveMinutes: number;
  sample: boolean;
}

interface AuditEvent {
  id: number;
  occurredAt: string;
  actorType: string;
  actorId: string;
  eventType: string;
  entityType: string;
  entityId: string;
  hash: string;
}

interface NotificationRow {
  id: string;
  recipient: string;
  subject: string;
  status: string;
  attempts: number;
  lastError: string | null;
  createdAt: string;
  sentAt: string | null;
}

export const AdminPage: React.FC = () => {
  const { hasAtLeast } = useAuth();
  const queryClient = useQueryClient();
  const isAdmin = hasAtLeast('ADMIN');

  const [userModalOpen, setUserModalOpen] = useState(false);
  const [mwModalOpen, setMwModalOpen] = useState(false);
  const [auditVerifyResult, setAuditVerifyResult] = useState<{
    valid: boolean;
    totalEvents: number;
    message: string;
  } | null>(null);

  const [userForm] = Form.useForm();
  const [mwForm] = Form.useForm();

  const { data: users } = useQuery({
    queryKey: ['admin-users'],
    queryFn: () => apiFetch<PageResponse<AdminUser>>('/api/v1/admin/users?size=100'),
    enabled: isAdmin,
  });

  const { data: maintenance } = useQuery({
    queryKey: ['maintenance-windows'],
    queryFn: () => apiFetch<MaintenanceWindow[]>('/api/v1/maintenance-windows'),
  });

  const { data: customers } = useQuery({
    queryKey: ['customers-all'],
    queryFn: () => apiFetch<PageResponse<Customer>>('/api/v1/customers?size=100'),
  });

  const { data: services } = useQuery({
    queryKey: ['services-all'],
    queryFn: () => apiFetch<PageResponse<ServiceItem>>('/api/v1/services?size=100'),
  });

  const { data: slaPolicies } = useQuery({
    queryKey: ['sla-policies'],
    queryFn: () => apiFetch<SlaPolicy[]>('/api/v1/sla-policies'),
  });

  const { data: catalogue } = useQuery({
    queryKey: ['recovery-actions'],
    queryFn: () => apiFetch<RecoveryAction[]>('/api/v1/recovery/actions'),
  });

  const { data: auditEvents } = useQuery({
    queryKey: ['audit-events'],
    queryFn: () => apiFetch<PageResponse<AuditEvent>>('/api/v1/audit?size=50'),
    enabled: isAdmin,
  });

  const { data: notifications } = useQuery({
    queryKey: ['notifications'],
    queryFn: () => apiFetch<PageResponse<NotificationRow>>('/api/v1/notifications?size=50'),
  });

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Administration</h1>
      </div>

      <div className="ic-card">
        <Tabs
          size="small"
          items={[
            {
              key: 'maintenance',
              label: 'Maintenance & Silences',
              children: (
                <div>
                  <div style={{ marginBottom: 10 }}>
                    <Button size="small" type="primary" onClick={() => setMwModalOpen(true)}>
                      Schedule Maintenance Window
                    </Button>
                  </div>
                  <Table
                    size="small"
                    rowKey="id"
                    pagination={false}
                    dataSource={maintenance ?? []}
                    columns={[
                      { title: 'Scope', dataIndex: 'scope', width: 90 },
                      { title: 'Reason', dataIndex: 'reason' },
                      {
                        title: 'Starts',
                        dataIndex: 'startsAt',
                        render: (v) => <TimeAgo value={v} showAbsolute />,
                      },
                      {
                        title: 'Ends',
                        dataIndex: 'endsAt',
                        render: (v) => <TimeAgo value={v} showAbsolute />,
                      },
                      {
                        title: 'Silence ID',
                        dataIndex: 'alertmanagerSilenceId',
                        className: 'ic-mono',
                        render: (v) => v ?? '—',
                      },
                      { title: 'Status', dataIndex: 'status', render: (s) => <Lozenge value={s} /> },
                      {
                        title: 'Actions',
                        render: (_, row) =>
                          row.status === 'ACTIVE' ? (
                            <Button
                              size="small"
                              danger
                              onClick={async () => {
                                await apiFetch(`/api/v1/maintenance-windows/${row.id}/cancel`, {
                                  method: 'POST',
                                });
                                message.success('Maintenance window cancelled');
                                queryClient.invalidateQueries({ queryKey: ['maintenance-windows'] });
                              }}
                            >
                              Cancel
                            </Button>
                          ) : null,
                      },
                    ]}
                  />
                </div>
              ),
            },
            {
              key: 'sla',
              label: 'SLA Policy',
              children: (
                <div>
                  <Alert
                    type="info"
                    showIcon
                    style={{ marginBottom: 10, borderRadius: 3 }}
                    message="Sample SLA policy for demonstration purposes — not a real contractual commitment."
                  />
                  <Table
                    size="small"
                    pagination={false}
                    rowKey="priority"
                    dataSource={slaPolicies ?? []}
                    columns={[
                      { title: 'Priority', dataIndex: 'priority', width: 90 },
                      {
                        title: 'Acknowledge (min)',
                        dataIndex: 'ackMinutes',
                        render: (val: number, row) => (
                          <InputNumber
                            size="small"
                            min={1}
                            defaultValue={val}
                            onBlur={async (e) => {
                              const next = Number(e.target.value);
                              if (next > 0 && next !== val) {
                                await apiFetch(`/api/v1/sla-policies/${row.priority}`, {
                                  method: 'PUT',
                                  body: JSON.stringify({
                                    ackMinutes: next,
                                    resolveMinutes: row.resolveMinutes,
                                  }),
                                });
                                message.success(`Updated ${row.priority} SLA policy`);
                                queryClient.invalidateQueries({ queryKey: ['sla-policies'] });
                              }
                            }}
                          />
                        ),
                      },
                      {
                        title: 'Resolve (min)',
                        dataIndex: 'resolveMinutes',
                        render: (val: number, row) => (
                          <InputNumber
                            size="small"
                            min={1}
                            defaultValue={val}
                            onBlur={async (e) => {
                              const next = Number(e.target.value);
                              if (next > 0 && next !== val) {
                                await apiFetch(`/api/v1/sla-policies/${row.priority}`, {
                                  method: 'PUT',
                                  body: JSON.stringify({
                                    ackMinutes: row.ackMinutes,
                                    resolveMinutes: next,
                                  }),
                                });
                                message.success(`Updated ${row.priority} SLA policy`);
                                queryClient.invalidateQueries({ queryKey: ['sla-policies'] });
                              }
                            }}
                          />
                        ),
                      },
                    ]}
                  />
                </div>
              ),
            },
            {
              key: 'catalogue',
              label: 'Recovery Catalogue & Runbooks',
              children: (
                <div>
                  {isAdmin && (
                    <div style={{ marginBottom: 10 }}>
                      <Button
                        size="small"
                        onClick={async () => {
                          try {
                            const res = await apiFetch<{ reloaded: number }>(
                              '/api/v1/admin/runbooks/reload',
                              { method: 'POST' }
                            );
                            message.success(`Reloaded ${res.reloaded} YAML runbooks`);
                          } catch (err) {
                            message.error(err instanceof ApiError ? err.detail : 'Reload failed');
                          }
                        }}
                      >
                        Reload & Validate YAML Runbooks
                      </Button>
                    </div>
                  )}
                  <Table
                    size="small"
                    pagination={false}
                    rowKey="id"
                    dataSource={catalogue ?? []}
                    columns={[
                      { title: 'Action ID', dataIndex: 'id', className: 'ic-mono', width: 170 },
                      { title: 'Operation', dataIndex: 'type', width: 160 },
                      { title: 'Timeout', dataIndex: 'timeoutSeconds', render: (s) => `${s}s`, width: 85 },
                      { title: 'Verification', dataIndex: 'verification', width: 160 },
                      {
                        title: 'Mapped Targets (read-only)',
                        render: (_, row) =>
                          Object.entries(row.targets)
                            .map(([k, v]) => `${k} -> ${v}`)
                            .join(', '),
                      },
                    ]}
                  />
                </div>
              ),
            },
            {
              key: 'notifications',
              label: 'Notification Outbox',
              children: (
                <div>
                  <div style={{ marginBottom: 8, fontSize: 12 }}>
                    Local SMTP capture UI:{' '}
                    <a href="http://127.0.0.1:8025" target="_blank" rel="noreferrer">
                      Open Mailpit (http://127.0.0.1:8025)
                    </a>
                  </div>
                  <Table
                    size="small"
                    pagination={false}
                    rowKey="id"
                    dataSource={notifications?.items ?? []}
                    columns={[
                      { title: 'Recipient', dataIndex: 'recipient', width: 190 },
                      { title: 'Subject', dataIndex: 'subject' },
                      { title: 'Status', dataIndex: 'status', width: 95, render: (s) => <Lozenge value={s} /> },
                      { title: 'Attempts', dataIndex: 'attempts', width: 80 },
                      { title: 'Created', dataIndex: 'createdAt', render: (v) => <TimeAgo value={v} /> },
                    ]}
                  />
                </div>
              ),
            },
            ...(isAdmin
              ? [
                  {
                    key: 'users',
                    label: 'Users',
                    children: (
                      <div>
                        <div style={{ marginBottom: 10 }}>
                          <Button size="small" type="primary" onClick={() => setUserModalOpen(true)}>
                            Create User
                          </Button>
                        </div>
                        <Table
                          size="small"
                          pagination={false}
                          rowKey="id"
                          dataSource={users?.items ?? []}
                          columns={[
                            { title: 'Username', dataIndex: 'username', className: 'ic-mono' },
                            { title: 'Display Name', dataIndex: 'displayName' },
                            { title: 'Email', dataIndex: 'email' },
                            { title: 'Role', dataIndex: 'role', render: (r: string) => <Tag>{r}</Tag> },
                            {
                              title: 'Enabled',
                              dataIndex: 'enabled',
                              render: (en: boolean) => (en ? 'Yes' : 'Disabled'),
                            },
                          ]}
                        />
                      </div>
                    ),
                  },
                  {
                    key: 'audit',
                    label: 'Audit Log & Verification',
                    children: (
                      <div>
                        <Space style={{ marginBottom: 10 }}>
                          <Button
                            size="small"
                            type="primary"
                            onClick={async () => {
                              const res = await apiFetch<{
                                valid: boolean;
                                totalEvents: number;
                                message: string;
                              }>('/api/v1/audit/verify');
                              setAuditVerifyResult(res);
                            }}
                          >
                            Verify SHA-256 Hash Chain
                          </Button>
                          {auditVerifyResult && (
                            <Tag color={auditVerifyResult.valid ? 'green' : 'red'}>
                              {auditVerifyResult.message}
                            </Tag>
                          )}
                        </Space>
                        <Table
                          size="small"
                          pagination={false}
                          rowKey="id"
                          dataSource={auditEvents?.items ?? []}
                          columns={[
                            { title: 'ID', dataIndex: 'id', width: 65 },
                            { title: 'Actor', dataIndex: 'actorId', width: 120 },
                            { title: 'Event', dataIndex: 'eventType', className: 'ic-mono', width: 210 },
                            { title: 'Entity', dataIndex: 'entityType', width: 130 },
                            {
                              title: 'Hash (prefix)',
                              dataIndex: 'hash',
                              className: 'ic-mono',
                              render: (h: string) => (h ? h.slice(0, 12) : '—'),
                            },
                            { title: 'Occurred', dataIndex: 'occurredAt', render: (v) => <TimeAgo value={v} /> },
                          ]}
                        />
                      </div>
                    ),
                  },
                ]
              : []),
          ]}
        />
      </div>

      <Modal
        title="Schedule Maintenance Window"
        open={mwModalOpen}
        onCancel={() => setMwModalOpen(false)}
        onOk={async () => {
          try {
            const vals = await mwForm.validateFields();
            await apiFetch('/api/v1/maintenance-windows', {
              method: 'POST',
              body: JSON.stringify({
                scope: vals.scope,
                customerId: vals.customerId,
                serviceId: vals.scope === 'SERVICE' ? vals.serviceId : null,
                startsAt: vals.range[0].toISOString(),
                endsAt: vals.range[1].toISOString(),
                reason: vals.reason,
              }),
            });
            message.success('Maintenance window & Alertmanager silence created');
            mwForm.resetFields();
            setMwModalOpen(false);
            queryClient.invalidateQueries({ queryKey: ['maintenance-windows'] });
          } catch (err) {
            if (err instanceof ApiError) message.error(err.detail);
          }
        }}
      >
        <Form form={mwForm} layout="vertical" size="small">
          <Form.Item name="scope" label="Scope" initialValue="SERVICE" rules={[{ required: true }]}>
            <Select
              options={[
                { label: 'Service', value: 'SERVICE' },
                { label: 'Customer', value: 'CUSTOMER' },
              ]}
            />
          </Form.Item>
          <Form.Item name="customerId" label="Customer" rules={[{ required: true }]}>
            <Select
              options={customers?.items.map((c) => ({ label: c.name, value: c.id }))}
            />
          </Form.Item>
          <Form.Item name="serviceId" label="Service (if Service scope)">
            <Select
              allowClear
              options={services?.items.map((s) => ({ label: s.serviceKey, value: s.id }))}
            />
          </Form.Item>
          <Form.Item name="range" label="Window (Start — End)" rules={[{ required: true }]}>
            <DatePicker.RangePicker showTime style={{ width: '100%' }} />
          </Form.Item>
          <Form.Item name="reason" label="Reason" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title="Create User"
        open={userModalOpen}
        onCancel={() => setUserModalOpen(false)}
        onOk={async () => {
          try {
            const vals = await userForm.validateFields();
            await apiFetch('/api/v1/admin/users', {
              method: 'POST',
              body: JSON.stringify(vals),
            });
            message.success('User created');
            userForm.resetFields();
            setUserModalOpen(false);
            queryClient.invalidateQueries({ queryKey: ['admin-users'] });
          } catch (err) {
            if (err instanceof ApiError) message.error(err.detail);
          }
        }}
      >
        <Form form={userForm} layout="vertical" size="small">
          <Form.Item name="username" label="Username" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="displayName" label="Display Name" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="email" label="Email" rules={[{ required: true, type: 'email' }]}>
            <Input />
          </Form.Item>
          <Form.Item name="role" label="Role" initialValue="ENGINEER" rules={[{ required: true }]}>
            <Select
              options={['VIEWER', 'ENGINEER', 'LEAD', 'ADMIN'].map((r) => ({ label: r, value: r }))}
            />
          </Form.Item>
          <Form.Item name="password" label="Password" rules={[{ required: true, min: 8 }]}>
            <Input.Password />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
};
