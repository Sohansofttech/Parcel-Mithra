import {
  TWO_WHEELER_TYPES,
  VEHICLE_CATEGORY_TWO_WHEELER,
} from '@/constants/appConstants';
import {
  ALLOWED_DOCUMENT_MIME_TYPES,
  MAX_DOCUMENT_SIZE_BYTES,
} from '@/services/driver/driverOnboardingService';

export const INDIAN_PHONE_REGEX = /^\+91[6-9]\d{9}$/;
export const VEHICLE_REG_REGEX = /^[A-Z]{2}\d{1,2}[A-Z]{1,3}\d{4}$/;
export const AADHAAR_RAW_REGEX = /^\d{12}$/;
export const AADHAAR_MASKED_REGEX = /^(X{4}-?X{4}-?|\*{4}-?\*{4}-?)\d{4}$/i;
export const PAN_REGEX = /^[A-Z]{5}\d{4}[A-Z]$/;
export const PAN_MASKED_REGEX = /^X{5}\d{4}[A-Z]$/i;
export const VOTER_ID_REGEX = /^[A-Z]{3}\d{7}$/;
export const DRIVING_LICENSE_REGEX = /^[A-Z]{2}\d{2}[A-Z0-9]{9,13}$/;
export const IFSC_REGEX = /^[A-Z]{4}0[A-Z0-9]{6}$/;
export const BANK_ACCOUNT_REGEX = /^\d{9,18}$/;
export const MASKED_BANK_ACCOUNT_REGEX = /^X{4,14}\d{4}$/i;
export const UPI_ID_REGEX = /^[a-zA-Z0-9._-]{2,}@[a-zA-Z]{2,}$/;
export const OTP_CODE_REGEX = /^\d{4,6}$/;
export const REQUIRE_DOCUMENT_UPLOADS =
  String(import.meta.env.VITE_REQUIRE_DOCUMENT_UPLOADS || 'false').toLowerCase() === 'true';

export function normalizeAlphaNumeric(value = '') {
  return String(value).replace(/[\s-]+/g, '').toUpperCase().trim();
}

export function validateFullName(value) {
  const trimmed = String(value || '').trim();
  if (trimmed.length < 2) {
    return 'Full name must be at least 2 characters.';
  }
  if (!/^[a-zA-Z.\s'-]+$/.test(trimmed)) {
    return 'Full name can only contain letters, spaces, dots, hyphens, or apostrophes.';
  }
  return null;
}

export function validateIndianPhone(
  value,
  { required = true, label = 'Phone number' } = {}
) {
  const trimmed = String(value || '').trim();
  if (!trimmed) {
    return required ? `${label} is required.` : null;
  }
  if (!INDIAN_PHONE_REGEX.test(trimmed)) {
    return `${label} must be in Indian E.164 format (+91XXXXXXXXXX).`;
  }
  return null;
}

export function validateEmergencyContact(value, primaryPhone = '') {
  const trimmed = String(value || '').trim();
  if (!trimmed) {
    return null;
  }
  const phoneError = validateIndianPhone(trimmed, {
    required: false,
    label: 'Emergency contact',
  });
  if (phoneError) {
    return phoneError;
  }
  if (trimmed === String(primaryPhone || '').trim()) {
    return 'Emergency contact must differ from your primary phone number.';
  }
  return null;
}

export function validateGovernmentId(idType, value) {
  const trimmed = String(value || '').trim();
  if (!trimmed) {
    return 'Government ID number is required.';
  }

  if (idType === 'AADHAAR') {
    const compact = trimmed.replace(/\s+/g, '');
    if (
      !AADHAAR_RAW_REGEX.test(compact) &&
      !AADHAAR_MASKED_REGEX.test(compact)
    ) {
      return 'Enter a valid 12-digit Aadhaar number (or masked XXXX-XXXX-1234).';
    }
    return null;
  }

  if (idType === 'PAN') {
    const normalized = normalizeAlphaNumeric(trimmed);
    if (!PAN_REGEX.test(normalized) && !PAN_MASKED_REGEX.test(normalized)) {
      return 'Enter a valid 10-character PAN (e.g. ABCDE1234F).';
    }
    return null;
  }

  if (idType === 'VOTER_ID') {
    const normalized = normalizeAlphaNumeric(trimmed);
    if (!VOTER_ID_REGEX.test(normalized)) {
      return 'Enter a valid Voter ID (e.g. ABC1234567).';
    }
    return null;
  }

  return 'Select a valid Government ID type (Aadhaar, PAN, or Voter ID).';
}

export function maskGovernmentId(idType, value) {
  const trimmed = String(value || '').trim();
  if (!trimmed) return '';
  if (idType === 'AADHAAR') {
    const digits = trimmed.replace(/\D/g, '');
    if (digits.length >= 4) {
      return `XXXX-XXXX-${digits.slice(-4)}`;
    }
  }
  if (idType === 'PAN') {
    const normalized = normalizeAlphaNumeric(trimmed);
    if (normalized.length === 10) {
      return `XXXXX${normalized.slice(5)}`;
    }
  }
  return normalizeAlphaNumeric(trimmed);
}

export function validateDrivingLicenseNumber(value) {
  const normalized = normalizeAlphaNumeric(value);
  if (!normalized) {
    return 'Driving Licence number is required.';
  }
  if (!DRIVING_LICENSE_REGEX.test(normalized)) {
    return 'Enter a valid Indian Driving Licence number (e.g. KA0320210045812).';
  }
  return null;
}

export function validateFutureDate(value, label = 'Expiry date', referenceDate = new Date()) {
  const trimmed = String(value || '').trim();
  if (!trimmed) {
    return `${label} is required.`;
  }
  const parsed = new Date(`${trimmed}T00:00:00`);
  if (Number.isNaN(parsed.getTime())) {
    return `Enter a valid ${label.toLowerCase()}.`;
  }

  const todayStart = new Date(
    referenceDate.getFullYear(),
    referenceDate.getMonth(),
    referenceDate.getDate()
  );
  if (parsed <= todayStart) {
    return `${label} must be a future date (not expired).`;
  }
  return null;
}

export function validateVehicleRegistration(value) {
  const normalized = normalizeAlphaNumeric(value);
  if (!normalized) {
    return 'Vehicle registration number is required.';
  }
  if (!VEHICLE_REG_REGEX.test(normalized)) {
    return 'Enter a valid Indian registration plate (e.g. KA01AB1234).';
  }
  return null;
}

export function validateTwoWheelerPayloadKg(value) {
  const num = Number(value);
  if (value === '' || value === null || value === undefined || Number.isNaN(num)) {
    return 'Payload capacity (kg) is required.';
  }
  if (num < 1 || num > 50) {
    return 'Two-wheeler parcel payload capacity must be between 1 and 50 kg.';
  }
  return null;
}

export function validateCargoDimensionFt(value, label = 'Dimension') {
  const num = Number(value);
  if (value === '' || value === null || value === undefined || Number.isNaN(num)) {
    return `${label} (ft) is required.`;
  }
  if (num < 0.5 || num > 3.5) {
    return `${label} must be between 0.5 ft and 3.5 ft for a two-wheeler box.`;
  }
  return null;
}

export function getDocumentFileError(file) {
  if (!file) {
    return 'Select a file to upload.';
  }
  if (!ALLOWED_DOCUMENT_MIME_TYPES.includes(file.type)) {
    return 'Only JPEG, PNG, or PDF files are allowed.';
  }
  if (typeof file.size !== 'number' || file.size <= 0) {
    return 'Selected file is empty.';
  }
  if (file.size > MAX_DOCUMENT_SIZE_BYTES) {
    return 'File size must be 5 MB or smaller.';
  }
  return null;
}

export function validateIfscCode(value) {
  const normalized = normalizeAlphaNumeric(value);
  if (!normalized) {
    return 'IFSC code is required for weekly bank payouts.';
  }
  if (!IFSC_REGEX.test(normalized)) {
    return 'Enter a valid 11-character IFSC code (e.g. HDFC0001234).';
  }
  return null;
}

export function validateBankAccountNumber(value) {
  const compact = String(value || '').replace(/\s+/g, '');
  if (!compact) {
    return 'Bank account number is required.';
  }
  if (
    !BANK_ACCOUNT_REGEX.test(compact) &&
    !MASKED_BANK_ACCOUNT_REGEX.test(compact)
  ) {
    return 'Enter a valid 9 to 18 digit bank account number.';
  }
  return null;
}

export function maskBankAccountNumber(value) {
  const compact = String(value || '').replace(/\s+/g, '');
  if (!compact) return '';
  if (MASKED_BANK_ACCOUNT_REGEX.test(compact)) {
    return compact.toUpperCase();
  }
  if (compact.length >= 4) {
    return `${'X'.repeat(Math.max(4, compact.length - 4))}${compact.slice(-4)}`;
  }
  return compact;
}

export function validateUpiId(value) {
  const trimmed = String(value || '').trim();
  if (!trimmed) {
    return null;
  }
  if (!UPI_ID_REGEX.test(trimmed)) {
    return 'Enter a valid UPI ID (e.g. karthik@okhdfcbank).';
  }
  return null;
}

export function validateOtpCode(value, label = 'Verification code') {
  const trimmed = String(value || '').trim();
  if (!trimmed) {
    return `${label} is required.`;
  }
  if (!OTP_CODE_REGEX.test(trimmed)) {
    return `${label} must be a 4 to 6 digit numeric code.`;
  }
  return null;
}

export function validateOnboardingForm(
  values,
  documents = {},
  referenceDate = new Date(),
  options = {}
) {
  const errors = {};

  const fullNameError = validateFullName(values.fullName);
  if (fullNameError) errors.fullName = fullNameError;

  const phoneError = validateIndianPhone(values.phoneE164, {
    required: true,
    label: 'Phone number',
  });
  if (phoneError) errors.phoneE164 = phoneError;

  if (String(values.operatingCity || '').trim() !== 'Bengaluru') {
    errors.operatingCity = 'Operating city must be Bengaluru.';
  }

  const govIdError = validateGovernmentId(
    values.governmentIdType,
    values.governmentIdNumber
  );
  if (govIdError) errors.governmentIdNumber = govIdError;

  const dlError = validateDrivingLicenseNumber(values.licenseNumber);
  if (dlError) errors.licenseNumber = dlError;

  const dlExpiryError = validateFutureDate(
    values.licenseExpiryDate,
    'Driving Licence expiry date',
    referenceDate
  );
  if (dlExpiryError) errors.licenseExpiryDate = dlExpiryError;

  if (values.licenseClass !== 'MCWG' && values.licenseClass !== 'MCWOG') {
    errors.licenseClass = 'Select a valid two-wheeler licence class (MCWG or MCWOG).';
  }

  if (!String(values.bankAccountHolder || '').trim()) {
    errors.bankAccountHolder = 'Account holder name is required for bank payouts.';
  }

  if (!String(values.bankName || '').trim()) {
    errors.bankName = 'Bank name is required.';
  }

  const accountErr = validateBankAccountNumber(values.bankAccountNumber);
  if (accountErr) errors.bankAccountNumber = accountErr;

  const ifscErr = validateIfscCode(values.bankIfscCode);
  if (ifscErr) errors.bankIfscCode = ifscErr;

  const upiErr = validateUpiId(values.bankUpiId);
  if (upiErr) errors.bankUpiId = upiErr;

  const requireDocuments = options.requireDocuments ?? REQUIRE_DOCUMENT_UPLOADS;
  if (requireDocuments) {
    const missingRequiredDocs = Object.values(documents)
      .filter((doc) => doc.required && doc.status === 'NOT_SUBMITTED')
      .map((doc) => doc.label || doc.type);

    if (missingRequiredDocs.length > 0) {
      errors.documents = `Upload all required documents before submitting: ${missingRequiredDocs.join(', ')}.`;
    }
  }

  if (!values.declarationAccepted) {
    errors.declarationAccepted =
      'Confirm the compliance declaration before submitting for verification.';
  }

  return {
    isValid: Object.keys(errors).length === 0,
    errors,
  };
}

export function validateVehicleForm(values, referenceDate = new Date()) {
  const errors = {};

  if (values.category !== VEHICLE_CATEGORY_TWO_WHEELER) {
    errors.category = 'Only TWO_WHEELER vehicles are permitted.';
  }

  if (!TWO_WHEELER_TYPES.includes(values.twoWheelerType)) {
    errors.twoWheelerType = 'Select Scooter, Motorcycle, or Electric Two-Wheeler.';
  }

  if (!String(values.make || '').trim()) {
    errors.make = 'Vehicle make is required.';
  }

  if (!String(values.model || '').trim()) {
    errors.model = 'Vehicle model is required.';
  }

  const regError = validateVehicleRegistration(values.registrationNumber);
  if (regError) errors.registrationNumber = regError;

  const payloadError = validateTwoWheelerPayloadKg(values.payloadCapacityKg);
  if (payloadError) errors.payloadCapacityKg = payloadError;

  const lengthError = validateCargoDimensionFt(values.lengthFt, 'Box length');
  if (lengthError) errors.lengthFt = lengthError;

  const widthError = validateCargoDimensionFt(values.widthFt, 'Box width');
  if (widthError) errors.widthFt = widthError;

  const heightError = validateCargoDimensionFt(values.heightFt, 'Box height');
  if (heightError) errors.heightFt = heightError;

  if (!String(values.insurancePolicyNumber || '').trim()) {
    errors.insurancePolicyNumber = 'Insurance policy number is required.';
  }

  const insExpiryError = validateFutureDate(
    values.insuranceExpiryDate,
    'Insurance expiry date',
    referenceDate
  );
  if (insExpiryError) errors.insuranceExpiryDate = insExpiryError;

  return {
    isValid: Object.keys(errors).length === 0,
    errors,
  };
}
