import { describe, it } from 'node:test';
import assert from 'node:assert/strict';
import {
  normalizeEmail,
  validateUserId,
  validateFullName,
  validateEmail,
  validateIndianMobileInput,
  validatePasswordPolicy,
  validateTotpCode,
  validateRecoveryCodeInput,
} from './authValidation.js';

describe('authValidation', () => {
  it('validates user ID rules (4-20 alphanumeric + underscore)', () => {
    assert.equal(validateUserId('alice_01'), null);
    assert.ok(validateUserId('abc'));
    assert.ok(validateUserId('a'.repeat(21)));
    assert.ok(validateUserId('alice smith'));
    assert.ok(validateUserId('alice@01'));
  });

  it('validates full name and email normalization/format', () => {
    assert.equal(validateFullName('Alice Sharma'), null);
    assert.ok(validateFullName('   '));
    assert.equal(normalizeEmail('  Alice@Example.COM  '), 'alice@example.com');
    assert.equal(validateEmail('alice@example.com'), null);
    assert.ok(validateEmail('not-an-email'));
  });

  it('validates Indian mobile number input formats', () => {
    assert.equal(validateIndianMobileInput('9876543210'), null);
    assert.equal(validateIndianMobileInput('+919876543210'), null);
    assert.equal(validateIndianMobileInput('919876543210'), null);
    assert.equal(validateIndianMobileInput('+91 98765 43210'), null);
    assert.ok(validateIndianMobileInput('12345'));
    assert.ok(validateIndianMobileInput('5123456789'));
    assert.ok(validateIndianMobileInput('+14155552671'));
  });

  it('enforces 4-72 char password policy with complexity, no outer whitespace, and confirmation match', () => {
    assert.ok(validatePasswordPolicy('Aa1', 'Aa1')); // 3 chars fails
    assert.equal(validatePasswordPolicy('Aa1!', 'Aa1!'), null); // exactly 4 chars passes
    assert.equal(validatePasswordPolicy('StrongPass@123', 'StrongPass@123'), null); // >4 chars passes
    assert.ok(validatePasswordPolicy(' Aa1!', ' Aa1!'));
    assert.ok(validatePasswordPolicy('alllowercase@123', 'alllowercase@123'));
    assert.ok(validatePasswordPolicy('NoSpecialChar123', 'NoSpecialChar123'));
    assert.ok(validatePasswordPolicy('Aa1!', 'Bb2@'));
  });

  it('validates 6-digit TOTP codes and recovery codes', () => {
    assert.equal(validateTotpCode('123456'), null);
    assert.ok(validateTotpCode('12345'));
    assert.ok(validateTotpCode('12ab56'));
    assert.equal(validateRecoveryCodeInput('ABCD-EFGH-JKLM'), null);
    assert.equal(validateRecoveryCodeInput('abcdefghjklm'), null);
    assert.ok(validateRecoveryCodeInput('BAD'));
  });
});
