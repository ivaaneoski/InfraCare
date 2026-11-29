import React, { useState } from 'react';
import { Input, Select, Skeleton, Space, Table } from 'antd';
import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiFetch } from '../api/client';
import type { PageResponse } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { Lozenge } from '../components/Lozenge';
import { TimeAgo } from '../components/TimeAgo';

interface TicketRow {
  id: string;
  reference: string;
  customerName: string;
  subject: string;
  category: string;
  priority: string;
  status: string;
  updatedAt: string;
}

export const TicketsPage: React.FC = () => {
  const [status, setStatus] = useState<string>('');
  const [q, setQ] = useState('');

  const params = new URLSearchParams();
  if (status) params.set('status', status);
  if (q) params.set('q', q);

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['tickets', params.toString()],
    queryFn: () => apiFetch<PageResponse<TicketRow>>(`/api/v1/tickets?${params.toString()}`),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 6 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load tickets'}
        onRetry={() => refetch()}
      />
    );
  }

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Support Tickets</h1>
      </div>

      <div className="ic-card" style={{ marginBottom: 12 }}>
        <Space size="small">
          <Select
            size="small"
            allowClear
            placeholder="Status"
            style={{ width: 170 }}
            value={status || undefined}
            onChange={(v) => setStatus(v ?? '')}
            options={['NEW', 'IN_PROGRESS', 'WAITING_ON_CUSTOMER', 'RESOLVED', 'CLOSED'].map((s) => ({
              label: s,
              value: s,
            }))}
          />
          <Input
            size="small"
            placeholder="Full-text search..."
            style={{ width: 240 }}
            value={q}
            onChange={(e) => setQ(e.target.value)}
            allowClear
          />
        </Space>
      </div>

      <div className="ic-card" style={{ padding: 0 }}>
        <Table
          size="small"
          rowKey="id"
          dataSource={data.items}
          columns={[
            {
              title: 'Key',
              dataIndex: 'reference',
              width: 100,
              render: (r: string, row) => (
                <Link to={`/tickets/${row.id}`} className="ic-mono">
                  {r}
                </Link>
              ),
            },
            {
              title: 'Subject',
              dataIndex: 'subject',
              render: (s: string, row) => <Link to={`/tickets/${row.id}`}>{s}</Link>,
            },
            { title: 'Customer', dataIndex: 'customerName', width: 170 },
            { title: 'Category', dataIndex: 'category', width: 140 },
            { title: 'Priority', dataIndex: 'priority', width: 80 },
            { title: 'Status', dataIndex: 'status', width: 150, render: (s) => <Lozenge value={s} /> },
            { title: 'Updated', dataIndex: 'updatedAt', width: 120, render: (d) => <TimeAgo value={d} /> },
          ]}
        />
      </div>
    </div>
  );
};
