import { useCallback, useEffect, useState } from 'react';
import { Bell, Megaphone, RefreshCw, Send } from 'lucide-react';
import { Button } from '@/components/common/Button';
import { StatusBadge } from '@/components/common/StatusBadge';
import { LoadingState } from '@/components/feedback/LoadingState';
import { EmptyState } from '@/components/feedback/EmptyState';
import { adminApi } from '@/services/api/adminService';
import { formatDateTime, formatErrorMessage } from '@/utils/formatters';
import { ApiErrorBanner, LocalDemoBanner, PageHeader, PaginationBar } from './components/AdminUi';
import { useAdminToast } from './components/AdminToast';

export function AdminNotificationsPage() {
  const toast = useAdminToast();
  const [tab, setTab] = useState('inbox');
  const [unreadOnly, setUnreadOnly] = useState(false);
  const [page, setPage] = useState(0);
  const [result, setResult] = useState({ items: [], totalPages: 0, totalElements: 0 });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  const [annTitle, setAnnTitle] = useState('');
  const [annMessage, setAnnMessage] = useState('');
  const [annRole, setAnnRole] = useState('ALL');
  const [annSeverity, setAnnSeverity] = useState('INFO');
  const [bcTitle, setBcTitle] = useState('');
  const [bcBody, setBcBody] = useState('');
  const [bcRole, setBcRole] = useState('CUSTOMER');
  const [bcCategory, setBcCategory] = useState('SYSTEM');
  const [busy, setBusy] = useState(false);

  const load = useCallback(async (signal) => {
    if (tab === 'broadcast') { setLoading(false); return; }
    setLoading(true);
    setError(null);
    try {
      const res =
        tab === 'inbox'
          ? await adminApi.getNotifications({ unreadOnly, page, size: 20 }, signal)
          : await adminApi.getAnnouncements({ page, size: 20 }, signal);
      setResult(res.data || { items: [], totalPages: 0, totalElements: 0 });
    } catch (err) {
      if (err.name === 'CanceledError' || err.code === 'ERR_CANCELED') return;
      setError(formatErrorMessage(err));
    } finally {
      setLoading(false);
    }
  }, [tab, unreadOnly, page]);

  useEffect(() => {
    const controller = new AbortController();
    load(controller.signal);
    return () => controller.abort();
  }, [load]);

  const markRead = async (id) => {
    try {
      await adminApi.markNotificationRead(id);
      toast.success('Notification marked as read.');
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    }
  };

  const submitAnnouncement = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      await adminApi.createAnnouncement({ title: annTitle, message: annMessage, targetRole: annRole, severity: annSeverity });
      toast.success('Announcement published.');
      setAnnTitle(''); setAnnMessage('');
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  const toggleAnn = async (a) => {
    try {
      await adminApi.toggleAnnouncement(a.id, !a.active);
      toast.success(`Announcement ${!a.active ? 'activated' : 'deactivated'}.`);
      load();
    } catch (err) {
      toast.error(formatErrorMessage(err));
    }
  };

  const submitBroadcast = async (e) => {
    e.preventDefault();
    setBusy(true);
    try {
      const res = await adminApi.broadcastNotification({ title: bcTitle, body: bcBody, targetRole: bcRole, category: bcCategory });
      toast.success(`Broadcast sent to ${res.data?.recipientCount ?? 0} active recipient(s).`);
      setBcTitle(''); setBcBody('');
    } catch (err) {
      toast.error(formatErrorMessage(err));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="space-y-6">
      <PageHeader
        title="Notifications & Announcements"
        description="Manage admin alerts, role-targeted announcements, and in-app broadcasts."
        actions={<Button variant="outline" size="sm" onClick={() => load()} disabled={loading}><RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} />Refresh</Button>}
      />

      <LocalDemoBanner moduleName="Notifications & Announcements" />

      <div className="flex flex-wrap gap-2">
        <Button variant={tab === 'inbox' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('inbox'); setPage(0); }}>My Inbox</Button>
        <Button variant={tab === 'announcements' ? 'primary' : 'outline'} size="sm" onClick={() => { setTab('announcements'); setPage(0); }}>Announcements</Button>
        <Button variant={tab === 'broadcast' ? 'primary' : 'outline'} size="sm" onClick={() => setTab('broadcast')}>Send Broadcast</Button>
      </div>

      {tab === 'inbox' && (
        <>
          <label className="inline-flex items-center gap-2 text-xs font-medium text-slate-700">
            <input type="checkbox" checked={unreadOnly} onChange={(e) => { setUnreadOnly(e.target.checked); setPage(0); }} />
            Show unread only
          </label>
          <ApiErrorBanner message={error} onRetry={() => load()} />
          {loading && <LoadingState label="Loading notifications…" />}
          {!loading && !error && result.items.length === 0 && (
            <EmptyState icon={Bell} title="No notifications" description="You are all caught up." />
          )}
          {!loading && result.items.length > 0 && (
            <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
              <ul className="divide-y divide-slate-200">
                {result.items.map((n) => (
                  <li key={n.id} className={`flex flex-wrap items-start justify-between gap-3 p-4 ${n.read ? 'bg-white' : 'bg-blue-50/40'}`}>
                    <div>
                      <div className="flex items-center gap-2">
                        <StatusBadge tone="info">{n.category}</StatusBadge>
                        <span className="text-sm font-semibold text-[#0B1F4B]">{n.title}</span>
                      </div>
                      <p className="mt-1 text-xs text-slate-600">{n.body}</p>
                      <p className="mt-1 text-[11px] text-slate-400">{formatDateTime(n.createdAt)}</p>
                    </div>
                    {!n.read && <Button variant="outline" size="sm" onClick={() => markRead(n.id)}>Mark read</Button>}
                  </li>
                ))}
              </ul>
              <PaginationBar page={page} totalPages={result.totalPages} totalElements={result.totalElements} onPageChange={setPage} />
            </div>
          )}
        </>
      )}

      {tab === 'announcements' && (
        <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
          <form onSubmit={submitAnnouncement} className="space-y-3 rounded-xl border border-slate-200 bg-white p-5 shadow-sm text-xs">
            <h3 className="inline-flex items-center gap-1.5 font-display text-sm font-bold text-[#0B1F4B]"><Megaphone className="h-4 w-4 text-[#1E6BFF]" />Publish Announcement</h3>
            <input type="text" required minLength={3} value={annTitle} onChange={(e) => setAnnTitle(e.target.value)} placeholder="Title" className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
            <textarea rows={3} required minLength={5} value={annMessage} onChange={(e) => setAnnMessage(e.target.value)} placeholder="Announcement message…" className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
            <div className="grid grid-cols-2 gap-2">
              <select value={annRole} onChange={(e) => setAnnRole(e.target.value)} className="rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm">
                <option value="ALL">All Roles</option>
                <option value="CUSTOMER">Customers</option>
                <option value="DRIVER">Agents</option>
                <option value="SUPER_ADMIN">Admins</option>
              </select>
              <select value={annSeverity} onChange={(e) => setAnnSeverity(e.target.value)} className="rounded-lg border border-slate-300 bg-white px-2.5 py-2 text-sm">
                <option value="INFO">INFO</option>
                <option value="WARNING">WARNING</option>
                <option value="CRITICAL">CRITICAL</option>
              </select>
            </div>
            <Button type="submit" size="sm" disabled={busy}>{busy ? 'Publishing…' : 'Publish'}</Button>
          </form>

          <div className="xl:col-span-2 space-y-3">
            <ApiErrorBanner message={error} onRetry={() => load()} />
            {loading && <LoadingState label="Loading announcements…" />}
            {!loading && result.items.map((a) => (
              <div key={a.id} className="flex flex-wrap items-start justify-between gap-3 rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge tone={a.severity === 'CRITICAL' ? 'danger' : a.severity === 'WARNING' ? 'warning' : 'info'}>{a.severity}</StatusBadge>
                    <span className="font-semibold text-[#0B1F4B]">{a.title}</span>
                    <StatusBadge tone="neutral">{a.targetRole || 'ALL'}</StatusBadge>
                  </div>
                  <p className="mt-1 text-xs text-slate-600">{a.message}</p>
                  <p className="mt-1 text-[11px] text-slate-400">{formatDateTime(a.createdAt)}</p>
                </div>
                <Button variant="outline" size="sm" onClick={() => toggleAnn(a)}>{a.active ? 'Disable' : 'Enable'}</Button>
              </div>
            ))}
          </div>
        </div>
      )}

      {tab === 'broadcast' && (
        <form onSubmit={submitBroadcast} className="max-w-xl space-y-4 rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <h3 className="inline-flex items-center gap-2 font-display text-base font-bold text-[#0B1F4B]"><Send className="h-4 w-4 text-[#1E6BFF]" />Targeted In-App Notification Broadcast</h3>
          <p className="text-xs text-slate-500">Creates in-app notification rows for active users in the selected role. Recorded in immutable admin_audit_logs.</p>
          <input type="text" required minLength={3} value={bcTitle} onChange={(e) => setBcTitle(e.target.value)} placeholder="Notification title" className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
          <textarea rows={3} required minLength={5} value={bcBody} onChange={(e) => setBcBody(e.target.value)} placeholder="Message body…" className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm" />
          <div className="grid grid-cols-2 gap-3">
            <select value={bcRole} onChange={(e) => setBcRole(e.target.value)} className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm">
              <option value="ALL">ALL Active Users</option>
              <option value="CUSTOMER">Customers</option>
              <option value="DRIVER">Delivery Agents</option>
              <option value="SUPER_ADMIN">Super Admins</option>
            </select>
            <select value={bcCategory} onChange={(e) => setBcCategory(e.target.value)} className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm">
              <option value="SYSTEM">SYSTEM</option>
              <option value="BOOKING">BOOKING</option>
              <option value="PAYMENT">PAYMENT</option>
              <option value="PROMOTION">PROMOTION</option>
              <option value="SECURITY">SECURITY</option>
            </select>
          </div>
          <Button type="submit" size="sm" disabled={busy}><Send className="h-3.5 w-3.5" />{busy ? 'Sending…' : 'Send Broadcast'}</Button>
        </form>
      )}
    </div>
  );
}
