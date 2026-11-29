import React, { useState } from 'react';
import { Button, Form, Input, Modal, Skeleton, Tag, message } from 'antd';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiFetch, ApiError } from '../api/client';
import { useAuth } from '../app/AuthContext';
import type { PageResponse } from '../types/api';
import { ErrorBanner } from '../components/ErrorBanner';
import { TimeAgo } from '../components/TimeAgo';

interface Article {
  id: string;
  title: string;
  bodyMarkdown: string;
  tags: string[];
  lastReviewedAt: string;
}

export const KnowledgePage: React.FC = () => {
  const { hasAtLeast } = useAuth();
  const queryClient = useQueryClient();
  const [q, setQ] = useState('');
  const [selected, setSelected] = useState<Article | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [form] = Form.useForm();

  const { data, isLoading, error, refetch } = useQuery({
    queryKey: ['knowledge', q],
    queryFn: () =>
      apiFetch<PageResponse<Article>>(`/api/v1/knowledge?q=${encodeURIComponent(q)}`),
  });

  if (isLoading) return <Skeleton active paragraph={{ rows: 5 }} />;
  if (error || !data) {
    return (
      <ErrorBanner
        message={error instanceof Error ? error.message : 'Unable to load knowledge base'}
        onRetry={() => refetch()}
      />
    );
  }

  return (
    <div>
      <div className="ic-page-header">
        <h1 className="ic-page-title">Knowledge Base</h1>
        {hasAtLeast('ENGINEER') && (
          <Button size="small" type="primary" onClick={() => setCreateOpen(true)}>
            New Article
          </Button>
        )}
      </div>

      <div className="ic-card" style={{ marginBottom: 12 }}>
        <Input
          size="small"
          placeholder="Search knowledge articles..."
          value={q}
          onChange={(e) => setQ(e.target.value)}
          style={{ maxWidth: 320 }}
          allowClear
        />
      </div>

      <div style={{ display: 'grid', gridTemplateColumns: '320px 1fr', gap: 12, alignItems: 'start' }}>
        <div className="ic-card" style={{ padding: 8 }}>
          {data.items.length === 0 ? (
            <div style={{ padding: 12, color: '#626F86', fontSize: 12 }}>No articles found.</div>
          ) : (
            data.items.map((a) => (
              <div
                key={a.id}
                onClick={() => setSelected(a)}
                style={{
                  padding: '8px 10px',
                  cursor: 'pointer',
                  borderRadius: 3,
                  background: selected?.id === a.id ? '#E9F2FF' : 'transparent',
                  borderBottom: '1px solid #F1F2F4',
                }}
              >
                <div style={{ fontWeight: 600, fontSize: 13 }}>{a.title}</div>
                <div style={{ marginTop: 4 }}>
                  {a.tags.map((t) => (
                    <Tag key={t}>{t}</Tag>
                  ))}
                </div>
              </div>
            ))
          )}
        </div>

        <div className="ic-card">
          {selected ? (
            <div>
              <h2 className="ic-section-title" style={{ fontSize: 16 }}>
                {selected.title}
              </h2>
              <div style={{ marginBottom: 10 }}>
                Last reviewed: <TimeAgo value={selected.lastReviewedAt} showAbsolute />
              </div>
              <pre style={{ whiteSpace: 'pre-wrap', fontFamily: 'inherit', margin: 0 }}>
                {selected.bodyMarkdown}
              </pre>
            </div>
          ) : (
            <div style={{ color: '#626F86', fontSize: 13 }}>
              Select an article from the list to view operational guidance.
            </div>
          )}
        </div>
      </div>

      <Modal
        title="Create knowledge article"
        open={createOpen}
        onCancel={() => setCreateOpen(false)}
        onOk={async () => {
          try {
            const vals = await form.validateFields();
            const tags = vals.tags
              ? String(vals.tags)
                  .split(',')
                  .map((x) => x.trim())
                  .filter(Boolean)
              : [];
            const created = await apiFetch<Article>('/api/v1/knowledge', {
              method: 'POST',
              body: JSON.stringify({
                title: vals.title,
                bodyMarkdown: vals.bodyMarkdown,
                tags,
              }),
            });
            message.success('Knowledge article created');
            form.resetFields();
            setCreateOpen(false);
            setSelected(created);
            queryClient.invalidateQueries({ queryKey: ['knowledge'] });
          } catch (err) {
            if (err instanceof ApiError) message.error(err.detail);
          }
        }}
      >
        <Form form={form} layout="vertical" size="small">
          <Form.Item name="title" label="Title" rules={[{ required: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="tags" label="Tags (comma-separated)">
            <Input placeholder="nginx, northwind, recovery" />
          </Form.Item>
          <Form.Item name="bodyMarkdown" label="Body (Markdown)" rules={[{ required: true }]}>
            <Input.TextArea rows={6} />
          </Form.Item>
        </Form>
      </Modal>
    </div>
  );
};
