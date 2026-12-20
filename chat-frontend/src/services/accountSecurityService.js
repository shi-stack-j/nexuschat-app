import apiClient from './apiClient';

class AccountSecurityService {
  getStatus = async () => {
    return await apiClient.get('/account/security/status');
  };

  startTotpEnrollment = async () => {
    return await apiClient.post('/account/security/totp/enroll', {});
  };

  confirmTotpEnrollment = async (totpCode) => {
    return await apiClient.post('/account/security/totp/confirm', { totpCode });
  };

  changePassword = async (payload) => {
    return await apiClient.post('/account/security/password/change', payload);
  };

  regenerateRecoveryCodes = async (totpCode) => {
    return await apiClient.post('/account/security/recovery-codes/regenerate', { totpCode });
  };
}

const accountSecurityService = new AccountSecurityService();
export default accountSecurityService;
