import assert from 'node:assert/strict';
import test from 'node:test';
import {
  formatCustomerLabel,
  formatEtb,
  formatMedicineLabel,
  formatPharmacyLabel,
  formatStatusLabel,
} from './formatting.ts';

test('formatEtb formats prices with 2 decimals and ETB suffix', () => {
  assert.equal(formatEtb(120), '120.00 ETB');
  assert.equal(formatEtb(38.5), '38.50 ETB');
  assert.equal(formatEtb(0), '0.00 ETB');
  assert.equal(formatEtb(Number.NaN), '0.00 ETB');
});

test('formatStatusLabel converts enum status to Title Case', () => {
  assert.equal(formatStatusLabel('PENDING'), 'Pending');
  assert.equal(formatStatusLabel('APPROVED'), 'Approved');
  assert.equal(formatStatusLabel('REJECTED'), 'Rejected');
  assert.equal(formatStatusLabel('CANCELLED'), 'Cancelled');
  assert.equal(formatStatusLabel('  '), '');
});

test('display label formatters prefer trimmed names and fall back to numeric IDs', () => {
  assert.equal(formatPharmacyLabel(385, 'Bole Pharmacy'), 'Bole Pharmacy');
  assert.equal(formatPharmacyLabel(385, '  Bole Pharmacy  '), 'Bole Pharmacy');
  assert.equal(formatPharmacyLabel(385, '   '), 'Pharmacy #385');
  assert.equal(formatPharmacyLabel(385, null), 'Pharmacy #385');
  assert.equal(formatPharmacyLabel(385, undefined), 'Pharmacy #385');

  assert.equal(formatCustomerLabel(559, 'Ziyad1'), 'Ziyad1');
  assert.equal(formatCustomerLabel(559, ''), 'Customer #559');
  assert.equal(formatCustomerLabel(559, undefined), 'Customer #559');

  assert.equal(
    formatMedicineLabel(145, 'Paracetamol (Acetaminophen) 500 mg'),
    'Paracetamol (Acetaminophen) 500 mg'
  );
  assert.equal(formatMedicineLabel(145, null), 'Medicine #145');
});
