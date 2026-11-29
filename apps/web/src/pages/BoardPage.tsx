import React, { useState } from 'react';
import { Skeleton, message } from 'antd';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { apiFetch, ApiError } from '../api/client';
import type { Incident, IncidentStatus, PageResponse } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { SeverityIcon } from '../components/SeverityIcon';
import { SlaBadge } from '../components/SlaBadge';

const COLUMNS: Array<{ status: IncidentStatus; label: string; systemOnly?: boolean }> = [
  { status: 'OPEN', label: 'OPEN' },
  { status: 'ACKNOWLEDGED', label: 'ACKNOWLEDGED' },
  { status: 'INVESTIGATING', label: 'INVESTIGATING' },
  { status: 'AWAITING_APPROVAL', label: 'AWAITING APPROVAL', systemOnly: true },
  { status: 'RECOVERING', label: 'RECOVERING', systemOnly: true },
  { status: 'RESOLVED', label: 'RESOLVED' },
];

export const BoardPage: React.FC = () => {
  const queryClient = useQueryClient();
  const [draggingId, setDraggingId] = useState<string | null>(null);

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['incidents-board'],
    queryFn: () => apiFetch<PageResponse<Incident>>('/api/v1/incidents?size=100'),
    refetchInterval: 15000,
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 8 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load incident board'}
        onRetry={() => refetch()}
      />
    );
  }

  const handleDrop = async (targetStatus: IncidentStatus) => {
    if (!draggingId) return;
    const card = data.items.find((i) => i.id === draggingId);
    setDraggingId(null);
    if (!card || card.status === targetStatus) return;

    try {
      await apiFetch(`/api/v1/incidents/${card.id}/transition`, {
        method: 'POST',
        body: JSON.stringify({ targetStatus }),
      });
      message.success(`Moved ${card.reference} to ${targetStatus}`);
      queryClient.invalidateQueries({ queryKey: ['incidents-board'] });
      queryClient.invalidateQueries({ queryKey: ['incidents'] });
    } catch (err) {
      message.error(err instanceof ApiError ? err.detail : 'Transition rejected by server');
    }
  };

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Incident Board</h1>
      </div>

      <div
        style={{
          display: 'grid',
          gridTemplateColumns: 'repeat(6, minmax(200px, 1fr))',
          gap: 10,
          overflowX: 'auto',
          alignItems: 'start',
        }}
      >
        {COLUMNS.map((col) => {
          const cards = data.items.filter((i) => i.status === col.status);
          return (
            <div
              key={col.status}
              onDragOver={(e) => {
                if (!col.systemOnly) e.preventDefault();
              }}
              onDrop={() => {
                if (!col.systemOnly) handleDrop(col.status);
              }}
              style={{
                background: col.systemOnly ? '#F1F2F4' : '#EBECF0',
                borderRadius: 3,
                padding: 8,
                minHeight: 420,
              }}
            >
              <div
                style={{
                  fontSize: 11,
                  fontWeight: 700,
                  color: '#44546F',
                  marginBottom: 8,
                  display: 'flex',
                  justifyContent: 'space-between',
                }}
              >
                <span>{col.label}</span>
                <span>{cards.length}</span>
              </div>
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
                {cards.map((card) => (
                  <div
                    key={card.id}
                    draggable
                    onDragStart={() => setDraggingId(card.id)}
                    style={{
                      background: '#FFFFFF',
                      border: '1px solid #DCDFE4',
                      borderRadius: 3,
                      padding: '8px 10px',
                      cursor: 'grab',
                    }}
                  >
                    <div style={{ display: 'flex', justifyContent: 'space-between', marginBottom: 4 }}>
                      <Link to={`/incidents/${card.id}`} className="ic-mono">
                        {card.reference}
                      </Link>
                      <SeverityIcon severity={card.severity} showLabel={false} />
                    </div>
                    <div style={{ fontSize: 13, fontWeight: 500, marginBottom: 6 }}>
                      {card.title}
                    </div>
                    <div style={{ fontSize: 11, color: '#626F86', marginBottom: 4 }}>
                      {card.customerKey} · {card.serviceKey}
                    </div>
                    <SlaBadge
                      state={card.resolveSlaState}
                      remainingSeconds={card.resolveRemainingSeconds}
                    />
                  </div>
                ))}
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
};
