import axios from 'axios';
export const options=dataset=>axios.get('/api/admin/emp3/grant-options',{params:{dataset}});
export const list=(id,dataset)=>axios.get(`/api/admin/accounts/${id}/emp3-grants`,{params:{dataset}});
export const grant=(id,body)=>axios.post(`/api/admin/accounts/${id}/emp3-grants`,body);
export const revoke=(id,grantId,body)=>axios.post(`/api/admin/accounts/${id}/emp3-grants/${encodeURIComponent(grantId)}/revoke`,body);
export const batch=(id,body)=>axios.post(`/api/admin/accounts/${id}/emp3-grants/batch`,body);
