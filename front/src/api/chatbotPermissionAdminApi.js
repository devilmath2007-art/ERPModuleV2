import axios from 'axios';
export const getChatbotPermission=id=>axios.get(`/api/admin/accounts/${id}/chatbot-permission`);
export const saveChatbotPermission=(id,body)=>axios.put(`/api/admin/accounts/${id}/chatbot-permission`,body);
