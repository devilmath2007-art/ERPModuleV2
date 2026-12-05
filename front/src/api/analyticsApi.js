import axios from 'axios';
export const getDistribution = (params, signal) => axios.get('/api/analytics/emp2/distribution', { params, signal, timeout: 8000 });
