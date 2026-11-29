import React from 'react';
import { Tooltip } from 'antd';

const STATUS_STYLES: Record<string, { bg: string; fg: string; label: string }> = {
  OPEN: { bg: '#EBECF0', fg: '#44546F', label: 'OPEN' },
  ACKNOWLEDGED: { bg: '#E9F2FF', fg: '#0055CC', label: 'ACKNOWLEDGED' },
  INVESTIGATING: { bg: '#E9F2FF', fg: '#0055CC', label: 'INVESTIGATING' },
  AWAITING_APPROVAL: { bg: '#FFF7D6', fg: '#7F5F01', label: 'AWAITING APPROVAL' },
  RECOVERING: { bg: '#FFF7D6', fg: '#7F5F01', label: 'RECOVERING' },
  RESOLVED: { bg: '#DCFFF1', fg: '#1F845A', label: 'RESOLVED' },
  CLOSED: { bg: '#EBECF0', fg: '#44546F', label: 'CLOSED' },
  OBSERVED: { bg: '#E9F2FF', fg: '#0055CC', label: 'OBSERVED' },
  LIKELY: { bg: '#FFF7D6', fg: '#7F5F01', label: 'LIKELY' },
  SUGGESTED: { bg: '#DCFFF1', fg: '#1F845A', label: 'SUGGESTED' },
  VERIFIED: { bg: '#DCFFF1', fg: '#1F845A', label: 'VERIFIED' },
  VERIFICATION_FAILED: { bg: '#FFECEB', fg: '#C9372C', label: 'VERIFICATION FAILED' },
  EXECUTION_FAILED: { bg: '#FFECEB', fg: '#C9372C', label: 'EXECUTION FAILED' },
  TIMED_OUT: { bg: '#FFECEB', fg: '#C9372C', label: 'TIMED OUT' },
  REJECTED: { bg: '#FFECEB', fg: '#C9372C', label: 'REJECTED' },
  APPROVED: { bg: '#E9F2FF', fg: '#0055CC', label: 'APPROVED' },
  REQUESTED: { bg: '#FFF7D6', fg: '#7F5F01', label: 'REQUESTED' },
  EXECUTED: { bg: '#E9F2FF', fg: '#0055CC', label: 'EXECUTED' },
  MEETING: { bg: '#DCFFF1', fg: '#1F845A', label: 'MEETING' },
  BREACHED: { bg: '#FFECEB', fg: '#C9372C', label: 'BREACHED' },
  AT_RISK: { bg: '#FFF7D6', fg: '#7F5F01', label: 'AT RISK' },
  ON_TRACK: { bg: '#DCFFF1', fg: '#1F845A', label: 'ON TRACK' },
  PAUSED: { bg: '#EBECF0', fg: '#44546F', label: 'PAUSED' },
  MET: { bg: '#DCFFF1', fg: '#1F845A', label: 'MET' },
};

const TOOLTIPS: Record<string, string> = {
  OBSERVED: 'Directly observed fact read from live probe, metrics, or container state.',
  LIKELY: 'Explanation derived from a named deterministic runbook rule.',
  SUGGESTED: 'Recommended next step requiring engineer review and approval.',
};

interface LozengeProps {
  value: string;
  tooltip?: string;
}

export const Lozenge: React.FC<LozengeProps> = ({ value, tooltip }) => {
  const style = STATUS_STYLES[value] ?? {
    bg: '#EBECF0',
    fg: '#44546F',
    label: value.replace(/_/g, ' '),
  };
  const tip = tooltip ?? TOOLTIPS[value];
  const node = (
    <span
      style={{
        display: 'inline-block',
        backgroundColor: style.bg,
        color: style.fg,
        borderRadius: 3,
        padding: '1px 6px',
        fontSize: 11,
        fontWeight: 700,
        lineHeight: '16px',
        letterSpacing: '0.02em',
        textTransform: 'uppercase',
        whiteSpace: 'nowrap',
      }}
    >
      {style.label}
    </span>
  );
  return tip ? <Tooltip title={tip}>{node}</Tooltip> : node;
};
