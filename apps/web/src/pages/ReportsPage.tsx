import React, { useState } from 'react';
import { Button, Select, Skeleton, Space, Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { BarChart, Bar, XAxis, YAxis, Tooltip as ChartTooltip, ResponsiveContainer } from 'recharts';
import { apiFetch } from '../api/client';
import type { Customer, PageResponse } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { Lozenge } from '../components/Lozenge';

interface IncidentSummaryReport {
  totalIncidents: number;
  byStatus: Record<string, number>;
  bySeverity: Record<string, number>;
  meanMttaSeconds: number | null;
  medianMttaSeconds: number | null;
  mttaSampleSize: number;
  meanMttrSeconds: number | null;
  medianMttrSeconds: number | null;
  mttrSampleSize: number;
  window: string;
  method: string;
}

interface RecoverySummaryReport {
  totalTasks: number;
  byOutcome: Record<string, number>;
  meanVerifiedSeconds: number | null;
  verifiedSampleSize: number;
  window: string;
  method: string;
}

interface AvailabilityReport {
  window: string;
  method: string;
  services: Array<{
    serviceId: string;
    customerKey: string;
    serviceKey: string;
    serviceName: string;
    availabilityPercent: number | null;
    dataHoursAvailable: number;
    sloTargetPercent: number | null;
    errorBudgetRemainingPercent: number | null;
    sloStatus: string;
  }>;
}

interface NoisyAlert {
  alertName: string;
  totalEvents: number;
  affectedServices: number;
}

export const ReportsPage: React.FC = () => {
  const [customerId, setCustomerId] = useState<string>('');
  const [window, setWindow] = useState<'24h' | '7d' | '30d'>('7d');

  const { data: customers } = useQuery({
    queryKey: ['customers-all'],
    queryFn: () => apiFetch<PageResponse<Customer>>('/api/v1/customers?size=100'),
  });

  const { data: incSummary, isLoading, error, refetch } = useQuery({
    queryKey: ['report-incidents', customerId],
    queryFn: () =>
      apiFetch<IncidentSummaryReport>(
        `/api/v1/reports/incident-summary?days=30${customerId ? `&customerId=${customerId}` : ''}`
      ),
  });

  const { data: recSummary } = useQuery({
    queryKey: ['report-recovery'],
    queryFn: () => apiFetch<RecoverySummaryReport>('/api/v1/reports/recovery-summary?days=30'),
  });

  const { data: availability } = useQuery({
    queryKey: ['report-availability', customerId, window],
    queryFn: () =>
      apiFetch<AvailabilityReport>(
        `/api/v1/reports/availability?window=${window}${customerId ? `&customerId=${customerId}` : ''}`
      ),
  });

  const { data: noisyAlerts } = useQuery({
    queryKey: ['report-noisy'],
    queryFn: () => apiFetch<NoisyAlert[]>('/api/v1/reports/noisy-alerts?days=30'),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 8 }} />;
  if (error || !incSummary) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load reports'}
        onRetry={() => refetch()}
      />
    );
  }

  const severityChartData = Object.entries(incSummary.bySeverity).map(([name, count]) => ({
    name,
    count,
  }));

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Operational Reports & SLO</h1>
        <Space>
          <Select
            size="small"
            allowClear
            placeholder="All customers"
            style={{ width: 180 }}
            value={customerId || undefined}
            onChange={(v) => setCustomerId(v ?? '')}
            options={customers?.items.map((c) => ({ label: c.name, value: c.id }))}
          />
          <Select
            size="small"
            value={window}
            style={{ width: 90 }}
            onChange={(v) => setWindow(v)}
            options={[
              { label: '24 h', value: '24h' },
              { label: '7 d', value: '7d' },
              { label: '30 d', value: '30d' },
            ]}
          />
        </Space>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 12, marginBottom: 12 }}>
        <section className="ic-card">
          <h2 className="ic-section-title">Incident Summary ({incSummary.window})</h2>
          <div style={{ display: 'flex', gap: 24, flexWrap: 'wrap', marginBottom: 12 }}>
            <div>
              <div style={{ fontSize: 11, color: '#626F86' }}>TOTAL INCIDENTS</div>
              <strong style={{ fontSize: 20 }}>{incSummary.totalIncidents}</strong>
            </div>
            <div>
              <div style={{ fontSize: 11, color: '#626F86' }}>MEAN / MEDIAN MTTA (n={incSummary.mttaSampleSize})</div>
              <strong style={{ fontSize: 20 }}>
                {incSummary.meanMttaSeconds == null
                  ? 'N/A'
                  : `${incSummary.meanMttaSeconds}s / ${incSummary.medianMttaSeconds}s`}
              </strong>
            </div>
            <div>
              <div style={{ fontSize: 11, color: '#626F86' }}>MEAN / MEDIAN MTTR (n={incSummary.mttrSampleSize})</div>
              <strong style={{ fontSize: 20 }}>
                {incSummary.meanMttrSeconds == null
                  ? 'N/A'
                  : `${incSummary.meanMttrSeconds}s / ${incSummary.medianMttrSeconds}s`}
              </strong>
            </div>
          </div>
          <div style={{ width: '100%', height: 180 }}>
            <ResponsiveContainer>
              <BarChart data={severityChartData}>
                <XAxis dataKey="name" tick={{ fontSize: 11 }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11 }} />
                <ChartTooltip />
                <Bar dataKey="count" fill="#0C66E4" />
              </BarChart>
            </ResponsiveContainer>
          </div>
          <div style={{ fontSize: 11, color: '#626F86', marginTop: 6 }}>{incSummary.method}</div>
        </section>

        <section className="ic-card">
          <h2 className="ic-section-title">Recovery Outcomes & Top Noisy Alerts (30d)</h2>
          <div style={{ display: 'flex', gap: 24, marginBottom: 10 }}>
            <div>
              <div style={{ fontSize: 11, color: '#626F86' }}>TOTAL RECOVERY TASKS</div>
              <strong style={{ fontSize: 20 }}>{recSummary?.totalTasks ?? 0}</strong>
            </div>
            <div>
              <div style={{ fontSize: 11, color: '#626F86' }}>MEAN VERIFIED TIME (n={recSummary?.verifiedSampleSize ?? 0})</div>
              <strong style={{ fontSize: 20 }}>
                {recSummary?.meanVerifiedSeconds == null ? 'N/A' : `${recSummary.meanVerifiedSeconds}s`}
              </strong>
            </div>
          </div>
          <div style={{ marginBottom: 12 }}>
            {recSummary &&
              Object.entries(recSummary.byOutcome).map(([k, v]) => (
                <span key={k} style={{ marginRight: 12, fontSize: 12 }}>
                  <Lozenge value={k} /> <strong>{v}</strong>
                </span>
              ))}
          </div>
          <Table
            size="small"
            pagination={false}
            rowKey="alertName"
            dataSource={noisyAlerts ?? []}
            columns={[
              { title: 'Alert', dataIndex: 'alertName', className: 'ic-mono' },
              { title: 'Events', dataIndex: 'totalEvents', width: 80 },
              { title: 'Services', dataIndex: 'affectedServices', width: 85 },
            ]}
          />
          <div style={{ marginTop: 8 }}>
            <a href="/api/v1/reports/noisy-alerts?days=30&format=csv">
              <Button size="small">Export Noisy Alerts CSV</Button>
            </a>
          </div>
        </section>
      </div>

      <section className="ic-card">
        <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
          <h2 className="ic-section-title" style={{ margin: 0 }}>
            Service Availability & SLO Error Budget ({availability?.window ?? window})
          </h2>
          <a
            href={`/api/v1/reports/availability?window=${window}&format=csv${customerId ? `&customerId=${customerId}` : ''}`}
          >
            <Button size="small">Export Availability CSV</Button>
          </a>
        </div>
        <Table
          size="small"
          pagination={false}
          rowKey="serviceId"
          dataSource={availability?.services ?? []}
          columns={[
            { title: 'Customer', dataIndex: 'customerKey', width: 110 },
            { title: 'Service', dataIndex: 'serviceKey', className: 'ic-mono', width: 150 },
            {
              title: 'Availability %',
              dataIndex: 'availabilityPercent',
              render: (v: number | null) => (v == null ? 'No probe data' : `${v}%`),
            },
            {
              title: 'Data Available',
              dataIndex: 'dataHoursAvailable',
              render: (h: number) => `${h} hours`,
            },
            {
              title: 'SLO Target',
              dataIndex: 'sloTargetPercent',
              render: (v: number | null) => (v == null ? '—' : `${v}%`),
            },
            {
              title: 'Error Budget Remaining',
              dataIndex: 'errorBudgetRemainingPercent',
              render: (v: number | null) => (v == null ? '—' : `${v}%`),
            },
            { title: 'SLO Status', dataIndex: 'sloStatus', render: (s) => <Lozenge value={s} /> },
          ]}
        />
        {availability?.method && (
          <div style={{ marginTop: 8, fontSize: 11, color: '#626F86' }}>{availability.method}</div>
        )}
      </section>
    </div>
  );
};
