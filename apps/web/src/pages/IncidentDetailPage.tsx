import React, { useState } from 'react';
import {
  Alert,
  Breadcrumb,
  Button,
  Checkbox,
  Dropdown,
  Input,
  Modal,
  Select,
  Skeleton,
  Space,
  Tabs,
  Tooltip,
  message,
} from 'antd';
import { DownOutlined, ReloadOutlined } from '@ant-design/icons';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Link, useParams } from 'react-router-dom';
import { apiFetch, ApiError } from '../api/client';
import { useAuth } from '../app/AuthContext';
import type {
  DiagnosticReport,
  Incident,
  IncidentStatus,
  Priority,
  RecoveryAction,
  RecoveryTask,
  UserSummary,
} from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { KeyValueList } from '../components/KeyValueList';
import { Lozenge } from '../components/Lozenge';
import { SeverityIcon } from '../components/SeverityIcon';
import { SlaBadge } from '../components/SlaBadge';
import { TimeAgo } from '../components/TimeAgo';

interface TimelineEntry {
  kind: string;
  occurredAt: string;
  actorType: string;
  actorId: string;
  eventType: string;
  details: Record<string, unknown>;
}

interface ImpactResponse {
  upstreamCauses: Incident[];
  downstreamServices: Array<{ id: string; serviceKey: string; name: string }>;
  downstreamIncidents: Incident[];
}

interface ReviewResponse {
  id: string;
  draftMarkdown: string;
  impact: string | null;
  rootCause: string | null;
  wentWell: string | null;
  improvements: string | null;
  actionItems: string[];
  status: string;
}

const ALLOWED_MANUAL: Record<IncidentStatus, IncidentStatus[]> = {
  OPEN: ['ACKNOWLEDGED', 'INVESTIGATING', 'CLOSED'],
  ACKNOWLEDGED: ['INVESTIGATING', 'CLOSED'],
  INVESTIGATING: ['ACKNOWLEDGED', 'CLOSED'],
  AWAITING_APPROVAL: [],
  RECOVERING: [],
  RESOLVED: ['OPEN', 'CLOSED'],
  CLOSED: [],
};

export const IncidentDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { user, hasAtLeast } = useAuth();
  const queryClient = useQueryClient();

  const [commentText, setCommentText] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [recoveryModalOpen, setRecoveryModalOpen] = useState(false);
  const [selectedActionId, setSelectedActionId] = useState<string | null>(null);
  const [recoveryReason, setRecoveryReason] = useState('');
  const [closeModalTarget, setCloseModalTarget] = useState<IncidentStatus | null>(null);
  const [resolutionNotes, setResolutionNotes] = useState('');
  const [activityTab, setActivityTab] = useState('all');
  const [pirModalOpen, setPirModalOpen] = useState(false);
  const [pirImpact, setPirImpact] = useState('');
  const [pirRootCause, setPirRootCause] = useState('');
  const [pirWentWell, setPirWentWell] = useState('');
  const [pirImprovements, setPirImprovements] = useState('');

  const { data: incident, isLoading, error, refetch } = useQuery({
    queryKey: ['incident', id],
    queryFn: () => apiFetch<Incident>(`/api/v1/incidents/${id}`),
    enabled: Boolean(id),
    refetchInterval: 15000,
  });

  const { data: diagnostics, isFetching: diagFetching } = useQuery({
    queryKey: ['diagnostics', id],
    queryFn: () => apiFetch<DiagnosticReport>(`/api/v1/incidents/${id}/diagnostics`),
    enabled: Boolean(id),
  });

  const { data: impact } = useQuery({
    queryKey: ['impact', id],
    queryFn: () => apiFetch<ImpactResponse>(`/api/v1/incidents/${id}/impact`),
    enabled: Boolean(id),
  });

  const { data: tasks } = useQuery({
    queryKey: ['recovery-tasks', id],
    queryFn: () => apiFetch<RecoveryTask[]>(`/api/v1/incidents/${id}/recovery-requests`),
    enabled: Boolean(id),
    refetchInterval: 5000,
  });

  const { data: actions } = useQuery({
    queryKey: ['recovery-actions'],
    queryFn: () => apiFetch<RecoveryAction[]>('/api/v1/recovery/actions'),
  });

  const { data: timeline } = useQuery({
    queryKey: ['timeline', id],
    queryFn: () => apiFetch<TimelineEntry[]>(`/api/v1/incidents/${id}/timeline`),
    enabled: Boolean(id),
    refetchInterval: 15000,
  });

  const { data: assignees } = useQuery({
    queryKey: ['assignees'],
    queryFn: () => apiFetch<UserSummary[]>('/api/v1/auth/assignees'),
  });

  const { data: review } = useQuery({
    queryKey: ['pir', id],
    queryFn: () => apiFetch<ReviewResponse>(`/api/v1/incidents/${id}/review`),
    enabled: Boolean(id) && pirModalOpen,
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 10 }} />;
  if (error || !incident) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load incident'}
        onRetry={() => refetch()}
      />
    );
  }

  const refreshAll = () => {
    queryClient.invalidateQueries({ queryKey: ['incident', id] });
    queryClient.invalidateQueries({ queryKey: ['timeline', id] });
    queryClient.invalidateQueries({ queryKey: ['recovery-tasks', id] });
    queryClient.invalidateQueries({ queryKey: ['diagnostics', id] });
    queryClient.invalidateQueries({ queryKey: ['overview'] });
  };

  const runAction = async (fn: () => Promise<unknown>, successMsg: string) => {
    setSubmitting(true);
    try {
      await fn();
      message.success(successMsg);
      refreshAll();
    } catch (err) {
      message.error(err instanceof ApiError ? err.detail : 'Action failed');
    } finally {
      setSubmitting(false);
    }
  };

  const compatibleActions =
    actions?.filter((a) => Boolean(a.targets[incident.serviceKey])) ?? [];
  const chosenAction = compatibleActions.find((a) => a.id === selectedActionId) ?? compatibleActions[0];
  const canRequestRecovery =
    hasAtLeast('ENGINEER') &&
    (incident.status === 'ACKNOWLEDGED' || incident.status === 'INVESTIGATING') &&
    compatibleActions.length > 0;

  const manualTargets = ALLOWED_MANUAL[incident.status] ?? [];
  const filteredTimeline = (timeline ?? []).filter((item) => {
    if (activityTab === 'comments') return item.kind === 'COMMENT';
    if (activityTab === 'history') return item.kind === 'AUDIT';
    if (activityTab === 'recovery') return item.eventType.includes('RECOVERY');
    return true;
  });

  return (
    <div>
      <Breadcrumb
        style={{ marginBottom: 8, fontSize: 12 }}
        items={[
          { title: <Link to="/incidents">Incidents</Link> },
          { title: <span className="ic-mono">{incident.reference}</span> },
        ]}
      />

      <div className="ic-page-header" style={{ flexWrap: 'wrap' }}>
        <h1 className="ic-page-title">{incident.title}</h1>
        <Space wrap size="small">
          <Tooltip
            title={
              !hasAtLeast('ENGINEER')
                ? 'Requires ENGINEER role or higher'
                : incident.status !== 'OPEN'
                  ? 'Already acknowledged or past OPEN'
                  : undefined
            }
          >
            <Button
              size="small"
              disabled={!hasAtLeast('ENGINEER') || incident.status !== 'OPEN' || submitting}
              onClick={() =>
                runAction(
                  () =>
                    apiFetch(`/api/v1/incidents/${incident.id}/acknowledge`, { method: 'POST' }),
                  `Incident ${incident.reference} acknowledged`
                )
              }
            >
              Acknowledge
            </Button>
          </Tooltip>

          <Button
            size="small"
            disabled={!hasAtLeast('ENGINEER') || submitting}
            onClick={() =>
              runAction(
                () =>
                  apiFetch(`/api/v1/incidents/${incident.id}/assign`, {
                    method: 'POST',
                    body: JSON.stringify({ assigneeId: user?.id ?? null }),
                  }),
                `Assigned ${incident.reference} to ${user?.username}`
              )
            }
          >
            Assign to me
          </Button>

          <Dropdown
            disabled={!hasAtLeast('ENGINEER') || manualTargets.length === 0 || submitting}
            menu={{
              items: manualTargets.map((target) => ({
                key: target,
                label: target,
                onClick: () => {
                  if (target === 'CLOSED') {
                    setCloseModalTarget(target);
                  } else {
                    runAction(
                      () =>
                        apiFetch(`/api/v1/incidents/${incident.id}/transition`, {
                          method: 'POST',
                          body: JSON.stringify({ targetStatus: target }),
                        }),
                      `Transitioned to ${target}`
                    );
                  }
                },
              })),
            }}
          >
            <Button size="small">
              Transition <DownOutlined />
            </Button>
          </Dropdown>

          <Tooltip
            title={
              !hasAtLeast('ENGINEER')
                ? 'Requires ENGINEER role'
                : compatibleActions.length === 0
                  ? 'No allowlisted recovery action for this service'
                  : incident.status !== 'ACKNOWLEDGED' && incident.status !== 'INVESTIGATING'
                    ? 'Acknowledge or investigate incident before requesting recovery'
                    : undefined
            }
          >
            <Button
              size="small"
              type="primary"
              disabled={!canRequestRecovery || submitting}
              onClick={() => {
                setSelectedActionId(compatibleActions[0]?.id ?? null);
                setRecoveryModalOpen(true);
              }}
            >
              Request recovery
            </Button>
          </Tooltip>

          {(incident.status === 'RESOLVED' || incident.status === 'CLOSED') && (
            <Button
              size="small"
              onClick={() => {
                setPirModalOpen(true);
              }}
            >
              Post-incident review
            </Button>
          )}
        </Space>
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '1fr 330px', gap: 16, alignItems: 'start' }}>
        <div style={{ display: 'flex', flexDirection: 'column', gap: 12 }}>
          <section className="ic-card">
            <h2 className="ic-section-title">Description</h2>
            <div style={{ color: '#172B4D', whiteSpace: 'pre-wrap' }}>
              {incident.description || 'No description provided.'}
            </div>
          </section>

          <section className="ic-card">
            <h2 className="ic-section-title">Impact</h2>
            {impact && impact.upstreamCauses.length > 0 ? (
              <Alert
                type="warning"
                showIcon
                style={{ marginBottom: 8, borderRadius: 3 }}
                message="Upstream cause detected"
                description={
                  <div>
                    Resolve upstream incident first:{' '}
                    {impact.upstreamCauses.map((up) => (
                      <Link key={up.id} to={`/incidents/${up.id}`} className="ic-mono">
                        {up.reference} ({up.serviceKey})
                      </Link>
                    ))}
                  </div>
                }
              />
            ) : (
              <div style={{ fontSize: 13, color: '#44546F' }}>
                Upstream cause: none · Downstream services affected:{' '}
                {impact?.downstreamServices.length
                  ? impact.downstreamServices.map((s) => s.serviceKey).join(', ')
                  : 'none'}
              </div>
            )}
          </section>

          <section className="ic-card">
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
              <h2 className="ic-section-title" style={{ margin: 0 }}>
                Diagnostics · {diagnostics?.runbookTitle ?? 'Loading...'}
              </h2>
              <Button
                size="small"
                icon={<ReloadOutlined />}
                loading={diagFetching}
                disabled={!hasAtLeast('ENGINEER')}
                onClick={() =>
                  runAction(
                    () => apiFetch(`/api/v1/incidents/${incident.id}/diagnostics/refresh`, { method: 'POST' }),
                    'Diagnostic snapshot refreshed'
                  )
                }
              >
                Refresh
              </Button>
            </div>

            {diagnostics?.items.length ? (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 6, marginBottom: 12 }}>
                {diagnostics.items.map((item) => (
                  <div
                    key={item.id}
                    style={{
                      display: 'grid',
                      gridTemplateColumns: '100px 1fr',
                      gap: 10,
                      alignItems: 'center',
                      padding: '4px 0',
                      borderBottom: '1px solid #F1F2F4',
                    }}
                  >
                    <Lozenge value={item.classification} />
                    <span style={{ fontSize: 13 }}>
                      {item.text}{' '}
                      {item.ruleId && (
                        <span className="ic-mono" style={{ color: '#626F86' }}>
                          ({item.ruleId})
                        </span>
                      )}
                    </span>
                  </div>
                ))}
              </div>
            ) : (
              <div style={{ color: '#626F86', fontSize: 12, marginBottom: 10 }}>
                No diagnostic findings recorded yet.
              </div>
            )}

            {diagnostics?.snapshots?.logs &&
              typeof diagnostics.snapshots.logs.log_tail === 'string' &&
              diagnostics.snapshots.logs.log_tail.length > 0 && (
                <div style={{ marginBottom: 10 }}>
                  <div style={{ fontSize: 12, fontWeight: 600, marginBottom: 4 }}>
                    Redacted container log tail
                  </div>
                  <pre
                    className="ic-mono"
                    style={{
                      background: '#F7F8F9',
                      border: '1px solid #DCDFE4',
                      padding: 8,
                      borderRadius: 3,
                      maxHeight: 160,
                      overflow: 'auto',
                      margin: 0,
                    }}
                  >
                    {diagnostics.snapshots.logs.log_tail}
                  </pre>
                </div>
              )}

            {diagnostics?.checklist.length ? (
              <div>
                <div style={{ fontSize: 12, fontWeight: 600, marginBottom: 4 }}>
                  Runbook checklist
                </div>
                <div style={{ display: 'flex', flexDirection: 'column', gap: 3 }}>
                  {diagnostics.checklist.map((step) => (
                    <Checkbox key={step} style={{ fontSize: 12 }}>
                      {step}
                    </Checkbox>
                  ))}
                </div>
              </div>
            ) : null}
          </section>

          <section className="ic-card">
            <h2 className="ic-section-title">Recovery</h2>
            {!tasks || tasks.length === 0 ? (
              <div style={{ color: '#626F86', fontSize: 12 }}>No recovery tasks for this incident.</div>
            ) : (
              <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
                {tasks
                  .filter((t) => t.taskType === 'RECOVERY_ACTION')
                  .map((task) => {
                    const isSelf = task.requestedBy === user?.id;
                    return (
                      <div
                        key={task.id}
                        style={{
                          border: '1px solid #DCDFE4',
                          borderRadius: 3,
                          padding: '8px 10px',
                          background: '#FAFBFC',
                        }}
                      >
                        <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                          <span>
                            <strong className="ic-mono">{task.reference}</strong> ·{' '}
                            <span className="ic-mono">{task.actionId}</span>
                          </span>
                          <Lozenge value={task.status} />
                        </div>
                        {task.reason && (
                          <div style={{ fontSize: 12, color: '#44546F', marginTop: 4 }}>
                            Reason: {task.reason}
                          </div>
                        )}
                        {task.verificationDetail && (
                          <div className="ic-mono" style={{ fontSize: 11, color: '#44546F', marginTop: 4 }}>
                            Verification: {JSON.stringify(task.verificationDetail)}
                          </div>
                        )}
                        {task.executionResult && (
                          <div className="ic-mono" style={{ fontSize: 11, color: '#44546F', marginTop: 2 }}>
                            Execution: {JSON.stringify(task.executionResult)}
                          </div>
                        )}
                        {task.status === 'REQUESTED' && (
                          <Space style={{ marginTop: 8 }}>
                            <Tooltip
                              title={
                                !hasAtLeast('LEAD')
                                  ? 'Requires LEAD or ADMIN role'
                                  : isSelf
                                    ? 'Four-eyes rule: approver must differ from requester'
                                    : undefined
                              }
                            >
                              <Button
                                size="small"
                                type="primary"
                                disabled={!hasAtLeast('LEAD') || isSelf || submitting}
                                onClick={() =>
                                  runAction(
                                    () =>
                                      apiFetch(`/api/v1/recovery-requests/${task.id}/approve`, {
                                        method: 'POST',
                                      }),
                                    `Approved ${task.reference}`
                                  )
                                }
                              >
                                Approve
                              </Button>
                            </Tooltip>
                            <Button
                              size="small"
                              danger
                              disabled={!hasAtLeast('LEAD') || submitting}
                              onClick={() =>
                                runAction(
                                  () =>
                                    apiFetch(`/api/v1/recovery-requests/${task.id}/reject`, {
                                      method: 'POST',
                                      body: JSON.stringify({ reason: 'Rejected by lead' }),
                                    }),
                                  `Rejected ${task.reference}`
                                )
                              }
                            >
                              Reject
                            </Button>
                          </Space>
                        )}
                      </div>
                    );
                  })}
              </div>
            )}
          </section>

          <section className="ic-card">
            <h2 className="ic-section-title">Activity</h2>
            <Tabs
              size="small"
              activeKey={activityTab}
              onChange={setActivityTab}
              items={[
                { key: 'all', label: 'All' },
                { key: 'comments', label: 'Comments' },
                { key: 'history', label: 'History' },
                { key: 'recovery', label: 'Recovery' },
              ]}
            />
            {hasAtLeast('ENGINEER') && (
              <div style={{ display: 'flex', gap: 8, marginBottom: 10 }}>
                <Input
                  size="small"
                  placeholder="Add an operational comment..."
                  value={commentText}
                  onChange={(e) => setCommentText(e.target.value)}
                />
                <Button
                  size="small"
                  type="primary"
                  disabled={!commentText.trim() || submitting}
                  onClick={() =>
                    runAction(async () => {
                      await apiFetch(`/api/v1/incidents/${incident.id}/comments`, {
                        method: 'POST',
                        body: JSON.stringify({ body: commentText }),
                      });
                      setCommentText('');
                    }, 'Comment posted')
                  }
                >
                  Save
                </Button>
              </div>
            )}
            <div style={{ display: 'flex', flexDirection: 'column', gap: 6 }}>
              {filteredTimeline.map((item, idx) => (
                <div
                  key={`${item.occurredAt}-${idx}`}
                  style={{
                    fontSize: 12,
                    padding: '4px 0',
                    borderBottom: '1px solid #F1F2F4',
                  }}
                >
                  <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                    <span>
                      <strong>{item.actorId}</strong> · {item.eventType.replace(/_/g, ' ').toLowerCase()}
                    </span>
                    <TimeAgo value={item.occurredAt} />
                  </div>
                  {item.kind === 'COMMENT' && typeof item.details.body === 'string' && (
                    <div style={{ color: '#172B4D', marginTop: 2 }}>{item.details.body}</div>
                  )}
                </div>
              ))}
            </div>
          </section>
        </div>

        <aside className="ic-card">
          <h2 className="ic-section-title">Details</h2>
          <KeyValueList
            rows={[
              { label: 'Status', value: <Lozenge value={incident.status} /> },
              { label: 'Severity', value: <SeverityIcon severity={incident.severity} /> },
              {
                label: 'Priority',
                value: hasAtLeast('ENGINEER') ? (
                  <Select
                    size="small"
                    value={incident.priority}
                    style={{ width: 90 }}
                    onChange={(p: Priority) =>
                      runAction(
                        () =>
                          apiFetch(`/api/v1/incidents/${incident.id}/priority`, {
                            method: 'POST',
                            body: JSON.stringify({ priority: p }),
                          }),
                        `Priority changed to ${p}`
                      )
                    }
                    options={['P1', 'P2', 'P3', 'P4'].map((p) => ({ label: p, value: p }))}
                  />
                ) : (
                  incident.priority
                ),
              },
              {
                label: 'Customer',
                value: <Link to={`/customers/${incident.customerId}`}>{incident.customerName}</Link>,
              },
              {
                label: 'Service',
                value: (
                  <Link to={`/services/${incident.serviceId}`} className="ic-mono">
                    {incident.serviceKey}
                  </Link>
                ),
              },
              {
                label: 'Assignee',
                value: hasAtLeast('ENGINEER') ? (
                  <Select
                    size="small"
                    allowClear
                    placeholder="Unassigned"
                    style={{ width: '100%' }}
                    value={incident.assigneeId ?? undefined}
                    onChange={(val) =>
                      runAction(
                        () =>
                          apiFetch(`/api/v1/incidents/${incident.id}/assign`, {
                            method: 'POST',
                            body: JSON.stringify({ assigneeId: val ?? null }),
                          }),
                        'Assignee updated'
                      )
                    }
                    options={assignees?.map((u) => ({
                      label: `${u.displayName} (${u.username})`,
                      value: u.id,
                    }))}
                  />
                ) : (
                  assignees?.find((u) => u.id === incident.assigneeId)?.displayName ?? 'Unassigned'
                ),
              },
              { label: 'Reporter', value: incident.reporter },
              { label: 'Detected', value: <TimeAgo value={incident.detectedAt} showAbsolute /> },
              { label: 'Updated', value: <TimeAgo value={incident.updatedAt} showAbsolute /> },
              {
                label: 'Time to ack',
                value: (
                  <SlaBadge
                    state={incident.ackSlaState}
                    remainingSeconds={incident.ackRemainingSeconds}
                  />
                ),
              },
              {
                label: 'Time to resolve',
                value: (
                  <SlaBadge
                    state={incident.resolveSlaState}
                    remainingSeconds={incident.resolveRemainingSeconds}
                  />
                ),
              },
              {
                label: 'Resolution',
                value: incident.resolutionType
                  ? `${incident.resolutionType}: ${incident.resolutionNotes ?? ''}`
                  : '—',
              },
            ]}
          />
        </aside>
      </div>

      <Modal
        title="Request automated recovery"
        open={recoveryModalOpen}
        onCancel={() => setRecoveryModalOpen(false)}
        confirmLoading={submitting}
        okText="Submit request"
        onOk={() => {
          if (!chosenAction) return;
          runAction(async () => {
            await apiFetch(`/api/v1/incidents/${incident.id}/recovery-requests`, {
              method: 'POST',
              body: JSON.stringify({ actionId: chosenAction.id, reason: recoveryReason }),
            });
            setRecoveryModalOpen(false);
            setRecoveryReason('');
          }, 'Recovery request submitted for approval');
        }}
      >
        <Space direction="vertical" style={{ width: '100%' }}>
          <Select
            size="small"
            style={{ width: '100%' }}
            value={chosenAction?.id}
            onChange={(v) => setSelectedActionId(v)}
            options={compatibleActions.map((a) => ({ label: `${a.id} — ${a.description}`, value: a.id }))}
          />
          {chosenAction && (
            <Alert
              type="info"
              showIcon
              style={{ borderRadius: 3 }}
              message={`Restart container for service ${incident.serviceKey} (${incident.customerName}). This will interrupt the service for up to ${chosenAction.timeoutSeconds} s. Requires approval by a different user.`}
            />
          )}
          <Input.TextArea
            rows={2}
            placeholder="Operational reason for recovery..."
            value={recoveryReason}
            onChange={(e) => setRecoveryReason(e.target.value)}
          />
        </Space>
      </Modal>

      <Modal
        title={`Transition to ${closeModalTarget}`}
        open={Boolean(closeModalTarget)}
        onCancel={() => setCloseModalTarget(null)}
        confirmLoading={submitting}
        onOk={() => {
          if (!closeModalTarget) return;
          runAction(async () => {
            await apiFetch(`/api/v1/incidents/${incident.id}/transition`, {
              method: 'POST',
              body: JSON.stringify({
                targetStatus: closeModalTarget,
                resolutionNotes,
              }),
            });
            setCloseModalTarget(null);
            setResolutionNotes('');
          }, 'Incident closed');
        }}
      >
        <Input.TextArea
          rows={3}
          placeholder="Resolution notes (required to close an incident)..."
          value={resolutionNotes}
          onChange={(e) => setResolutionNotes(e.target.value)}
        />
      </Modal>

      <Modal
        title={`Post-Incident Review — ${incident.reference}`}
        open={pirModalOpen}
        width={720}
        onCancel={() => setPirModalOpen(false)}
        okText={hasAtLeast('LEAD') ? 'Save & Finalize' : 'Close'}
        onOk={async () => {
          if (!hasAtLeast('LEAD')) {
            setPirModalOpen(false);
            return;
          }
          await runAction(async () => {
            await apiFetch(`/api/v1/incidents/${incident.id}/review`, {
              method: 'PUT',
              body: JSON.stringify({
                impact: pirImpact || review?.impact,
                rootCause: pirRootCause || review?.rootCause,
                wentWell: pirWentWell || review?.wentWell,
                improvements: pirImprovements || review?.improvements,
                actionItems: review?.actionItems ?? [],
                finalizeReview: true,
              }),
            });
            setPirModalOpen(false);
          }, 'Post-incident review finalized');
        }}
      >
        {review && (
          <Space direction="vertical" style={{ width: '100%' }}>
            <pre
              className="ic-mono"
              style={{
                background: '#F7F8F9',
                border: '1px solid #DCDFE4',
                padding: 10,
                maxHeight: 180,
                overflow: 'auto',
              }}
            >
              {review.draftMarkdown}
            </pre>
            <Input.TextArea
              rows={2}
              placeholder="Impact"
              defaultValue={review.impact ?? ''}
              onChange={(e) => setPirImpact(e.target.value)}
            />
            <Input.TextArea
              rows={2}
              placeholder="Root cause"
              defaultValue={review.rootCause ?? ''}
              onChange={(e) => setPirRootCause(e.target.value)}
            />
            <Input.TextArea
              rows={2}
              placeholder="What went well"
              defaultValue={review.wentWell ?? ''}
              onChange={(e) => setPirWentWell(e.target.value)}
            />
            <Input.TextArea
              rows={2}
              placeholder="What to improve"
              defaultValue={review.improvements ?? ''}
              onChange={(e) => setPirImprovements(e.target.value)}
            />
            <a
              href={`/api/v1/incidents/${incident.id}/review/export`}
              target="_blank"
              rel="noreferrer"
            >
              Export Markdown
            </a>
          </Space>
        )}
      </Modal>
    </div>
  );
};
