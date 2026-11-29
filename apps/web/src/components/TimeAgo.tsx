import React from 'react';
import { Tooltip } from 'antd';
import dayjs from 'dayjs';
import relativeTime from 'dayjs/plugin/relativeTime';
import utc from 'dayjs/plugin/utc';

dayjs.extend(relativeTime);
dayjs.extend(utc);

export const TimeAgo: React.FC<{ value: string | null | undefined; showAbsolute?: boolean }> = ({
  value,
  showAbsolute = false,
}) => {
  if (!value) {
    return <span style={{ color: '#626F86' }}>—</span>;
  }
  const d = dayjs(value);
  const localStr = d.format('DD MMM YYYY HH:mm:ss');
  const utcStr = d.utc().format('YYYY-MM-DD HH:mm:ss [UTC]');
  return (
    <Tooltip title={`${localStr} (local) | ${utcStr}`}>
      <span style={{ color: '#44546F', fontSize: 12 }}>
        {showAbsolute ? `${localStr} (${d.fromNow()})` : d.fromNow()}
      </span>
    </Tooltip>
  );
};
