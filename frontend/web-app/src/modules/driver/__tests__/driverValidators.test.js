import { describe, expect, it } from 'vitest';
import {
  getDocumentFileError,
  maskGovernmentId,
  validateCargoDimensionFt,
  validateDrivingLicenseNumber,
  validateEmergencyContact,
  validateFullName,
  validateFutureDate,
  validateGovernmentId,
  validateIndianPhone,
  validateOnboardingForm,
  validateTwoWheelerPayloadKg,
  validateVehicleRegistration,
} from '@/modules/driver/utils/driverValidators';

describe('driverValidators', () => {
  const refDate = new Date('2026-12-24T00:00:00');

  it('validates full name and Indian E.164 phone numbers', () => {
    expect(validateFullName('Karthik Gowda')).toBeNull();
    expect(validateFullName('K')).toMatch(/at least 2 characters/i);

    expect(validateIndianPhone('+919845012345')).toBeNull();
    expect(validateIndianPhone('9845012345')).toMatch(/E\.164/i);
    expect(validateIndianPhone('+911234567890')).toMatch(/E\.164/i);

    expect(
      validateEmergencyContact('+919845012345', '+919845012345')
    ).toMatch(/differ/i);
    expect(
      validateEmergencyContact('+919845099887', '+919845012345')
    ).toBeNull();
  });

  it('validates and masks government IDs', () => {
    expect(validateGovernmentId('AADHAAR', '123456789012')).toBeNull();
    expect(validateGovernmentId('AADHAAR', 'XXXX-XXXX-4912')).toBeNull();
    expect(validateGovernmentId('AADHAAR', '12345')).toMatch(/12-digit Aadhaar/i);
    expect(maskGovernmentId('AADHAAR', '1234 5678 9012')).toBe('XXXX-XXXX-9012');

    expect(validateGovernmentId('PAN', 'ABCDE1234F')).toBeNull();
    expect(validateGovernmentId('PAN', 'BADPAN')).toMatch(/valid 10-character PAN/i);

    expect(validateGovernmentId('VOTER_ID', 'ABC1234567')).toBeNull();
    expect(validateGovernmentId('VOTER_ID', '123')).toMatch(/valid Voter ID/i);
  });

  it('validates Indian vehicle registration, DL, and future expiry dates', () => {
    expect(validateVehicleRegistration('KA01AB1234')).toBeNull();
    expect(validateVehicleRegistration('ka 03 mn 4821')).toBeNull();
    expect(validateVehicleRegistration('BENGALURU')).toMatch(
      /valid Indian registration/i
    );

    expect(validateDrivingLicenseNumber('KA0320210045812')).toBeNull();
    expect(validateDrivingLicenseNumber('123')).toMatch(
      /valid Indian Driving Licence/i
    );

    expect(
      validateFutureDate('2027-06-30', 'Insurance expiry date', refDate)
    ).toBeNull();
    expect(
      validateFutureDate('2026-12-24', 'Licence expiry date', refDate)
    ).toMatch(/future date/i);
    expect(
      validateFutureDate('2025-01-01', 'Insurance expiry date', refDate)
    ).toMatch(/future date/i);
  });

  it('enforces two-wheeler payload limits (1-50 kg) and box dimensions', () => {
    expect(validateTwoWheelerPayloadKg(1)).toBeNull();
    expect(validateTwoWheelerPayloadKg(25)).toBeNull();
    expect(validateTwoWheelerPayloadKg(50)).toBeNull();
    expect(validateTwoWheelerPayloadKg(0)).toMatch(/between 1 and 50 kg/i);
    expect(validateTwoWheelerPayloadKg(51)).toMatch(/between 1 and 50 kg/i);

    expect(validateCargoDimensionFt(1.6, 'Box length')).toBeNull();
    expect(validateCargoDimensionFt(0.2, 'Box length')).toMatch(/0\.5 ft and 3\.5 ft/i);
    expect(validateCargoDimensionFt(5, 'Box width')).toMatch(/0\.5 ft and 3\.5 ft/i);
  });

  it('rejects unsupported document MIME types, empty files, and >5 MB files', () => {
    expect(
      getDocumentFileError(
        new File(['img'], 'rc.jpg', { type: 'image/jpeg' })
      )
    ).toBeNull();
    expect(
      getDocumentFileError(
        new File(['%PDF'], 'dl.pdf', { type: 'application/pdf' })
      )
    ).toBeNull();

    expect(
      getDocumentFileError(new File(['txt'], 'bad.txt', { type: 'text/plain' }))
    ).toMatch(/JPEG, PNG, or PDF/i);

    expect(
      getDocumentFileError(new File([], 'empty.png', { type: 'image/png' }))
    ).toMatch(/empty/i);

    const oversized = new File(
      [new Uint8Array(5 * 1024 * 1024 + 1)],
      'oversized.pdf',
      { type: 'application/pdf' }
    );
    expect(getDocumentFileError(oversized)).toMatch(/5 MB/i);
  });

  it('allows omitting document uploads when requireDocuments is false and enforces when true', () => {
    const values = {
      fullName: 'Sumit Driver',
      phoneE164: '+919900004321',
      operatingCity: 'Bengaluru',
      governmentIdType: 'AADHAAR',
      governmentIdNumber: 'XXXX-XXXX-4321',
      licenseNumber: 'KA0320220004321',
      licenseExpiryDate: '2032-12-31',
      licenseClass: 'MCWG',
      bankAccountHolder: 'Sumit Driver',
      bankName: 'HDFC Bank',
      bankAccountNumber: 'XXXXXXXX7412',
      bankIfscCode: 'HDFC0001234',
      bankUpiId: '',
      declarationAccepted: true,
    };
    const docs = {
      identityProof: { type: 'identityProof', label: 'Identity Proof', required: true, status: 'NOT_SUBMITTED' },
    };

    expect(
      validateOnboardingForm(values, docs, refDate, { requireDocuments: false }).isValid
    ).toBe(true);
    const strict = validateOnboardingForm(values, docs, refDate, { requireDocuments: true });
    expect(strict.isValid).toBe(false);
    expect(strict.errors.documents).toMatch(/Upload all required documents/i);
  });
});
