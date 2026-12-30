import { beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { CustomerNotificationsPage } from '@/modules/customer/CustomerNotificationsPage';
import { GoogleDeliveryMap } from '@/components/maps/GoogleDeliveryMap';

const mockList = vi.fn();
const mockGetUnreadCount = vi.fn();
const mockMarkAsRead = vi.fn();
const mockMarkAllAsRead = vi.fn();

vi.mock('@/hooks/useAuth', () => ({
  useAuth: () => ({
    isCustomerPreview: false,
    isAuthenticated: true,
    role: 'CUSTOMER',
  }),
}));

vi.mock('@/services/api/customerNotificationService', () => ({
  customerNotificationService: {
    list: (...args) => mockList(...args),
    getUnreadCount: (...args) => mockGetUnreadCount(...args),
    markAsRead: (...args) => mockMarkAsRead(...args),
    markAllAsRead: (...args) => mockMarkAllAsRead(...args),
  },
}));

vi.mock('@/services/integrations/integrationsConfig', () => ({
  integrationsConfig: {
    googleMapsApiKey: '',
  },
}));

describe('Four Core Features UI', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('renders CustomerNotificationsPage with unread count and marks items read', async () => {
    mockList.mockResolvedValue({
      items: [
        {
          id: 'n-1',
          category: 'BOOKING',
          title: 'Delivery Partner Assigned',
          body: 'Arjun is heading to pickup.',
          read: false,
          createdAt: '2026-12-30T10:00:00Z',
        },
      ],
      totalElements: 1,
      totalPages: 1,
      hasNext: false,
      hasPrevious: false,
    });
    mockGetUnreadCount.mockResolvedValue(1);
    mockMarkAsRead.mockResolvedValue({ id: 'n-1', read: true });
    mockMarkAllAsRead.mockResolvedValue({ updatedCount: 1 });

    render(<CustomerNotificationsPage />);

    await waitFor(() => expect(screen.getByText('Delivery Partner Assigned')).toBeInTheDocument());
    expect(screen.getByText('1 unread')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Mark Read/i }));
    await waitFor(() => expect(mockMarkAsRead).toHaveBeenCalledWith('n-1'));

    fireEvent.click(screen.getByRole('button', { name: /Mark All Read/i }));
    await waitFor(() => expect(mockMarkAllAsRead).toHaveBeenCalledTimes(1));
  });

  it('renders GoogleDeliveryMap fallback coordinates when browser API key is missing', () => {
    render(
      <GoogleDeliveryMap
        title="Test Route Map"
        pickup={{ latitude: 12.9784, longitude: 77.6408 }}
        drop={{ latitude: 12.9352, longitude: 77.6245 }}
        agent={{ latitude: 12.9560, longitude: 77.6320 }}
      />
    );

    expect(screen.getByText('Test Route Map')).toBeInTheDocument();
    expect(screen.getByText(/Configure VITE_GOOGLE_MAPS_API_KEY/i)).toBeInTheDocument();
    expect(screen.getByText(/P: 12.9784, 77.6408/)).toBeInTheDocument();
    expect(screen.getByText(/A: 12.9560, 77.6320/)).toBeInTheDocument();
    expect(screen.getByText(/D: 12.9352, 77.6245/)).toBeInTheDocument();
  });
});
