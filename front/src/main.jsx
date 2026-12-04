import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import 'bootstrap/dist/css/bootstrap.min.css'
import App from './App.jsx'
import './api/security.js'
import { startHomeDescriptions } from './homeDescriptions.js'
import Register from './auth/Register.jsx'
import { startApprovalNotifications } from './approvalNotifications.js'

const root = document.getElementById('root');
if(root?.dataset.page !== 'register') startApprovalNotifications();
if (root) createRoot(root).render(
  <StrictMode>
    {root.dataset.page === 'register' ? <Register /> : <App />}
  </StrictMode>,
)
else startHomeDescriptions();
