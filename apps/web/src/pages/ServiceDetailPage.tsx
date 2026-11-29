import React from 'react';
import { Breadcrumb, Skeleton, Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type { Incident, MonitoringSummaryDto, PageResponse, ServiceItem } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { KeyValueList } from '../components/KeyValueList';
import { ServiceHealthBadge } from '../components/ServiceHealthBadge';
import { Lozenge } from '../components/Lozenge';

interface DependencyDto {
  upstream: ServiceItem[];
  downstream: ServiceItem[];
}

interface AvailabilityItem {
  availabilityPercent: number | null;
  dataHoursAvailable: number;
  sloTargetPercent: number | null;
  errorBudgetRemainingPercent: number | null;
  sloStatus: string;
}

export const ServiceDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();

  const { data: service, isLoading, error, refetch } = useQuery({
    queryKey: ['service', id],
    queryFn: () => apiFetch<ServiceItem>(`/api/v1/services/${id}`),
    enabled: Boolean(id),
  });

  const { data: deps } = useQuery({
    queryKey: ['service-deps', id],
    queryFn: () => apiFetch<DependencyDto>(`/api/v1/services/${id}/dependencies`),
    enabled: Boolean(id),
  });

  const { data: availability } = useQuery({
    queryKey: ['service-availability', id],
    queryFn: () => apiFetch<AvailabilityItem>(`/api/v1/services/${id}/availability?window=7d`),
    enabled: Boolean(id),
  });

  const { data: incidents } = useQuery({
    queryKey: ['service-incidents', id],
    queryFn: () => apiFetch<PageResponse<Incident>>(`/api/v1/incidents?serviceId=${id}&size=25`),
    enabled: Boolean(id),
  });

  const { data: monitoring } = useQuery({
    queryKey: ['monitoring-summary'],
    queryFn: () => apiFetch<MonitoringSummaryDto>('/api/v1/monitoring/summary'),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 7 }} />;
  if (error || !service) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load service'}
        onRetry={() => refetch()}
      />
    );
  }

  const health = monitoring?.services.find((s) => s.serviceId === service.id)?.health ?? 'UNKNOWN';

  return (
    <div>
      <Breadcrumb
        style={{ marginBottom: 8, fontSize: 12 }}
        items={[
          { title: <Link to="/services">Services</Link> },
          { title: <span className="ic-mono">{service.serviceKey}</span> },
        ]}
      />
      <div className="ic-page-header">
        <h1 className="ic-page-title">{service.name}</h1>
        <a href="http://127.0.0.1:3000" target="_blank" rel="noreferrer" style={{ fontSize: 12 }}>
          Open Grafana
        </a>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 330px', gap: 16, alignItems: 'start' }}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <section className="ic-card">
            <h2 className="ic-section-title">Dependencies</h2>
            <div style={{ display: 'flex', alignItems: 'center', gap: 16, flexWrap: 'wrap' }}>
              <div>
                <div style={{ fontSize: 11, color: '#626F86', marginBottom: 4 }}>DEPENDS ON (UPSTREAM)</div>
                {deps?.upstream.length ? (
                  deps.upstream.map((u) => (
                    <Link key={u.id} to={`/services/${u.id}`}>
                      <Tag className="ic-mono">{u.serviceKey}</Tag>
                    </Link>
                  ))
                ) : (
                  <span style={{ fontSize: 12, color: '#626F86' }}>None</span>
                )}
              </div>
              <span style={{ color: '#626F86' }}>→</span>
              <div
                style={{
                  border: '1px solid #0C66E4',
                  background: '#E9F2FF',
                  borderRadius: 3,
                  padding: '4px 10px',
                  fontWeight: 600,
                }}
                className="ic-mono"
              >
                {service.serviceKey}
              </div>
              <span style={{ color: '#626F86' }}>→</span>
              <div>
                <div style={{ fontSize: 11, color: '#626F86', marginBottom: 4 }}>DEPENDENTS (DOWNSTREAM)</div>
                {deps?.downstream.length ? (
                  deps.downstream.map((d) => (
                    <Link key={d.id} to={`/services/${d.id}`}>
                      <Tag className="ic-mono">{d.serviceKey}</Tag>
                    </Link>
                  ))
                ) : (
                  <span style={{ fontSize: 12, color: '#626F86' }}>None</span>
                )}
              </div>
            </div>
          </section>

          <section className="ic-card">
            <h2 className="ic-section-title">Availability & SLO (7d rolling synthetic probe)</h2>
            <div style={{ display: 'flex', gap: 24, flexWrap: 'wrap' }}>
              <div>
                <div style={{ fontSize: 11, color: '#626F86' }}>MEASURED AVAILABILITY</div>
                <strong style={{ fontSize: 18 }}>
                  {availability?.availabilityPercent == null
                    ? 'No probe data'
                    : `${availability.availabilityPercent}%`}
                </strong>
              </div>
              <div>
                <div style={{ fontSize: 11, color: '#626F86' }}>SLO TARGET</div>
                <strong style={{ fontSize: 18 }}>
                  {availability?.sloTargetPercent == null ? '—' : `${availability.sloTargetPercent}%`}
                </strong>
              </div>
              <div>
                <div style={{ fontSize: 11, color: '#626F86' }}>ERROR BUDGET REMAINING</div>
                <strong style={{ fontSize: 18 }}>
                  {availability?.errorBudgetRemainingPercent == null
                    ? '—'
                    : `${availability.errorBudgetRemainingPercent}%`}
                </strong>
              </div>
              <div>
                <div style={{ fontSize: 11, color: '#626F86' }}>DATA HOURS</div>
                <strong style={{ fontSize: 18 }}>{availability?.dataHoursAvailable ?? 0} h</strong>
              </div>
            </div>
          </section>

          <section className="ic-card" style={{ padding: 0 }}>
            <div style={{ padding: '10px 14px', borderBottom: '1px solid #DCDFE4' }}>
              <h2 className="ic-section-title" style={{ margin: 0 }}>
                Incidents for {service.serviceKey}
              </h2>
            </div>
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
                { title: 'Status', dataIndex: 'status', render: (s) => <Lozenge value={s} /> },
              ]}
            />
          </section>
        </div>

        <aside className="ic-card">
          <h2 className="ic-section-title">Service Details</h2>
          <KeyValueList
            rows={[
              { label: 'Health', value: <ServiceHealthBadge health={health} /> },
              { label: 'Service Key', value: <span className="ic-mono">{service.serviceKey}</span> },
              { label: 'Type', value: service.serviceType },
              { label: 'Environment', value: service.environment },
              { label: 'Endpoint', value: <span className="ic-mono">{service.endpoint ?? '—'}</span> },
              { label: 'Health Check', value: `${service.healthCheckType} ${service.healthCheckTarget ?? ''}` },
              { label: 'Criticality', value: service.criticality },
              { label: 'Owner Team', value: service.ownerTeam ?? '—' },
              {
                label: 'Tags',
                value: service.tags.length ? service.tags.map((t) => <Tag key={t}>{t}</Tag>) : '—',
              },
            ]}
          />
        </aside>
      </div>
    </div>
  );
};
