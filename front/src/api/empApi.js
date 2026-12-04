import axios from 'axios';
const API = '/api/emp';
export const getAllEmps = () => axios.get(`${API}/selectAll`);
export const getEmpById = empno => axios.get(`${API}/select/${empno}`);
export const checkEmpNumber = empno => axios.get(`${API}/check`, { params: { empno } });
export const createEmp = emp => axios.post(`${API}/insert`, emp);
export const updateEmp = (empno, emp) => axios.put(`${API}/update/${empno}`, emp);
export const deleteEmp = empno => axios.delete(`${API}/delete/${empno}`);
