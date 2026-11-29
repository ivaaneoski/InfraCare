import React from 'react';
import {
  DoubleRightOutlined,
  DownOutlined,
  InfoCircleOutlined,
  PauseOutlined,
  UpOutlined,
} from '@ant-design/icons';
import type { Severity } from '../types/api';

interface SeverityIconProps {
  severity: Severity;
  showLabel?: boolean;
}

export const SeverityIcon: React.FC<SeverityIconProps> = ({ severity, showLabel = true }) => {
  let icon: React.ReactNode;
  let color: string;
  let label: string;

  switch (severity) {
    case 'CRITICAL':
      color = '#C9372C';
      label = 'Critical';
      icon = <DoubleRightOutlined rotate={-90} aria-hidden="true" />;
      break;
    case 'HIGH':
      color = '#C9372C';
      label = 'High';
      icon = <UpOutlined aria-hidden="true" />;
      break;
    case 'MEDIUM':
      color = '#B38600';
      label = 'Medium';
      icon = <PauseOutlined rotate={90} aria-hidden="true" />;
      break;
    case 'LOW':
      color = '#0C66E4';
      label = 'Low';
      icon = <DownOutlined aria-hidden="true" />;
      break;
    default:
      color = '#626F86';
      label = 'Info';
      icon = <InfoCircleOutlined aria-hidden="true" />;
  }

  return (
    <span
      style={{ display: 'inline-flex', alignItems: 'center', gap: 4, color, fontWeight: 500 }}
      aria-label={`Severity ${label}`}
      title={`Severity: ${label}`}
    >
      {icon}
      {showLabel && <span style={{ fontSize: 12, color: '#172B4D' }}>{label}</span>}
    </span>
  );
};
