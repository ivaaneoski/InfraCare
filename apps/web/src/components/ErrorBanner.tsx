import React from 'react';
import { Alert, Button } from 'antd';

export const ErrorBanner: React.FC<{ message: string; onRetry?: () => void }> = ({
  message,
  onRetry,
}) => (
  <Alert
    type="error"
    showIcon
    message="Failed to load data"
    description={message}
    action={
      onRetry ? (
        <Button size="small" onClick={onRetry}>
          Retry
        </Button>
      ) : undefined
    }
    style={{ marginBottom: 12, borderRadius: 3 }}
  />
);
