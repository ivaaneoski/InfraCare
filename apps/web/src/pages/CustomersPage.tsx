import React from 'react';
import { Skeleton, Table, Tag } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type { Customer, MonitoringSummaryDto, PageResponse } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';

export const CustomersPage: React.FC = () => {
  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['customers-all'],
    queryFn: () => apiFetch<PageResponse<Customer>>('/api/v1/customers?size=100'),
  });

  const { data: monitoring } = useQuery({
    queryKey: ['monitoring-summary'],
    queryFn: () => apiFetch<MonitoringSummaryDto>('/api/v1/monitoring/summary'),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 5 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load customers'}
        onRetry={() => refetch()}
      />
    );
  }

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Customers</h1>
      </div>
      <div className="ic-card" style={{ padding: 0 }}>
        <Table
          size="small"
          pagination={false}
          rowKey="id"
          dataSource={data.items}
          columns={[
            {
              title: 'Key',
              dataIndex: 'customerKey',
              width: 120,
              render: (k: string, row) => (
                <Link to={`/customers/${row.id}`} className="ic-mono">
                  {k}
                </Link>
              ),
            },
            {
              title: 'Name',
              dataIndex: 'name',
              render: (n: string, row) => <Link to={`/customers/${row.id}`}>{n}</Link>,
            },
            { title: 'Kind', dataIndex: 'kind', width: 100 },
            {
              title: 'Services',
              width: 180,
              render: (_, row) => {
                const svcs = monitoring?.services.filter((s) => s.customerId === row.id) ?? [];
                const healthy = svcs.filter((s) => s.health === 'HEALTHY').length;
                return `${healthy} / ${svcs.length} healthy`;
              },
            },
            {
              title: 'Status',
              dataIndex: 'status',
              width: 100,
              render: (s: string) => <Tag color={s === 'ACTIVE' ? 'green' : 'default'}>{s}</Tag>,
            },
            {
              title: 'Description',
              dataIndex: 'description',
              ellipsis: true,
            },
          ]}
        />
      </div>
    </div>
  );
};
