import assert from 'node:assert/strict';
import test from 'node:test';
import {
  OFFLINE_ERROR_MESSAGE,
  TIMEOUT_ERROR_MESSAGE,
  fallbackErrorMessage,
  isOfflineErrorMessage,
  mapNetworkErrorMessage,
  resolveApiErrorMessage,
} from './apiErrors.ts';

test('fallbackErrorMessage maps known HTTP status codes and unknown default', () => {
  assert.equal(
    fallbackErrorMessage(400),
    'Please check your input and try again.'
  );
  assert.equal(
    fallbackErrorMessage(401),
    'Invalid credentials or expired session.'
  );
  assert.equal(
    fallbackErrorMessage(403),
    'You do not have permission to perform this action.'
  );
  assert.equal(
    fallbackErrorMessage(409),
    'An account with those details already exists.'
  );
  assert.equal(
    fallbackErrorMessage(429),
    'Too many attempts. Please wait a few minutes and try again.'
  );
  assert.equal(
    fallbackErrorMessage(503),
    'Server is busy right now. Please try again shortly.'
  );
  assert.equal(
    fallbackErrorMessage(500),
    'Something went wrong. Please try again.'
  );
  assert.equal(
    fallbackErrorMessage(418),
    'Something went wrong. Please try again.'
  );
});

test('resolveApiErrorMessage prefers non-blank server message and falls back otherwise', () => {
  assert.equal(
    resolveApiErrorMessage(409, { message: '  Insufficient stock.  ' }),
    'Insufficient stock.'
  );
  assert.equal(
    resolveApiErrorMessage(400, { message: '   ' }),
    fallbackErrorMessage(400)
  );
  assert.equal(resolveApiErrorMessage(403, null), fallbackErrorMessage(403));
  assert.equal(
    resolveApiErrorMessage(503, 'not-an-object'),
    fallbackErrorMessage(503)
  );
});

test('mapNetworkErrorMessage distinguishes AbortError timeouts from offline errors', () => {
  const abortError = new Error('aborted');
  abortError.name = 'AbortError';
  assert.equal(mapNetworkErrorMessage(abortError), TIMEOUT_ERROR_MESSAGE);
  assert.equal(
    mapNetworkErrorMessage(new TypeError('Network request failed')),
    OFFLINE_ERROR_MESSAGE
  );
  assert.equal(mapNetworkErrorMessage(null), OFFLINE_ERROR_MESSAGE);
});

test('isOfflineErrorMessage detects offline/timeout banners and ignores regular errors', () => {
  assert.equal(isOfflineErrorMessage(OFFLINE_ERROR_MESSAGE), true);
  assert.equal(isOfflineErrorMessage(TIMEOUT_ERROR_MESSAGE), true);
  assert.equal(isOfflineErrorMessage('Please check your connection.'), true);
  assert.equal(isOfflineErrorMessage(null), false);
  assert.equal(
    isOfflineErrorMessage('Invalid credentials or expired session.'),
    false
  );
});
