import React, { useState } from 'react';
import { Breadcrumb, Skeleton, Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type { Customer, Incident, MonitoringSummaryDto, PageResponse, ServiceItem } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { ServiceHealthBadge } from '../components/ServiceHealthBadge';
import { Lozenge } from '../components/Lozenge';
import { SeverityIcon } from '../components/SeverityIcon';

interface AvailabilityReport {
  window: string;
  method: string;
  services: Array<{
    serviceId: string;
    serviceKey: string;
    serviceName: string;
    availabilityPercent: number | null;
    dataHoursAvailable: number;
    sloTargetPercent: number | null;
    errorBudgetRemainingPercent: number | null;
    sloStatus: string;
  }>;
}

export const CustomerDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const [section, setSection] = useState<'summary' | 'services' | 'incidents' | 'tickets' | 'availability'>('summary');

  const { data: customer, isLoading, error, refetch } = useQuery({
    queryKey: ['customer', id],
    queryFn: () => apiFetch<Customer>(`/api/v1/customers/${id}`),
    enabled: Boolean(id),
  });

  const { data: services } = useQuery({
    queryKey: ['customer-services', id],
    queryFn: () => apiFetch<ServiceItem[]>(`/api/v1/customers/${id}/services`),
    enabled: Boolean(id),
  });

  const { data: monitoring } = useQuery({
    queryKey: ['monitoring-summary'],
    queryFn: () => apiFetch<MonitoringSummaryDto>('/api/v1/monitoring/summary'),
  });

  const { data: incidents } = useQuery({
    queryKey: ['customer-incidents', id],
    queryFn: () => apiFetch<PageResponse<Incident>>(`/api/v1/incidents?customerId=${id}&size=50`),
    enabled: Boolean(id),
  });

  const { data: tickets } = useQuery({
    queryKey: ['customer-tickets', id],
    queryFn: () =>
      apiFetch<PageResponse<{ id: string; reference: string; subject: string; status: string; priority: string }>>(
        `/api/v1/tickets?customerId=${id}&size=50`
      ),
    enabled: Boolean(id),
  });

  const { data: availability } = useQuery({
    queryKey: ['customer-availability', id],
    queryFn: () => apiFetch<AvailabilityReport>(`/api/v1/reports/availability?customerId=${id}&window=7d`),
    enabled: Boolean(id),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 6 }} />;
  if (error || !customer) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load customer'}
        onRetry={() => refetch()}
      />
    );
  }

  const sidebarItems: Array<{ key: typeof section; label: string }> = [
    { key: 'summary', label: 'Summary' },
    { key: 'services', label: 'Services' },
    { key: 'incidents', label: 'Incidents' },
    { key: 'tickets', label: 'Tickets' },
    { key: 'availability', label: 'Availability' },
  ];

  const healthByServiceId = new Map(monitoring?.services.map((s) => [s.serviceId, s]));

  return (
    <div>
      <Breadcrumb
        style={{ marginBottom: 8, fontSize: 12 }}
        items={[
          { title: <Link to="/customers">Customers</Link> },
          { title: customer.name },
        ]}
      />
      <div className="ic-page-header">
        <h1 className="ic-page-title">{customer.name}</h1>
        <a href="http://127.0.0.1:3000" target="_blank" rel="noreferrer" style={{ fontSize: 12 }}>
          Open Grafana
        </a>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '190px 1fr', gap: 16, alignItems: 'start' }}>
        <aside className="ic-card" style={{ padding: 8 }}>
          {sidebarItems.map((item) => (
            <button
              key={item.key}
              type="button"
              onClick={() => setSection(item.key)}
              style={{
                display: 'block',
                width: '100%',
                textAlign: 'left',
                padding: '6px 10px',
                border: 'none',
                borderRadius: 3,
                cursor: 'pointer',
                fontSize: 13,
                fontWeight: section === item.key ? 600 : 400,
                backgroundColor: section === item.key ? '#E9F2FF' : 'transparent',
                color: section === item.key ? '#0C66E4' : '#172B4D',
              }}
            >
              {item.label}
            </button>
          ))}
        </aside>

        <div className="ic-card">
          {section === 'summary' && (
            <div>
              <h2 className="ic-section-title">Environment Summary</h2>
              <p style={{ color: '#44546F', marginTop: 0 }}>{customer.description}</p>
              <Table
                size="small"
                pagination={false}
                rowKey="id"
                dataSource={services ?? []}
                columns={[
                  {
                    title: 'Service',
                    dataIndex: 'serviceKey',
                    render: (k: string, row) => (
                      <Link to={`/services/${row.id}`} className="ic-mono">
                        {k}
                      </Link>
                    ),
                  },
                  { title: 'Type', dataIndex: 'serviceType' },
                  {
                    title: 'Health',
                    render: (_, row) => (
                      <ServiceHealthBadge health={healthByServiceId.get(row.id)?.health ?? 'UNKNOWN'} />
                    ),
                  },
                ]}
              />
            </div>
          )}

          {section === 'services' && (
            <Table
              size="small"
              pagination={false}
              rowKey="id"
              dataSource={services ?? []}
              columns={[
                {
                  title: 'Service Key',
                  dataIndex: 'serviceKey',
                  render: (k: string, row) => (
                    <Link to={`/services/${row.id}`} className="ic-mono">
                      {k}
                    </Link>
                  ),
                },
                { title: 'Name', dataIndex: 'name' },
                { title: 'Type', dataIndex: 'serviceType' },
                {
                  title: 'Health',
                  render: (_, row) => (
                    <ServiceHealthBadge health={healthByServiceId.get(row.id)?.health ?? 'UNKNOWN'} />
                  ),
                },
                { title: 'Health Check Target', dataIndex: 'healthCheckTarget', className: 'ic-mono' },
              ]}
            />
          )}

          {section === 'incidents' && (
            <Table
              size="small"
              pagination={false}
              rowKey="id"
              dataSource={incidents?.items ?? []}
              columns={[
                {
                  title: 'Key',
                  dataIndex: 'reference',
                  render: (r: string, row) => (
                    <Link to={`/incidents/${row.id}`} className="ic-mono">
                      {r}
                    </Link>
                  ),
                },
                { title: 'Summary', dataIndex: 'title' },
                { title: 'Severity', dataIndex: 'severity', render: (s) => <SeverityIcon severity={s} /> },
                { title: 'Status', dataIndex: 'status', render: (s) => <Lozenge value={s} /> },
              ]}
            />
          )}

          {section === 'tickets' && (
            <Table
              size="small"
              pagination={false}
              rowKey="id"
              dataSource={tickets?.items ?? []}
              columns={[
                {
                  title: 'Key',
                  dataIndex: 'reference',
                  render: (r: string, row) => (
                    <Link to={`/tickets/${row.id}`} className="ic-mono">
                      {r}
                    </Link>
                  ),
                },
                { title: 'Subject', dataIndex: 'subject' },
                { title: 'Priority', dataIndex: 'priority' },
                { title: 'Status', dataIndex: 'status', render: (s) => <Lozenge value={s} /> },
              ]}
            />
          )}

          {section === 'availability' && (
            <div>
              <Table
                size="small"
                pagination={false}
                rowKey="serviceId"
                dataSource={availability?.services ?? []}
                columns={[
                  { title: 'Service', dataIndex: 'serviceKey', className: 'ic-mono' },
                  {
                    title: 'Availability (7d)',
                    dataIndex: 'availabilityPercent',
                    render: (v: number | null) => (v == null ? 'No probe data' : `${v}%`),
                  },
                  {
                    title: 'Data Hours',
                    dataIndex: 'dataHoursAvailable',
                    render: (h: number) => `${h} h`,
                  },
                  {
                    title: 'SLO Target',
                    dataIndex: 'sloTargetPercent',
                    render: (t: number | null) => (t == null ? '—' : `${t}%`),
                  },
                  {
                    title: 'Error Budget Remaining',
                    dataIndex: 'errorBudgetRemainingPercent',
                    render: (b: number | null) => (b == null ? '—' : `${b}%`),
                  },
                  { title: 'Status', dataIndex: 'sloStatus', render: (s) => <Lozenge value={s} /> },
                ]}
              />
              {availability?.method && (
                <div style={{ marginTop: 8, fontSize: 12, color: '#626F86' }}>{availability.method}</div>
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
