import React, { useState } from 'react';
import { Breadcrumb, Button, Input, Select, Skeleton, Space, message } from 'antd';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { apiFetch, ApiError } from '../api/client';
import { useAuth } from '../app/AuthContext';
import { ErrorBanner } from '../components/ErrorBanner';
import { KeyValueList } from '../components/KeyValueList';
import { Lozenge } from '../components/Lozenge';
import { TimeAgo } from '../components/TimeAgo';

interface TicketDetailResponse {
  ticket: {
    id: string;
    reference: string;
    customerName: string;
    subject: string;
    description: string;
    category: string;
    priority: string;
    status: string;
    resolutionNotes: string | null;
    createdAt: string;
    updatedAt: string;
  };
  notes: Array<{ id: string; authorId: string; body: string; createdAt: string }>;
  linkedIncidentIds: string[];
}

export const TicketDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { hasAtLeast } = useAuth();
  const queryClient = useQueryClient();
  const [noteBody, setNoteBody] = useState('');

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['ticket', id],
    queryFn: () => apiFetch<TicketDetailResponse>(`/api/v1/tickets/${id}`),
    enabled: Boolean(id),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 7 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load ticket'}
        onRetry={() => refetch()}
      />
    );
  }

  const updateStatus = async (status: string) => {
    try {
      await apiFetch(`/api/v1/tickets/${id}`, {
        method: 'PATCH',
        body: JSON.stringify({ status }),
      });
      message.success(`Ticket updated to ${status}`);
      queryClient.invalidateQueries({ queryKey: ['ticket', id] });
    } catch (err) {
      message.error(err instanceof ApiError ? err.detail : 'Failed to update ticket');
    }
  };

  const addNote = async () => {
    if (!noteBody.trim()) return;
    try {
      await apiFetch(`/api/v1/tickets/${id}/notes`, {
        method: 'POST',
        body: JSON.stringify({ body: noteBody }),
      });
      setNoteBody('');
      message.success('Note added');
      queryClient.invalidateQueries({ queryKey: ['ticket', id] });
    } catch (err) {
      message.error(err instanceof ApiError ? err.detail : 'Failed to add note');
    }
  };

  const t = data.ticket;

  return (
    <div>
      <Breadcrumb
        style={{ marginBottom: 8, fontSize: 12 }}
        items={[
          { title: <Link to="/tickets">Tickets</Link> },
          { title: <span className="ic-mono">{t.reference}</span> },
        ]}
      />
      <div className="ic-page-header">
        <h1 className="ic-page-title">{t.subject}</h1>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 310px', gap: 16, alignItems: 'start' }}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <section className="ic-card">
            <h2 className="ic-section-title">Description</h2>
            <div style={{ whiteSpace: 'pre-wrap' }}>{t.description}</div>
          </section>

          <section className="ic-card">
            <h2 className="ic-section-title">Notes ({data.notes.length})</h2>
            {hasAtLeast('ENGINEER') && (
              <Space.Compact style={{ width: '100%', marginBottom: 10 }}>
                <Input
                  size="small"
                  placeholder="Add ticket note..."
                  value={noteBody}
                  onChange={(e) => setNoteBody(e.target.value)}
                />
                <Button size="small" type="primary" onClick={addNote}>
                  Add note
                </Button>
              </Space.Compact>
            )}
            {data.notes.map((n) => (
              <div
                key={n.id}
                style={{ padding: '6px 0', borderBottom: '1px solid #F1F2F4', fontSize: 13 }}
              >
                <div>{n.body}</div>
                <TimeAgo value={n.createdAt} />
              </div>
            ))}
          </section>
        </div>

        <aside className="ic-card">
          <h2 className="ic-section-title">Details</h2>
          <KeyValueList
            rows={[
              {
                label: 'Status',
                value: hasAtLeast('ENGINEER') ? (
                  <Select
                    size="small"
                    value={t.status}
                    style={{ width: '100%' }}
                    onChange={updateStatus}
                    options={[
                      'NEW',
                      'IN_PROGRESS',
                      'WAITING_ON_CUSTOMER',
                      'RESOLVED',
                      'CLOSED',
                    ].map((s) => ({ label: s, value: s }))}
                  />
                ) : (
                  <Lozenge value={t.status} />
                ),
              },
              { label: 'Priority', value: t.priority },
              { label: 'Category', value: t.category },
              { label: 'Customer', value: t.customerName },
              {
                label: 'Incidents',
                value: data.linkedIncidentIds.length
                  ? data.linkedIncidentIds.map((iid) => (
                      <div key={iid}>
                        <Link to={`/incidents/${iid}`} className="ic-mono">
                          {iid.slice(0, 8)}
                        </Link>
                      </div>
                    ))
                  : 'None',
              },
              { label: 'Created', value: <TimeAgo value={t.createdAt} showAbsolute /> },
            ]}
          />
        </aside>
      </div>
    </div>
  );
};
