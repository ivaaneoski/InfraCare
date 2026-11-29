import React, { useEffect, useState } from 'react';
import {
  Badge,
  Button,
  Dropdown,
  Form,
  Input,
  Modal,
  Select,
  Tabs,
  message,
} from 'antd';
import {
  BellOutlined,
  PlusOutlined,
  SearchOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch } from '../api/client';
import { useAuth } from './AuthContext';
import type {
  Customer,
  PageResponse,
  PipelineStatus,
  RecoveryTask,
  ServiceItem,
} from '../types/api';

interface SearchResults {
  incidents: Array<{ id: string; key: string; label: string; badge: string }>;
  services: Array<{ id: string; key: string; label: string; badge: string }>;
  customers: Array<{ id: string; key: string; label: string; badge: string }>;
  tickets: Array<{ id: string; key: string; label: string; badge: string }>;
  knowledge: Array<{ id: string; key: string; label: string; badge: string }>;
}

export const AppShell: React.FC = () => {
  const { user, logout, hasAtLeast } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();
  const queryClient = useQueryClient();

  const [searchTerm, setSearchTerm] = useState('');
  const [searchOpen, setSearchOpen] = useState(false);
  const [createOpen, setCreateOpen] = useState(false);
  const [createTab, setCreateTab] = useState<'incident' | 'ticket'>('incident');
  const [submitting, setSubmitting] = useState(false);
  const [incidentForm] = Form.useForm();
  const [ticketForm] = Form.useForm();

  const { data: pipelineStatus } = useQuery({
    queryKey: ['pipeline-status'],
    queryFn: () => apiFetch<PipelineStatus>('/api/v1/system/pipeline-status'),
    refetchInterval: 15000,
  });

  const { data: pendingTasks } = useQuery({
    queryKey: ['pending-approvals'],
    queryFn: () => apiFetch<RecoveryTask[]>('/api/v1/recovery-requests/pending'),
    refetchInterval: 15000,
  });

  const { data: customersData } = useQuery({
    queryKey: ['customers-all'],
    queryFn: () => apiFetch<PageResponse<Customer>>('/api/v1/customers?size=100'),
    enabled: createOpen,
  });

  const { data: servicesData } = useQuery({
    queryKey: ['services-all'],
    queryFn: () => apiFetch<PageResponse<ServiceItem>>('/api/v1/services?size=100'),
    enabled: createOpen,
  });

  const { data: searchResults } = useQuery({
    queryKey: ['global-search', searchTerm],
    queryFn: () => apiFetch<SearchResults>(`/api/v1/search?q=${encodeURIComponent(searchTerm)}`),
    enabled: searchTerm.trim().length >= 2,
  });

  const { data: labScenarios } = useQuery({
    queryKey: ['lab-available'],
    queryFn: () => apiFetch<unknown[]>('/api/v1/lab/scenarios'),
    enabled: hasAtLeast('ENGINEER'),
    retry: false,
  });

  useEffect(() => {
    const es = new EventSource('/api/v1/events/stream');
    const invalidate = () => {
      queryClient.invalidateQueries({ queryKey: ['overview'] });
      queryClient.invalidateQueries({ queryKey: ['incidents'] });
      queryClient.invalidateQueries({ queryKey: ['incident'] });
      queryClient.invalidateQueries({ queryKey: ['pending-approvals'] });
      queryClient.invalidateQueries({ queryKey: ['recovery-tasks'] });
    };
    es.addEventListener('incident.created', invalidate);
    es.addEventListener('incident.updated', invalidate);
    es.addEventListener('task.updated', invalidate);
    return () => {
      es.close();
    };
  }, [queryClient]);

  const navItems = [
    { key: '/', label: 'Dashboards' },
    { key: '/incidents', label: 'Incidents' },
    { key: '/board', label: 'Board' },
    { key: '/customers', label: 'Customers' },
    { key: '/services', label: 'Services' },
    { key: '/tickets', label: 'Tickets' },
    { key: '/knowledge', label: 'Knowledge' },
    { key: '/reports', label: 'Reports' },
    ...(hasAtLeast('ENGINEER') && labScenarios ? [{ key: '/lab', label: 'Lab' }] : []),
    ...(hasAtLeast('LEAD') ? [{ key: '/admin', label: 'Admin' }] : []),
  ];

  const isNavActive = (key: string) =>
    key === '/' ? location.pathname === '/' : location.pathname.startsWith(key);

  const selectedCustomerId = Form.useWatch('customerId', incidentForm);
  const filteredServices =
    servicesData?.items.filter((s) => !selectedCustomerId || s.customerId === selectedCustomerId) ??
    [];

  const handleCreateSubmit = async () => {
    setSubmitting(true);
    try {
      if (createTab === 'incident') {
        const vals = await incidentForm.validateFields();
        const created = await apiFetch<{ id: string; reference: string }>('/api/v1/incidents', {
          method: 'POST',
          body: JSON.stringify(vals),
        });
        message.success(`Incident ${created.reference} created`);
        incidentForm.resetFields();
        setCreateOpen(false);
        queryClient.invalidateQueries({ queryKey: ['incidents'] });
        queryClient.invalidateQueries({ queryKey: ['overview'] });
        navigate(`/incidents/${created.id}`);
      } else {
        const vals = await ticketForm.validateFields();
        const created = await apiFetch<{ id: string; reference: string }>('/api/v1/tickets', {
          method: 'POST',
          body: JSON.stringify(vals),
        });
        message.success(`Ticket ${created.reference} created`);
        ticketForm.resetFields();
        setCreateOpen(false);
        queryClient.invalidateQueries({ queryKey: ['tickets'] });
        navigate(`/tickets/${created.id}`);
      }
    } catch (err) {
      if (err instanceof Error) {
        message.error(err.message);
      }
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div style={{ minHeight: '100vh', display: 'flex', flexDirection: 'column' }}>
      <header
        style={{
          height: 48,
          backgroundColor: '#FFFFFF',
          borderBottom: '1px solid #DCDFE4',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'space-between',
          padding: '0 16px',
          gap: 12,
        }}
      >
        <div style={{ display: 'flex', alignItems: 'center', gap: 16 }}>
          <Link
            to="/"
            style={{
              fontWeight: 700,
              fontSize: 16,
              color: '#172B4D',
              textDecoration: 'none',
              letterSpacing: '-0.01em',
            }}
          >
            InfraCare
          </Link>
          <nav aria-label="Main navigation" style={{ display: 'flex', alignItems: 'center', gap: 2 }}>
            {navItems.map((item) => {
              const active = isNavActive(item.key);
              return (
                <Link
                  key={item.key}
                  to={item.key}
                  style={{
                    padding: '6px 10px',
                    borderRadius: 3,
                    fontSize: 13,
                    fontWeight: active ? 600 : 500,
                    color: active ? '#0C66E4' : '#44546F',
                    backgroundColor: active ? '#E9F2FF' : 'transparent',
                    textDecoration: 'none',
                  }}
                >
                  {item.label}
                </Link>
              );
            })}
          </nav>
        </div>

        <div style={{ display: 'flex', alignItems: 'center', gap: 10 }}>
          <div style={{ position: 'relative', width: 220 }}>
            <Input
              size="small"
              prefix={<SearchOutlined style={{ color: '#626F86' }} />}
              placeholder="Search INC, services, KB..."
              value={searchTerm}
              onChange={(e) => {
                setSearchTerm(e.target.value);
                setSearchOpen(true);
              }}
              onFocus={() => setSearchOpen(true)}
              onBlur={() => setTimeout(() => setSearchOpen(false), 180)}
              aria-label="Global search"
            />
            {searchOpen && searchTerm.trim().length >= 2 && searchResults && (
              <div
                style={{
                  position: 'absolute',
                  top: 32,
                  right: 0,
                  width: 340,
                  maxHeight: 360,
                  overflowY: 'auto',
                  background: '#FFFFFF',
                  border: '1px solid #DCDFE4',
                  borderRadius: 3,
                  padding: 8,
                  zIndex: 1000,
                }}
              >
                {[
                  { title: 'Incidents', items: searchResults.incidents, base: '/incidents/' },
                  { title: 'Services', items: searchResults.services, base: '/services/' },
                  { title: 'Customers', items: searchResults.customers, base: '/customers/' },
                  { title: 'Tickets', items: searchResults.tickets, base: '/tickets/' },
                  { title: 'Knowledge', items: searchResults.knowledge, base: '/knowledge?open=' },
                ].map((group) =>
                  group.items.length > 0 ? (
                    <div key={group.title} style={{ marginBottom: 8 }}>
                      <div style={{ fontSize: 11, fontWeight: 700, color: '#626F86', padding: '2px 4px' }}>
                        {group.title.toUpperCase()}
                      </div>
                      {group.items.map((hit) => (
                        <div
                          key={hit.id}
                          onMouseDown={() => {
                            setSearchOpen(false);
                            setSearchTerm('');
                            navigate(group.base + hit.id);
                          }}
                          style={{
                            padding: '4px 6px',
                            cursor: 'pointer',
                            display: 'flex',
                            justifyContent: 'space-between',
                            fontSize: 12,
                          }}
                        >
                          <span>
                            <strong className="ic-mono">{hit.key}</strong> {hit.label}
                          </span>
                          <span style={{ color: '#626F86', fontSize: 11 }}>{hit.badge}</span>
                        </div>
                      ))}
                    </div>
                  ) : null
                )}
                {searchResults.incidents.length === 0 &&
                  searchResults.services.length === 0 &&
                  searchResults.customers.length === 0 &&
                  searchResults.tickets.length === 0 &&
                  searchResults.knowledge.length === 0 && (
                    <div style={{ padding: 8, color: '#626F86', fontSize: 12 }}>No matches found.</div>
                  )}
              </div>
            )}
          </div>

          {hasAtLeast('ENGINEER') && (
            <Button
              type="primary"
              size="small"
              icon={<PlusOutlined />}
              onClick={() => setCreateOpen(true)}
            >
              Create
            </Button>
          )}

          <Badge count={pendingTasks?.length ?? 0} size="small">
            <Button
              size="small"
              type="text"
              icon={<BellOutlined />}
              aria-label="Recovery requests awaiting approval"
              onClick={() => navigate('/incidents?status=AWAITING_APPROVAL')}
            />
          </Badge>

          <Dropdown
            menu={{
              items: [
                {
                  key: 'info',
                  disabled: true,
                  label: `${user?.displayName} (${user?.role})`,
                },
                { type: 'divider' },
                {
                  key: 'logout',
                  label: 'Sign out',
                  onClick: () => logout(),
                },
              ],
            }}
          >
            <Button size="small" icon={<UserOutlined />}>
              {user?.username}
            </Button>
          </Dropdown>
        </div>
      </header>

      <div className="ic-env-banner">
        <span>
          Demonstration environment — simulated customers. Not connected to production systems.
        </span>
        <span style={{ color: '#626F86' }}>Role: {user?.role}</span>
      </div>

      {pipelineStatus?.degraded && (
        <div className="ic-degraded-banner" role="alert">
          {pipelineStatus.message} (Prometheus: {pipelineStatus.prometheusUp ? 'UP' : 'DOWN'},
          Alertmanager: {pipelineStatus.alertmanagerUp ? 'UP' : 'DOWN'}, Heartbeat age:{' '}
          {pipelineStatus.heartbeatAgeSeconds < 0
            ? 'none received yet'
            : `${pipelineStatus.heartbeatAgeSeconds}s`}
          )
        </div>
      )}

      <main style={{ flex: 1, padding: '16px 20px', maxWidth: 1440, width: '100%', margin: '0 auto' }}>
        <Outlet />
      </main>

      <Modal
        title="Create record"
        open={createOpen}
        onCancel={() => setCreateOpen(false)}
        onOk={handleCreateSubmit}
        confirmLoading={submitting}
        okText="Create"
        destroyOnClose
      >
        <Tabs
          activeKey={createTab}
          onChange={(k) => setCreateTab(k as 'incident' | 'ticket')}
          items={[
            {
              key: 'incident',
              label: 'Incident',
              children: (
                <Form form={incidentForm} layout="vertical" size="small">
                  <Form.Item name="customerId" label="Customer" rules={[{ required: true }]}>
                    <Select
                      placeholder="Select customer"
                      options={customersData?.items.map((c) => ({ label: c.name, value: c.id }))}
                    />
                  </Form.Item>
                  <Form.Item name="serviceId" label="Service" rules={[{ required: true }]}>
                    <Select
                      placeholder="Select service"
                      options={filteredServices.map((s) => ({
                        label: `${s.serviceKey} — ${s.name}`,
                        value: s.id,
                      }))}
                    />
                  </Form.Item>
                  <Form.Item name="title" label="Summary" rules={[{ required: true }]}>
                    <Input placeholder="Concise operational summary" />
                  </Form.Item>
                  <Form.Item name="severity" label="Severity" initialValue="HIGH" rules={[{ required: true }]}>
                    <Select
                      options={['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'].map((s) => ({
                        label: s,
                        value: s,
                      }))}
                    />
                  </Form.Item>
                  <Form.Item name="description" label="Description">
                    <Input.TextArea rows={3} />
                  </Form.Item>
                </Form>
              ),
            },
            {
              key: 'ticket',
              label: 'Support Ticket',
              children: (
                <Form form={ticketForm} layout="vertical" size="small">
                  <Form.Item name="customerId" label="Customer" rules={[{ required: true }]}>
                    <Select
                      placeholder="Select customer"
                      options={customersData?.items.map((c) => ({ label: c.name, value: c.id }))}
                    />
                  </Form.Item>
                  <Form.Item name="subject" label="Subject" rules={[{ required: true }]}>
                    <Input />
                  </Form.Item>
                  <Form.Item name="category" label="Category" initialValue="INCIDENT_FOLLOWUP" rules={[{ required: true }]}>
                    <Select
                      options={['INCIDENT_FOLLOWUP', 'ACCESS', 'PERFORMANCE', 'GENERAL'].map((c) => ({
                        label: c,
                        value: c,
                      }))}
                    />
                  </Form.Item>
                  <Form.Item name="priority" label="Priority" initialValue="P3" rules={[{ required: true }]}>
                    <Select options={['P1', 'P2', 'P3', 'P4'].map((p) => ({ label: p, value: p }))} />
                  </Form.Item>
                  <Form.Item name="description" label="Description" rules={[{ required: true }]}>
                    <Input.TextArea rows={3} />
                  </Form.Item>
                </Form>
              ),
            },
          ]}
        />
      </Modal>
    </div>
  );
};
