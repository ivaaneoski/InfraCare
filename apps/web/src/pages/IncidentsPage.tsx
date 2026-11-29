import React from 'react';
import { Button, Empty, Input, Select, Space, Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link, useSearchParams } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type {
  Customer,
  Incident,
  IncidentStatus,
  PageResponse,
  ServiceItem,
  Severity,
} from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { Lozenge } from '../components/Lozenge';
import { SeverityIcon } from '../components/SeverityIcon';
import { SlaBadge } from '../components/SlaBadge';
import { TimeAgo } from '../components/TimeAgo';

interface SavedFilter {
  id: string;
  name: string;
  definition: Record<string, unknown>;
}

export const IncidentsPage: React.FC = () => {
  const [searchParams, setSearchParams] = useSearchParams();

  const status = searchParams.get('status') ?? '';
  const severity = searchParams.get('severity') ?? '';
  const customerId = searchParams.get('customerId') ?? '';
  const serviceId = searchParams.get('serviceId') ?? '';
  const activeOnly = searchParams.get('activeOnly') ?? '';
  const q = searchParams.get('q') ?? '';
  const page = Number(searchParams.get('page') ?? '0');

  const updateParam = (key: string, value: string) => {
    const next = new URLSearchParams(searchParams);
    if (value) {
      next.set(key, value);
    } else {
      next.delete(key);
    }
    if (key !== 'page') {
      next.set('page', '0');
    }
    setSearchParams(next);
  };

  const clearFilters = () => setSearchParams({});

  const queryStr = new URLSearchParams();
  if (status) queryStr.set('status', status);
  if (severity) queryStr.set('severity', severity);
  if (customerId) queryStr.set('customerId', customerId);
  if (serviceId) queryStr.set('serviceId', serviceId);
  if (activeOnly === 'true') queryStr.set('activeOnly', 'true');
  if (q) queryStr.set('q', q);
  queryStr.set('page', String(page));
  queryStr.set('size', '25');

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['incidents', queryStr.toString()],
    queryFn: () => apiFetch<PageResponse<Incident>>(`/api/v1/incidents?${queryStr.toString()}`),
    refetchInterval: 15000,
  });

  const { data: customers } = useQuery({
    queryKey: ['customers-all'],
    queryFn: () => apiFetch<PageResponse<Customer>>('/api/v1/customers?size=100'),
  });

  const { data: services } = useQuery({
    queryKey: ['services-all'],
    queryFn: () => apiFetch<PageResponse<ServiceItem>>('/api/v1/services?size=100'),
  });

  const { data: savedFilters } = useQuery({
    queryKey: ['saved-filters'],
    queryFn: () => apiFetch<SavedFilter[]>('/api/v1/saved-filters'),
  });

  const applySavedFilter = (filterId: string) => {
    const found = savedFilters?.find((f) => f.id === filterId);
    if (!found) return;
    const next = new URLSearchParams();
    const def = found.definition;
    if (Array.isArray(def.status) && def.status.length === 1) {
      next.set('status', String(def.status[0]));
    }
    if (Array.isArray(def.severity) && def.severity.length > 0) {
      next.set('severity', String(def.severity[0]));
    }
    if (def.activeOnly) {
      next.set('activeOnly', 'true');
    }
    setSearchParams(next);
  };

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Incidents</h1>
        <Space>
          <Link to="/board">
            <Button size="small">Open Board</Button>
          </Link>
        </Space>
      </div>

      <div className="ic-card" style={{ marginBottom: 12 }}>
        <Space wrap size="small">
          <Select
            size="small"
            placeholder="Saved filters"
            style={{ width: 175 }}
            allowClear
            onChange={(val) => (val ? applySavedFilter(val) : clearFilters())}
            options={savedFilters?.map((f) => ({ label: f.name, value: f.id }))}
          />
          <Select
            size="small"
            placeholder="Customer"
            style={{ width: 170 }}
            allowClear
            value={customerId || undefined}
            onChange={(v) => updateParam('customerId', v ?? '')}
            options={customers?.items.map((c) => ({ label: c.name, value: c.id }))}
          />
          <Select
            size="small"
            placeholder="Service"
            style={{ width: 160 }}
            allowClear
            value={serviceId || undefined}
            onChange={(v) => updateParam('serviceId', v ?? '')}
            options={services?.items.map((s) => ({ label: s.serviceKey, value: s.id }))}
          />
          <Select
            size="small"
            placeholder="Status"
            style={{ width: 160 }}
            allowClear
            value={(status as IncidentStatus) || undefined}
            onChange={(v) => updateParam('status', v ?? '')}
            options={[
              'OPEN',
              'ACKNOWLEDGED',
              'INVESTIGATING',
              'AWAITING_APPROVAL',
              'RECOVERING',
              'RESOLVED',
              'CLOSED',
            ].map((s) => ({ label: s, value: s }))}
          />
          <Select
            size="small"
            placeholder="Severity"
            style={{ width: 130 }}
            allowClear
            value={(severity as Severity) || undefined}
            onChange={(v) => updateParam('severity', v ?? '')}
            options={['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'].map((s) => ({
              label: s,
              value: s,
            }))}
          />
          <Input
            size="small"
            placeholder="Search reference or title..."
            style={{ width: 210 }}
            value={q}
            onChange={(e) => updateParam('q', e.target.value)}
            allowClear
          />
          <Button size="small" onClick={clearFilters}>
            Clear filters
          </Button>
        </Space>
      </div>

      {error && (
        <ErrorBanner
          message={error instanceof Error ? error.message : 'Unable to load incidents'}
          onRetry={() => refetch()}
        />
      )}

      <div className="ic-card" style={{ padding: 0 }}>
        <Table
          size="small"
          loading={isLoading}
          rowKey="id"
          dataSource={data?.items ?? []}
          locale={{
            emptyText: (
              <Empty
                image={Empty.PRESENTED_IMAGE_SIMPLE}
                description="No incidents match these filters"
              >
                <Button size="small" onClick={clearFilters}>
                  Clear filters
                </Button>
              </Empty>
            ),
          }}
          pagination={{
            current: (data?.page ?? 0) + 1,
            pageSize: data?.size ?? 25,
            total: data?.totalItems ?? 0,
            onChange: (p) => updateParam('page', String(p - 1)),
            showTotal: (tot, range) => `Showing ${range[0]}–${range[1]} of ${tot}`,
          }}
          columns={[
            {
              title: 'Key',
              dataIndex: 'reference',
              width: 100,
              render: (ref: string, row) => (
                <Link to={`/incidents/${row.id}`} className="ic-mono">
                  {ref}
                </Link>
              ),
            },
            {
              title: 'Summary',
              dataIndex: 'title',
              render: (title: string, row) => (
                <Link to={`/incidents/${row.id}`} style={{ color: '#172B4D', fontWeight: 500 }}>
                  {title}
                </Link>
              ),
            },
            {
              title: 'Customer',
              dataIndex: 'customerName',
              width: 150,
            },
            {
              title: 'Service',
              dataIndex: 'serviceKey',
              width: 135,
              render: (k: string, row) => (
                <Link to={`/services/${row.serviceId}`} className="ic-mono">
                  {k}
                </Link>
              ),
            },
            {
              title: 'Severity',
              dataIndex: 'severity',
              width: 100,
              render: (sev: Severity) => <SeverityIcon severity={sev} />,
            },
            {
              title: 'Priority',
              dataIndex: 'priority',
              width: 75,
            },
            {
              title: 'Status',
              dataIndex: 'status',
              width: 145,
              render: (st: string) => <Lozenge value={st} />,
            },
            {
              title: 'Resolve SLA',
              width: 135,
              render: (_, row) => (
                <SlaBadge
                  state={row.resolveSlaState}
                  remainingSeconds={row.resolveRemainingSeconds}
                />
              ),
            },
            {
              title: 'Updated',
              dataIndex: 'updatedAt',
              width: 110,
              render: (dt: string) => <TimeAgo value={dt} />,
            },
          ]}
        />
      </div>
    </div>
  );
};
