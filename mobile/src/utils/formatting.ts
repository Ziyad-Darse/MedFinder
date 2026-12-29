export function formatEtb(amount: number): string {
  if (typeof amount !== 'number' || !Number.isFinite(amount)) {
    return '0.00 ETB';
  }
  return `${amount.toFixed(2)} ETB`;
}

export function formatStatusLabel(status: string): string {
  const trimmed = status.trim();
  if (!trimmed) {
    return '';
  }
  return trimmed.charAt(0).toUpperCase() + trimmed.slice(1).toLowerCase();
}

export function formatPharmacyLabel(
  pharmacyId: number,
  pharmacyName?: string | null
): string {
  const trimmed = typeof pharmacyName === 'string' ? pharmacyName.trim() : '';
  return trimmed || `Pharmacy #${pharmacyId}`;
}

export function formatCustomerLabel(
  customerId: number,
  customerName?: string | null
): string {
  const trimmed = typeof customerName === 'string' ? customerName.trim() : '';
  return trimmed || `Customer #${customerId}`;
}

export function formatMedicineLabel(
  medicineId: number,
  medicineName?: string | null
): string {
  const trimmed = typeof medicineName === 'string' ? medicineName.trim() : '';
  return trimmed || `Medicine #${medicineId}`;
}
