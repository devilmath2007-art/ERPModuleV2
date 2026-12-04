import axios from 'axios';
const API = '/api/emp2';
export const getAllScores = params => axios.get(`${API}/selectAll`, { params });
export const getScoreById = no => axios.get(`${API}/select/${no}`);
export const getStatistics = params => axios.get(`${API}/statistics`, { params });
export const createScore = score => axios.post(`${API}/insert`, score);
export const updateScore = (no, score) => axios.put(`${API}/update/${no}`, score);
export const deleteScore = no => axios.delete(`${API}/delete/${no}`);
export const uploadScores = (file, dateMode = 'auto', uploadDate = '') => {
  const data = new FormData(); data.append('file', file);
  data.append('dateMode', dateMode);
  if (dateMode === 'manual') data.append('uploadDate', uploadDate);
  return axios.post(`${API}/upload`, data);
};
