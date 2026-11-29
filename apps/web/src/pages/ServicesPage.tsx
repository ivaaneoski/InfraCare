import React from 'react';
import { Skeleton, Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type { MonitoringSummaryDto, PageResponse, ServiceItem } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { ServiceHealthBadge } from '../components/ServiceHealthBadge';

export const ServicesPage: React.FC = () => {
  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['services-all'],
    queryFn: () => apiFetch<PageResponse<ServiceItem>>('/api/v1/services?size=100'),
  });

  const { data: monitoring } = useQuery({
    queryKey: ['monitoring-summary'],
    queryFn: () => apiFetch<MonitoringSummaryDto>('/api/v1/monitoring/summary'),
    refetchInterval: 15000,
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 6 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load services'}
        onRetry={() => refetch()}
      />
    );
  }

  const healthMap = new Map(monitoring?.services.map((s) => [s.serviceId, s]));

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Services</h1>
      </div>
      <div className="ic-card" style={{ padding: 0 }}>
        <Table
          size="small"
          pagination={false}
          rowKey="id"
          dataSource={data.items}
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
            { title: 'Type', dataIndex: 'serviceType', width: 95 },
            {
              title: 'Health',
              width: 135,
              render: (_, row) => (
                <ServiceHealthBadge health={healthMap.get(row.id)?.health ?? 'UNKNOWN'} />
              ),
            },
            { title: 'Check', dataIndex: 'healthCheckType', width: 80 },
            { title: 'Target', dataIndex: 'healthCheckTarget', className: 'ic-mono' },
            { title: 'Criticality', dataIndex: 'criticality', width: 95 },
            { title: 'Owner Team', dataIndex: 'ownerTeam', width: 130 },
          ]}
        />
      </div>
    </div>
  );
};
