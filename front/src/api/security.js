import axios from 'axios';

// 기존 API와 CSV 업로드에 세션 CSRF 토큰을 전달한다.
axios.interceptors.request.use(async config => {
  if (['post', 'put', 'patch', 'delete'].includes(config.method?.toLowerCase())) {
    const { data } = await axios.get('/api/csrf');
    config.headers.set(data.headerName, data.token);
  }
  return config;
});

axios.interceptors.response.use(response => response, error => {
  if ([401, 403].includes(error?.response?.status) && error.config?.url !== '/api/auth/me'
      && !(error.response.status===403&&error.config?.url?.startsWith('/api/emp3/'))) {
    window.dispatchEvent(new Event('erp-auth-changed'));
  }
  return Promise.reject(error);
});
