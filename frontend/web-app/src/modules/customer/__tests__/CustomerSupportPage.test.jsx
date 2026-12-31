import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { CustomerSupportPage } from '@/modules/customer/CustomerSupportPage';
import { customerSupportService } from '@/services/api/customerSupportService';

describe('CustomerSupportPage', () => {
  beforeEach(() => {
    vi.spyOn(customerSupportService, 'list').mockResolvedValue([]);
    vi.spyOn(customerSupportService, 'create').mockResolvedValue({
      id: 'ticket-1', ticketNumber: 'PM-TKT-1', subject: 'Delivery question',
      category: 'DELIVERY', description: 'Please check this delivery status.',
      status: 'OPEN', messages: [],
    });
    vi.spyOn(customerSupportService, 'detail').mockResolvedValue({});
    vi.spyOn(customerSupportService, 'reply').mockResolvedValue({});
  });

  it('submits a customer ticket with category and optional booking number', async () => {
    const user = userEvent.setup();
    render(<CustomerSupportPage />);
    await user.type(screen.getByLabelText('Subject'), 'Delivery question');
    await user.type(screen.getByLabelText('Description'), 'Please check this delivery status.');
    await user.type(screen.getByLabelText(/Booking number/i), 'PM-BLR-2026-8001');
    await user.click(screen.getByRole('button', { name: /Submit ticket/i }));

    await waitFor(() => expect(customerSupportService.create).toHaveBeenCalledWith({
      category: 'DELIVERY', bookingNumber: 'PM-BLR-2026-8001', subject: 'Delivery question',
      description: 'Please check this delivery status.',
    }));
    expect(await screen.findByText('Please check this delivery status.')).toBeInTheDocument();
  });
});
