import React from 'react';
import { ClockCircleOutlined } from '@ant-design/icons';

function formatDuration(seconds: number): string {
  const abs = Math.abs(seconds);
  const hrs = Math.floor(abs / 3600);
  const mins = Math.floor((abs % 3600) / 60);
  if (hrs > 0) {
    return `${hrs}h ${mins}m`;
  }
  return `${mins}m`;
}

export const SlaBadge: React.FC<{ state: string; remainingSeconds: number }> = ({
  state,
  remainingSeconds,
}) => {
  let color = '#1F845A';
  let text = `${formatDuration(remainingSeconds)} left`;
  if (state === 'AT_RISK') {
    color = '#946F00';
  } else if (state === 'BREACHED') {
    color = '#C9372C';
    text =
      remainingSeconds < 0 ? `${formatDuration(remainingSeconds)} overdue` : 'Breached';
  } else if (state === 'PAUSED') {
    color = '#626F86';
    text = 'Paused (maintenance)';
  } else if (state === 'MET') {
    color = '#1F845A';
    text = 'Met';
  }

  return (
    <span
      style={{
        display: 'inline-flex',
        alignItems: 'center',
        gap: 4,
        color,
        fontSize: 12,
        fontWeight: 500,
      }}
    >
      <ClockCircleOutlined />
      <span>{text}</span>
    </span>
  );
};
