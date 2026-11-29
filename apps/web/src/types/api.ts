export type Role = 'VIEWER' | 'ENGINEER' | 'LEAD' | 'ADMIN';

export type IncidentStatus =
  | 'OPEN'
  | 'ACKNOWLEDGED'
  | 'INVESTIGATING'
  | 'AWAITING_APPROVAL'
  | 'RECOVERING'
  | 'RESOLVED'
  | 'CLOSED';

export type Severity = 'INFO' | 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type Priority = 'P1' | 'P2' | 'P3' | 'P4';
export type ServiceHealthStatus = 'HEALTHY' | 'DEGRADED' | 'UNAVAILABLE' | 'MAINTENANCE' | 'UNKNOWN';
export type EvidenceClassification = 'OBSERVED' | 'LIKELY' | 'SUGGESTED';

export interface PageResponse<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
  totalPages: number;
}

export interface UserSession {
  id: string;
  username: string;
  displayName: string;
  email: string;
  role: Role;
}

export interface UserSummary {
  id: string;
  username: string;
  displayName: string;
  role: Role;
}

export interface Customer {
  id: string;
  customerKey: string;
  name: string;
  description: string | null;
  kind: 'CUSTOMER' | 'INTERNAL';
  status: 'ACTIVE' | 'INACTIVE';
  sampleData: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface ServiceItem {
  id: string;
  customerId: string;
  assetId: string | null;
  serviceKey: string;
  name: string;
  serviceType: 'WEB' | 'API' | 'DATABASE' | 'NETWORK' | 'HOST' | 'PLATFORM';
  environment: string;
  endpoint: string | null;
  healthCheckType: 'HTTP' | 'TCP' | 'NONE';
  healthCheckTarget: string | null;
  containerRef: string | null;
  criticality: string;
  ownerTeam: string | null;
  tags: string[];
  description: string | null;
  status: string;
}

export interface Incident {
  id: string;
  reference: string;
  customerId: string;
  customerKey: string;
  customerName: string;
  serviceId: string;
  serviceKey: string;
  serviceName: string;
  title: string;
  description: string | null;
  severity: Severity;
  priority: Priority;
  status: IncidentStatus;
  source: 'ALERT' | 'MANUAL';
  dedupeKey: string | null;
  assigneeId: string | null;
  reporter: string;
  detectedAt: string;
  acknowledgedAt: string | null;
  resolvedAt: string | null;
  closedAt: string | null;
  lastSeenAt: string;
  resolutionType: string | null;
  resolutionNotes: string | null;
  ackDueAt: string | null;
  resolveDueAt: string | null;
  ackSlaState: string;
  ackRemainingSeconds: number;
  resolveSlaState: string;
  resolveRemainingSeconds: number;
  labels: Record<string, string>;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface PipelineStatus {
  healthy: boolean;
  degraded: boolean;
  prometheusUp: boolean;
  alertmanagerUp: boolean;
  lastHeartbeatAt: string | null;
  heartbeatAgeSeconds: number;
  message: string;
}

export interface ServiceHealthItem {
  serviceId: string;
  customerId: string;
  customerKey: string;
  customerName: string;
  serviceKey: string;
  serviceName: string;
  serviceType: string;
  health: ServiceHealthStatus;
  lastLatencyMs: number | null;
}

export interface MonitoringSummaryDto {
  pipeline: PipelineStatus;
  services: ServiceHealthItem[];
}

export interface OverviewResponse {
  serviceHealthCounts: Record<ServiceHealthStatus, number>;
  openIncidentsBySeverity: Record<Severity, number>;
  awaitingApprovalCount: number;
  slaAtRiskOrBreached: Array<{
    id: string;
    reference: string;
    title: string;
    priority: string;
    ackState: string;
    ackRemainingSeconds: number;
    resolveState: string;
    resolveRemainingSeconds: number;
  }>;
  services: ServiceHealthItem[];
  recentActivity: Array<{
    id: number;
    occurredAt: string;
    actorType: string;
    actorId: string;
    eventType: string;
    entityType: string;
    entityId: string;
    incidentId: string | null;
  }>;
  pipelineStatus: PipelineStatus;
}

export interface DiagnosticReport {
  incidentId: string;
  serviceKey: string;
  runbookId: string | null;
  runbookTitle: string;
  checklist: string[];
  items: Array<{
    id: string;
    source: string;
    name: string;
    classification: EvidenceClassification;
    text: string;
    ruleId: string;
    suggestedActionId: string;
    collectedAt: string;
  }>;
  snapshots: Record<string, Record<string, unknown>>;
}

export interface RecoveryAction {
  id: string;
  description: string;
  type: string;
  requiresApproval: boolean;
  timeoutSeconds: number;
  verification: string;
  serviceTypes: string[];
  targets: Record<string, string>;
}

export interface RecoveryTask {
  id: string;
  reference: string;
  taskType: 'DIAGNOSTIC_SNAPSHOT' | 'RECOVERY_ACTION' | 'LAB_ACTION';
  incidentId: string | null;
  serviceId: string;
  actionId: string;
  status: string;
  reason: string | null;
  requestedBy: string | null;
  requestedAt: string;
  approvedBy: string | null;
  approvedAt: string | null;
  approvalExpiresAt: string | null;
  startedAt: string | null;
  finishedAt: string | null;
  executionResult: Record<string, unknown> | null;
  verificationResult: string | null;
  verificationDetail: Record<string, unknown> | null;
}
