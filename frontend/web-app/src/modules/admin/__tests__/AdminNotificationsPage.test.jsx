import { describe, expect, it, vi, beforeEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { AdminNotificationsPage } from '@/modules/admin/AdminNotificationsPage';
import { AdminToastProvider } from '@/modules/admin/components/AdminToast';
import { adminApi } from '@/services/api/adminService';

const mockRealtime = {
  unreadCount: 2,
  connected: true,
  connectionStatus: 'live',
  lastNotification: null,
  refreshVersion: 0,
  refreshUnreadCount: vi.fn(),
  decrementUnread: vi.fn(),
  setUnreadCount: vi.fn(),
};

vi.mock('@/modules/admin/context/AdminRealtimeContext', () => ({
  useAdminRealtime: () => mockRealtime,
}));

vi.mock('@/services/api/adminService', () => ({
  adminApi: {
    getNotifications: vi.fn(),
    getAnnouncements: vi.fn(),
    markNotificationRead: vi.fn(),
    markAllNotificationsRead: vi.fn(),
    createAnnouncement: vi.fn(),
    toggleAnnouncement: vi.fn(),
    broadcastNotification: vi.fn(),
  },
}));

describe('AdminNotificationsPage', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    adminApi.getNotifications.mockResolvedValue({
      success: true,
      data: {
        items: [
          {
            id: 'n-1',
            category: 'BOOKINGS',
            title: 'New Booking — PM-2026-001',
            body: 'Customer placed a two-wheeler booking.',
            read: false,
            severity: 'INFO',
            actionUrl: '/super-admin/bookings',
            createdAt: '2026-12-31T10:00:00Z',
          },
          {
            id: 'n-2',
            category: 'KYC',
            title: 'Driver KYC Submitted',
            body: 'Driver uploaded Aadhaar and DL.',
            read: true,
            severity: 'INFO',
            actionUrl: '/super-admin/kyc',
            createdAt: '2026-12-31T09:50:00Z',
          },
        ],
        totalPages: 1,
        totalElements: 2,
      },
    });
    adminApi.markNotificationRead.mockResolvedValue({ success: true });
    adminApi.markAllNotificationsRead.mockResolvedValue({ success: true, data: { updatedCount: 1 } });
  });

  function renderPage() {
    return render(
      <AdminToastProvider>
        <MemoryRouter initialEntries={['/super-admin/notifications']}>
          <Routes>
            <Route path="/super-admin/notifications" element={<AdminNotificationsPage />} />
            <Route path="/super-admin/bookings" element={<div>Bookings Module Target</div>} />
          </Routes>
        </MemoryRouter>
      </AdminToastProvider>
    );
  }

  it('renders live status, categories, unread indicator, and notifications', async () => {
    renderPage();
    await waitFor(() => {
      expect(screen.getByText('New Booking — PM-2026-001')).toBeInTheDocument();
    });
    expect(screen.getByText('Live')).toBeInTheDocument();
    expect(screen.getByText('Driver KYC Submitted')).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'COD' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'PAYOUTS' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'SYSTEM ALERTS' })).toBeInTheDocument();
  });

  it('filters by category and unread only', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText('New Booking — PM-2026-001')).toBeInTheDocument());

    fireEvent.change(screen.getByLabelText('Filter by category'), { target: { value: 'KYC' } });
    await waitFor(() => {
      expect(adminApi.getNotifications).toHaveBeenLastCalledWith(
        expect.objectContaining({ category: 'KYC', page: 0, size: 20 }),
        expect.anything()
      );
    });

    fireEvent.click(screen.getByLabelText('Unread only'));
    await waitFor(() => {
      expect(adminApi.getNotifications).toHaveBeenLastCalledWith(
        expect.objectContaining({ category: 'KYC', unreadOnly: true }),
        expect.anything()
      );
    });
  });

  it('marks single and all notifications as read and opens target module', async () => {
    renderPage();
    await waitFor(() => expect(screen.getByText('New Booking — PM-2026-001')).toBeInTheDocument());

    fireEvent.click(screen.getByRole('button', { name: /Mark all read/i }));
    await waitFor(() => {
      expect(adminApi.markAllNotificationsRead).toHaveBeenCalledTimes(1);
    });
    expect(mockRealtime.setUnreadCount).toHaveBeenCalledWith(0);

    fireEvent.click(screen.getByText('New Booking — PM-2026-001'));
    await waitFor(() => {
      expect(screen.getByText('Bookings Module Target')).toBeInTheDocument();
    });
  });
});
