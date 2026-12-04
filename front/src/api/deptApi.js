import axios from 'axios';
const API = '/api/dept';
export const getAllDepts = () => axios.get(`${API}/selectAll`);
export const getDeptById = deptno => axios.get(`${API}/select/${deptno}`);
export const createDept = dept => axios.post(`${API}/insert`, dept);
export const updateDept = (deptno, dept) => axios.put(`${API}/update/${deptno}`, dept);
export const deleteDept = deptno => axios.delete(`${API}/delete/${deptno}`);
export const checkDeptNumber = deptno => axios.get(`${API}/check`, { params: { deptno } });
