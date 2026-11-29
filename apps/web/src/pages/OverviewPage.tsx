import React from 'react';
import { Skeleton, Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type { OverviewResponse, RecoveryTask, Severity } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { ServiceHealthBadge } from '../components/ServiceHealthBadge';
import { SeverityIcon } from '../components/SeverityIcon';
import { SlaBadge } from '../components/SlaBadge';
import { TimeAgo } from '../components/TimeAgo';
import { Lozenge } from '../components/Lozenge';

export const OverviewPage: React.FC = () => {
  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['overview'],
    queryFn: () => apiFetch<OverviewResponse>('/api/v1/overview'),
    refetchInterval: 15000,
  });

  const { data: pendingApprovals } = useQuery({
    queryKey: ['pending-approvals'],
    queryFn: () => apiFetch<RecoveryTask[]>('/api/v1/recovery-requests/pending'),
    refetchInterval: 15000,
  });

  if (isLoading) {
    return <Skeleton active paragraph={{ rows: 8 }} />;
  }
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load overview'}
        onRetry={() => refetch()}
      />
    );
  }

  const severities: Severity[] = ['CRITICAL', 'HIGH', 'MEDIUM', 'LOW', 'INFO'];
  const maxSeverityCount = Math.max(
    1,
    ...severities.map((s) => data.openIncidentsBySeverity[s] ?? 0)
  );

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Overview</h1>
      </div>

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(auto-fit, minmax(380px, 1fr))',
          gap: 12,
        }}
      >
        <section className="ic-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
            <h2 className="ic-section-title">Service health</h2>
            <Link to="/services" style={{ fontSize: 12 }}>
              Open
            </Link>
          </div>
          <div style={{ display: 'flex', gap: 12, flexWrap: 'wrap', marginBottom: 10 }}>
            <span>Healthy: <strong>{data.serviceHealthCounts.HEALTHY ?? 0}</strong></span>
            <span>Degraded: <strong>{data.serviceHealthCounts.DEGRADED ?? 0}</strong></span>
            <span>Unavailable: <strong>{data.serviceHealthCounts.UNAVAILABLE ?? 0}</strong></span>
            <span>Maintenance: <strong>{data.serviceHealthCounts.MAINTENANCE ?? 0}</strong></span>
          </div>
          <Table
            size="small"
            pagination={false}
            rowKey="serviceId"
            dataSource={data.services}
            columns={[
              {
                title: 'Customer',
                dataIndex: 'customerKey',
                render: (val: string, row) => (
                  <Link to={`/customers/${row.customerId}`}>{val}</Link>
                ),
              },
              {
                title: 'Service',
                dataIndex: 'serviceKey',
                render: (val: string, row) => (
                  <Link to={`/services/${row.serviceId}`} className="ic-mono">
                    {val}
                  </Link>
                ),
              },
              {
                title: 'Health',
                dataIndex: 'health',
                render: (h) => <ServiceHealthBadge health={h} />,
              },
              {
                title: 'Latency',
                dataIndex: 'lastLatencyMs',
                render: (ms: number | null) => (ms == null ? '—' : `${ms} ms`),
              },
            ]}
          />
        </section>

        <section className="ic-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
            <h2 className="ic-section-title">Open incidents by severity</h2>
            <Link to="/incidents?activeOnly=true" style={{ fontSize: 12 }}>
              Open
            </Link>
          </div>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 8, marginBottom: 16 }}>
            {severities.map((sev) => {
              const count = data.openIncidentsBySeverity[sev] ?? 0;
              const pct = Math.round((count / maxSeverityCount) * 100);
              return (
                <div
                  key={sev}
                  style={{ display: 'grid', gridTemplateColumns: '96px 1fr 32px', gap: 8, alignItems: 'center' }}
                >
                  <SeverityIcon severity={sev} />
                  <div style={{ height: 8, background: '#EBECF0', borderRadius: 3 }}>
                    <div
                      style={{
                        width: `${pct}%`,
                        height: '100%',
                        background: sev === 'CRITICAL' || sev === 'HIGH' ? '#C9372C' : '#0C66E4',
                        borderRadius: 3,
                      }}
                    />
                  </div>
                  <strong style={{ textAlign: 'right', fontSize: 12 }}>{count}</strong>
                </div>
              );
            })}
          </div>

          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
            <h2 className="ic-section-title">Awaiting approval ({data.awaitingApprovalCount})</h2>
            <Link to="/incidents?status=AWAITING_APPROVAL" style={{ fontSize: 12 }}>
              Open
            </Link>
          </div>
          {!pendingApprovals || pendingApprovals.length === 0 ? (
            <div style={{ color: '#626F86', fontSize: 12 }}>No recovery requests awaiting approval.</div>
          ) : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              {pendingApprovals.map((task) => (
                <div
                  key={task.id}
                  style={{
                    display: 'flex',
                    justifyContent: 'space-between',
                    alignItems: 'center',
                    padding: '4px 0',
                    borderBottom: '1px solid #F1F2F4',
                  }}
                >
                  <span>
                    <Link to={`/incidents/${task.incidentId}`} className="ic-mono">
                      {task.reference}
                    </Link>{' '}
                    — {task.actionId}
                  </span>
                  <Lozenge value={task.status} />
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="ic-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
            <h2 className="ic-section-title">SLA at risk or breached</h2>
            <Link to="/incidents?activeOnly=true" style={{ fontSize: 12 }}>
              Open
            </Link>
          </div>
          {data.slaAtRiskOrBreached.length === 0 ? (
            <div style={{ color: '#626F86', fontSize: 12 }}>No active incidents at SLA risk or breached.</div>
          ) : (
            <Table
              size="small"
              pagination={false}
              rowKey="id"
              dataSource={data.slaAtRiskOrBreached}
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
                { title: 'Summary', dataIndex: 'title', ellipsis: true },
                {
                  title: 'Resolve SLA',
                  render: (_, row) => (
                    <SlaBadge state={row.resolveState} remainingSeconds={row.resolveRemainingSeconds} />
                  ),
                },
              ]}
            />
          )}
        </section>

        <section className="ic-card">
          <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 8 }}>
            <h2 className="ic-section-title">Monitoring pipeline</h2>
            <Link to="/reports" style={{ fontSize: 12 }}>
              Open
            </Link>
          </div>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap', marginBottom: 12 }}>
            <Tag color={data.pipelineStatus.prometheusUp ? 'green' : 'red'}>
              Prometheus: {data.pipelineStatus.prometheusUp ? 'UP' : 'DOWN'}
            </Tag>
            <Tag color={data.pipelineStatus.alertmanagerUp ? 'green' : 'red'}>
              Alertmanager: {data.pipelineStatus.alertmanagerUp ? 'UP' : 'DOWN'}
            </Tag>
            <Tag color={data.pipelineStatus.degraded ? 'orange' : 'green'}>
              Heartbeat age:{' '}
              {data.pipelineStatus.heartbeatAgeSeconds < 0
                ? 'pending'
                : `${data.pipelineStatus.heartbeatAgeSeconds}s`}
            </Tag>
          </div>

          <h2 className="ic-section-title">Recent activity</h2>
          <div style={{ display: 'flex', flexDirection: 'column', gap: 4 }}>
            {data.recentActivity.slice(0, 10).map((ev) => (
              <div
                key={ev.id}
                style={{
                  display: 'flex',
                  justifyContent: 'space-between',
                  fontSize: 12,
                  padding: '2px 0',
                  borderBottom: '1px solid #F1F2F4',
                }}
              >
                <span>
                  <strong>{ev.actorId}</strong> · {ev.eventType.replace(/_/g, ' ').toLowerCase()}
                  {ev.incidentId && (
                    <>
                      {' '}
                      (<Link to={`/incidents/${ev.incidentId}`}>view</Link>)
                    </>
                  )}
                </span>
                <TimeAgo value={ev.occurredAt} />
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
};
