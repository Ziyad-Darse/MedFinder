import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import test from 'node:test';
import {
  AUTH_LIMITS,
  validateEmail,
  validateLoginPassword,
  validateRegisterPassword,
  validateRequired,
} from './authValidation.ts';

test('AUTH_LIMITS matches backend Supabase Edge Function router constants', () => {
  const routerPath = resolve(
    import.meta.dirname,
    '../../../supabase/functions/medfinder-api/router.ts'
  );
  const routerSource = readFileSync(routerPath, 'utf8');

  const expectedPairs = [
    ['MAX_USERNAME_LENGTH', AUTH_LIMITS.USERNAME_MAX],
    ['MAX_EMAIL_LENGTH', AUTH_LIMITS.EMAIL_MAX],
    ['MIN_PASSWORD_LENGTH', AUTH_LIMITS.PASSWORD_MIN],
    ['MAX_PASSWORD_LENGTH', AUTH_LIMITS.PASSWORD_MAX],
    ['MAX_PHONE_LENGTH', AUTH_LIMITS.PHONE_MAX],
    ['MAX_ADDRESS_LENGTH', AUTH_LIMITS.ADDRESS_MAX],
    ['MAX_PHARMACY_NAME_LENGTH', AUTH_LIMITS.PHARMACY_NAME_MAX],
    ['MAX_OPENING_HOURS_LENGTH', AUTH_LIMITS.OPENING_HOURS_MAX],
  ];

  for (const [constantName, mobileLimit] of expectedPairs) {
    const pattern = new RegExp(`const\\s+${constantName}\\s*=\\s*(\\d+);`);
    const match = routerSource.match(pattern);
    assert.ok(match, `Missing ${constantName} in router.ts`);
    assert.equal(
      Number(match[1]),
      mobileLimit,
      `Mismatch between mobile ${constantName} (${mobileLimit}) and backend (${match[1]})`
    );
  }
});

test('validateRequired rejects empty and whitespace-only values with field label', () => {
  assert.equal(
    validateRequired('', 'Username', AUTH_LIMITS.USERNAME_MAX),
    'Username is required.'
  );
  assert.equal(
    validateRequired('   \t\n  ', 'Pharmacy name', AUTH_LIMITS.PHARMACY_NAME_MAX),
    'Pharmacy name is required.'
  );
});

test('validateRequired trims surrounding whitespace before enforcing maxLength', () => {
  const atLimit = 'a'.repeat(AUTH_LIMITS.USERNAME_MAX);
  assert.equal(
    validateRequired(`  ${atLimit}  `, 'Username', AUTH_LIMITS.USERNAME_MAX),
    null
  );

  const overLimit = 'a'.repeat(AUTH_LIMITS.USERNAME_MAX + 1);
  assert.equal(
    validateRequired(overLimit, 'Username', AUTH_LIMITS.USERNAME_MAX),
    `Username must not exceed ${AUTH_LIMITS.USERNAME_MAX} characters.`
  );
});

test('validateRequired enforces limits for pharmacy registration fields', () => {
  assert.equal(
    validateRequired('+251911000000', 'Phone number', AUTH_LIMITS.PHONE_MAX),
    null
  );
  assert.equal(
    validateRequired('1'.repeat(AUTH_LIMITS.PHONE_MAX + 1), 'Phone number', AUTH_LIMITS.PHONE_MAX),
    'Phone number must not exceed 20 characters.'
  );
  assert.equal(
    validateRequired('Mon-Sun 08:00-20:00', 'Opening hours', AUTH_LIMITS.OPENING_HOURS_MAX),
    null
  );
  assert.equal(
    validateRequired('x'.repeat(AUTH_LIMITS.ADDRESS_MAX + 1), 'Address', AUTH_LIMITS.ADDRESS_MAX),
    'Address must not exceed 255 characters.'
  );
});

test('validateEmail accepts valid trimmed emails and rejects malformed values', () => {
  assert.equal(validateEmail('user@example.com'), null);
  assert.equal(validateEmail('  pharmacy.owner+test@sub.example.et  '), null);

  assert.equal(validateEmail(''), 'Email is required.');
  assert.equal(validateEmail('   ', 'Contact email'), 'Contact email is required.');
  assert.equal(validateEmail('not-an-email'), 'Enter a valid email.');
  assert.equal(validateEmail('missing-domain@'), 'Enter a valid email.');
  assert.equal(validateEmail('@missing-local.com'), 'Enter a valid email.');
  assert.equal(validateEmail('bad space@example.com'), 'Enter a valid email.');
  assert.equal(validateEmail('double@@example.com'), 'Enter a valid email.');
  assert.equal(validateEmail('no-tld@localhost'), 'Enter a valid email.');
  assert.equal(
    validateEmail('bad', 'Login email'),
    'Enter a valid login email.'
  );
});

test('validateEmail enforces EMAIL_MAX length limit', () => {
  const domain = '@example.com';
  const exactMax = `${'a'.repeat(AUTH_LIMITS.EMAIL_MAX - domain.length)}${domain}`;
  assert.equal(exactMax.length, AUTH_LIMITS.EMAIL_MAX);
  assert.equal(validateEmail(exactMax), null);

  const tooLong = `${'a'.repeat(AUTH_LIMITS.EMAIL_MAX - domain.length + 1)}${domain}`;
  assert.equal(tooLong.length, AUTH_LIMITS.EMAIL_MAX + 1);
  assert.equal(
    validateEmail(tooLong),
    `Email must not exceed ${AUTH_LIMITS.EMAIL_MAX} characters.`
  );
});

test('validateLoginPassword allows legacy short passwords but rejects empty or oversized input', () => {
  assert.equal(validateLoginPassword(''), 'Password is required.');
  // Login must not block existing accounts with shorter passwords
  assert.equal(validateLoginPassword('abc123'), null);
  assert.equal(validateLoginPassword(' '), null);
  assert.equal(
    validateLoginPassword('p'.repeat(AUTH_LIMITS.PASSWORD_MAX)),
    null
  );
  assert.equal(
    validateLoginPassword('p'.repeat(AUTH_LIMITS.PASSWORD_MAX + 1)),
    `Password must not exceed ${AUTH_LIMITS.PASSWORD_MAX} characters.`
  );
});

test('validateRegisterPassword enforces required, whitespace, min length, and max length', () => {
  assert.equal(validateRegisterPassword(''), 'Password is required.');
  assert.equal(validateRegisterPassword('        '), 'Password is required.');
  assert.equal(
    validateRegisterPassword('1234567'),
    `Password must be at least ${AUTH_LIMITS.PASSWORD_MIN} characters.`
  );
  assert.equal(validateRegisterPassword('12345678'), null);
  assert.equal(
    validateRegisterPassword('p'.repeat(AUTH_LIMITS.PASSWORD_MAX)),
    null
  );
  assert.equal(
    validateRegisterPassword('p'.repeat(AUTH_LIMITS.PASSWORD_MAX + 1)),
    `Password must not exceed ${AUTH_LIMITS.PASSWORD_MAX} characters.`
  );
});

test('validateRequired enforces exact maxLength and maxLength+1 boundaries for all text limits', () => {
  const cases = [
    ['Username', AUTH_LIMITS.USERNAME_MAX],
    ['Phone number', AUTH_LIMITS.PHONE_MAX],
    ['Address', AUTH_LIMITS.ADDRESS_MAX],
    ['Pharmacy name', AUTH_LIMITS.PHARMACY_NAME_MAX],
    ['Opening hours', AUTH_LIMITS.OPENING_HOURS_MAX],
  ];

  for (const [label, max] of cases) {
    assert.equal(validateRequired('a'.repeat(max), label, max), null);
    assert.equal(
      validateRequired('a'.repeat(max + 1), label, max),
      `${label} must not exceed ${max} characters.`
    );
  }
});

test('validateRequired handles Unicode text and trims tabs and newlines', () => {
  assert.equal(
    validateRequired('\t\nፋርማሲ Addis \r\n', 'Pharmacy name', AUTH_LIMITS.PHARMACY_NAME_MAX),
    null
  );
  assert.equal(
    validateRequired('\t\r\n   ', 'Address', AUTH_LIMITS.ADDRESS_MAX),
    'Address is required.'
  );
});

test('validateEmail trims tabs/newlines and handles Unicode local-part cleanly', () => {
  assert.equal(validateEmail('\t user@example.et \n'), null);
  assert.equal(validateEmail('\t\n'), 'Email is required.');
  assert.equal(
    validateEmail(`  ${'a'.repeat(AUTH_LIMITS.EMAIL_MAX - 12)}@example.com  `),
    null
  );
  assert.equal(validateEmail('ሰላም@example.et'), null);
});
