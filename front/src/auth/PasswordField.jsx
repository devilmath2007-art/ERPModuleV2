import React, { useState } from 'react';

export default function PasswordField({ id, label, value, onChange, error, autoComplete = 'new-password' }) {
  const [visible, setVisible] = useState(false);
  return <div className="mb-3">
    <label htmlFor={id}>{label}</label>
    <span className="password-control">
      <input id={id} name={id} type={visible ? 'text' : 'password'} value={value} onChange={onChange}
        autoComplete={autoComplete} required maxLength={64} aria-invalid={!!error} aria-describedby={error ? `${id}-error` : undefined} />
      <button type="button" className="password-toggle" onClick={() => setVisible(current => !current)}
        aria-controls={id} aria-label={`${label} ${visible ? '숨김' : '표시'}`} aria-pressed={visible}>
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <path d="M2 12s4-7 10-7 10 7 10 7-4 7-10 7S2 12 2 12Z" /><circle cx="12" cy="12" r="3" />
          {visible && <path d="m3 3 18 18" />}
        </svg>
      </button>
    </span>
    {error && <p id={`${id}-error`} role="alert">{error}</p>}
  </div>;
}
