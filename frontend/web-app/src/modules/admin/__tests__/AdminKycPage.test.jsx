import { describe, expect, it, vi, beforeEach, afterEach } from 'vitest';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { AdminKycPage } from '@/modules/admin/AdminKycPage';
import { adminApi } from '@/services/api/adminService';

vi.mock('@/services/api/adminService', () => ({
  adminApi: {
    getKycQueue: vi.fn(),
    getPendingDriverProfiles: vi.fn(),
    getDriverKycDocuments: vi.fn(),
    getDriverDocumentPreview: vi.fn(),
    getDriverDocumentFile: vi.fn(),
    getVehicleDocumentPreview: vi.fn(),
    getVehicleDocumentFile: vi.fn(),
    approveKyc: vi.fn(),
    rejectKyc: vi.fn(),
    reviewVehicleDocument: vi.fn(),
    finalizeDriverKyc: vi.fn(),
  },
}));

describe('AdminKycPage — All Documents & In-Page Preview', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    vi.stubGlobal('URL', {
      createObjectURL: vi.fn(() => 'blob:mock-preview-url'),
      revokeObjectURL: vi.fn(),
    });
    adminApi.getKycQueue.mockResolvedValue({
      success: true,
      data: {
        items: [
          {
            id: 'doc-1',
            driverId: 'drv-1',
            driverName: 'Ramesh Kumar',
            documentType: 'DRIVING_LICENSE_FRONT',
            storageBucket: 'driver-documents',
            storagePath: 'u1/drivingLicense-123.pdf',
            fileName: 'drivingLicense-123.pdf',
            mimeType: 'application/pdf',
            fileSizeBytes: 24576,
            verificationStatus: 'PENDING',
            sourceType: 'DRIVER',
            createdAt: '2026-12-30T10:00:00Z',
          },
          {
            id: 'doc-2',
            driverId: 'drv-1',
            driverName: 'Ramesh Kumar',
            vehicleId: 'veh-1',
            vehicleRegistrationNumber: 'KA01AB1234',
            documentType: 'RC',
            storageBucket: 'vehicle-documents',
            storagePath: 'u1/vehicleRc-456.png',
            fileName: 'vehicleRc-456.png',
            mimeType: 'image/png',
            fileSizeBytes: 12000,
            verificationStatus: 'APPROVED',
            sourceType: 'VEHICLE',
            createdAt: '2026-12-29T10:00:00Z',
          },
        ],
        totalPages: 1,
        totalElements: 2,
      },
    });
    adminApi.getDriverDocumentPreview.mockResolvedValue({
      success: true,
      data: {
        documentId: 'doc-1',
        storageBucket: 'driver-documents',
        storagePath: 'u1/drivingLicense-123.pdf',
        signedUrl: 'https://example.supabase.co/sign/dl.pdf',
        expiresInSeconds: 300,
        fileName: 'drivingLicense-123.pdf',
        mimeType: 'application/pdf',
        ownerName: 'Ramesh Kumar',
      },
    });
    adminApi.getDriverDocumentFile.mockResolvedValue({
      data: new Blob(['%PDF-1.4'], { type: 'application/pdf' }),
      headers: { 'content-type': 'application/pdf' },
    });
    adminApi.getVehicleDocumentPreview.mockResolvedValue({
      success: true,
      data: {
        documentId: 'doc-2',
        storageBucket: 'vehicle-documents',
        storagePath: 'u1/vehicleRc-456.png',
        signedUrl: 'https://example.supabase.co/sign/rc.png',
        expiresInSeconds: 300,
        fileName: 'vehicleRc-456.png',
        mimeType: 'image/png',
        ownerName: 'Ramesh Kumar',
      },
    });
    adminApi.getVehicleDocumentFile.mockResolvedValue({
      data: new Blob(['png'], { type: 'image/png' }),
      headers: { 'content-type': 'image/png' },
    });
  });

  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('lists all driver KYC and vehicle documents across statuses and filters by type/status', async () => {
    render(
      <MemoryRouter>
        <AdminKycPage />
      </MemoryRouter>
    );

    await waitFor(() => {
      expect(screen.getByText('drivingLicense-123.pdf')).toBeInTheDocument();
    });
    expect(screen.getByText('vehicleRc-456.png')).toBeInTheDocument();
    expect(screen.getByText('Vehicle: KA01AB1234')).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'POLICE_VERIFICATION' })).toBeInTheDocument();
    expect(screen.getByRole('option', { name: 'PUC' })).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Filter by document type'), { target: { value: 'RC' } });
    await waitFor(() => {
      expect(adminApi.getKycQueue).toHaveBeenLastCalledWith(
        expect.objectContaining({ documentType: 'RC', includeVehicleDocs: true, page: 0, size: 20 }),
        expect.anything()
      );
    });

    fireEvent.change(screen.getByLabelText('Filter by status'), { target: { value: 'APPROVED' } });
    await waitFor(() => {
      expect(adminApi.getKycQueue).toHaveBeenLastCalledWith(
        expect.objectContaining({ status: 'APPROVED', documentType: 'RC' }),
        expect.anything()
      );
    });
  });

  it('opens in-page PDF preview modal with Download and Refresh URL controls', async () => {
    render(
      <MemoryRouter>
        <AdminKycPage />
      </MemoryRouter>
    );

    await waitFor(() => expect(screen.getByText('drivingLicense-123.pdf')).toBeInTheDocument());
    fireEvent.click(screen.getAllByRole('button', { name: /Preview/i })[0]);

    await waitFor(() => {
      expect(screen.getByTitle('PDF preview: drivingLicense-123.pdf')).toBeInTheDocument();
    });
    expect(screen.getByRole('button', { name: /Download/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Refresh URL/i }));
    await waitFor(() => {
      expect(adminApi.getDriverDocumentPreview).toHaveBeenCalledTimes(2);
    });
  });

  it('opens in-page image preview modal with zoom controls for vehicle documents', async () => {
    render(
      <MemoryRouter>
        <AdminKycPage />
      </MemoryRouter>
    );

    await waitFor(() => expect(screen.getByText('vehicleRc-456.png')).toBeInTheDocument());
    fireEvent.click(screen.getAllByRole('button', { name: /Preview/i })[1]);

    await waitFor(() => {
      expect(screen.getByAltText('RC for Ramesh Kumar')).toBeInTheDocument();
    });
    expect(screen.getByText('Image controls (100%)')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: /Zoom in/i }));
    expect(screen.getByText('Image controls (125%)')).toBeInTheDocument();
  });

  it('shows clear unavailable message when storage object is missing', async () => {
    adminApi.getDriverDocumentPreview.mockRejectedValue({
      response: { status: 404, data: { message: 'Document file was not found in private storage.' } },
      config: { url: '/admin/drivers/drv-1/documents/doc-1/download' },
    });

    render(
      <MemoryRouter>
        <AdminKycPage />
      </MemoryRouter>
    );

    await waitFor(() => expect(screen.getByText('drivingLicense-123.pdf')).toBeInTheDocument());
    fireEvent.click(screen.getAllByRole('button', { name: /Preview/i })[0]);

    await waitFor(() => {
      expect(screen.getByText('Document preview unavailable')).toBeInTheDocument();
    });
    expect(screen.getByText('Document file was not found in private storage.')).toBeInTheDocument();
  });
});
