import axios from 'axios';
export const getAuditEntries = (params, signal) => axios.get('/api/admin/audit', { params, signal });
