import axios from 'axios';
export const getAccounts = () => axios.get('/api/admin/accounts');
export const getPermissionCatalog = () => axios.get('/api/admin/permissions');
export const getAccountPermissions = id => axios.get(`/api/admin/accounts/${id}/permissions`);
export const saveAccountPermissions = (id, permissionIds) => axios.put(`/api/admin/accounts/${id}/permissions`, { permissionIds });
export const getUserReads = id => axios.get(`/api/admin/accounts/${id}/read-permissions`);
export const saveUserReads = (id, permissionIds) => axios.put(`/api/admin/accounts/${id}/read-permissions`, { permissionIds });
export const promoteUser = id => axios.post(`/api/admin/accounts/${id}/promote`);
export const demoteOperator = id => axios.post(`/api/admin/accounts/${id}/demote`);
