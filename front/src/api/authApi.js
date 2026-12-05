import axios from 'axios';

export const getCurrentUser = signal => axios.get('/api/auth/me', { signal, timeout: 5000 });
