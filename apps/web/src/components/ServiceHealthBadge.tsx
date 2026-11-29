import React from 'react';
import {
  CheckCircleOutlined,
  CloseCircleOutlined,
  ExclamationCircleOutlined,
  QuestionCircleOutlined,
  ToolOutlined,
} from '@ant-design/icons';
import type { ServiceHealthStatus } from '../types/api';

const HEALTH_MAP: Record<
  ServiceHealthStatus,
  { color: string; label: string; icon: React.ReactNode }
> = {
  HEALTHY: { color: '#1F845A', label: 'HEALTHY', icon: <CheckCircleOutlined /> },
  DEGRADED: { color: '#B38600', label: 'DEGRADED', icon: <ExclamationCircleOutlined /> },
  UNAVAILABLE: { color: '#C9372C', label: 'UNAVAILABLE', icon: <CloseCircleOutlined /> },
  MAINTENANCE: { color: '#0C66E4', label: 'MAINTENANCE', icon: <ToolOutlined /> },
  UNKNOWN: { color: '#626F86', label: 'UNKNOWN', icon: <QuestionCircleOutlined /> },
};

export const ServiceHealthBadge: React.FC<{ health: ServiceHealthStatus }> = ({ health }) => {
  const cfg = HEALTH_MAP[health] ?? HEALTH_MAP.UNKNOWN;
  return (
    <span
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        gap: 5,
        color: cfg.color,
        fontSize: 12,
        fontWeight: 600,
      }}
    >
      {cfg.icon}
      <span>{cfg.label}</span>
    </span>
  );
};
