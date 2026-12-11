import axios from 'axios';

// The shared security interceptor supplies the existing session CSRF token.
export const turn=(body,signal)=>axios.post('/api/chatbot/emp-count',body,{signal});
export const reset=signal=>axios.post('/api/chatbot/emp-count/reset',{}, {signal});
