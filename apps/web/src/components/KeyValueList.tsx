import React from 'react';

export interface KeyValueRow {
  label: string;
  value: React.ReactNode;
}

export const KeyValueList: React.FC<{ rows: KeyValueRow[] }> = ({ rows }) => (
  <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
    {rows.map((row) => (
      <div
        key={row.label}
        style={{
          display: 'grid',
          gridTemplateColumns: '112px 1fr',
          gap: 8,
          alignItems: 'baseline',
          fontSize: 13,
        }}
      >
        <span style={{ color: '#626F86', fontSize: 12, fontWeight: 500 }}>{row.label}</span>
        <div style={{ color: '#172B4D', wordBreak: 'break-word' }}>{row.value}</div>
      </div>
    ))}
  </div>
);
