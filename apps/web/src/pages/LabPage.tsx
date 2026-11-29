import React, { useState } from 'react';
import { Alert, Button, Modal, Skeleton, Space, Table, message } from 'antd';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch, ApiError } from '../api/client';
import { ErrorBanner } from '../components/ErrorBanner';
import { Lozenge } from '../components/Lozenge';

interface Scenario {
  id: string;
  name: string;
  customerKey: string;
  serviceKey: string;
  description: string;
  autoExpiresIn: string;
  state: string;
}

export const LabPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [confirmAction, setConfirmAction] = useState<{
    scenario: Scenario;
    mode: 'inject' | 'reset';
  } | null>(null);
  const [busy, setBusy] = useState(false);

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['lab-scenarios'],
    queryFn: () => apiFetch<Scenario[]>('/api/v1/lab/scenarios'),
    refetchInterval: 10000,
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 5 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Lab mode unavailable'}
        onRetry={() => refetch()}
      />
    );
  }

  const execute = async () => {
    if (!confirmAction) return;
    setBusy(true);
    try {
      await apiFetch(
        `/api/v1/lab/scenarios/${confirmAction.scenario.id}/${confirmAction.mode}`,
        { method: 'POST' }
      );
      message.success(
        `Scenario ${confirmAction.scenario.id} ${confirmAction.mode} triggered`
      );
      setConfirmAction(null);
      queryClient.invalidateQueries({ queryKey: ['lab-scenarios'] });
    } catch (err) {
      message.error(err instanceof ApiError ? err.detail : 'Lab action failed');
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Lab Control</h1>
      </div>

      <Alert
        type="warning"
        showIcon
        style={{ marginBottom: 12, borderRadius: 3 }}
        message="Lab mode enabled — actions affect only disposable lab containers carrying label infracare.lab=true."
      />

      <div className="ic-card" style={{ padding: 0 }}>
        <Table
          size="small"
          pagination={false}
          rowKey="id"
          dataSource={data}
          columns={[
            { title: 'ID', dataIndex: 'id', width: 55, className: 'ic-mono' },
            { title: 'Name', dataIndex: 'name', width: 220 },
            { title: 'Customer', dataIndex: 'customerKey', width: 110 },
            { title: 'Service', dataIndex: 'serviceKey', width: 140, className: 'ic-mono' },
            { title: 'What it does', dataIndex: 'description' },
            { title: 'Auto-expires in', dataIndex: 'autoExpiresIn', width: 140 },
            { title: 'State', dataIndex: 'state', width: 120, render: (s) => <Lozenge value={s} /> },
            {
              title: 'Actions',
              width: 150,
              render: (_, row) => (
                <Space size="small">
                  <Button
                    size="small"
                    danger
                    onClick={() => setConfirmAction({ scenario: row, mode: 'inject' })}
                  >
                    Inject
                  </Button>
                  <Button
                    size="small"
                    onClick={() => setConfirmAction({ scenario: row, mode: 'reset' })}
                  >
                    Reset
                  </Button>
                </Space>
              ),
            },
          ]}
        />
      </div>

      <Modal
        title={
          confirmAction
            ? `Confirm ${confirmAction.mode} for Scenario ${confirmAction.scenario.id}`
            : ''
        }
        open={Boolean(confirmAction)}
        onCancel={() => setConfirmAction(null)}
        onOk={execute}
        confirmLoading={busy}
        okText={confirmAction?.mode === 'inject' ? 'Inject fault' : 'Reset'}
        okButtonProps={{ danger: confirmAction?.mode === 'inject' }}
      >
        {confirmAction && (
          <div>
            <p>
              <strong>Target customer:</strong> {confirmAction.scenario.customerKey}
            </p>
            <p>
              <strong>Target service:</strong>{' '}
              <span className="ic-mono">{confirmAction.scenario.serviceKey}</span>
            </p>
            <p>{confirmAction.scenario.description}</p>
          </div>
        )}
      </Modal>
    </div>
  );
};
