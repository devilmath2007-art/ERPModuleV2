import axios from 'axios';
export const checkUsername = username => axios.get('/api/auth/check-username', { params: { username } });
export const registerAccount = data => axios.post('/api/auth/register', data);
export const getPendingAccounts = () => axios.get('/api/admin/accounts/pending');
export const approveAccount = id => axios.post(`/api/admin/accounts/${id}/approve`);
