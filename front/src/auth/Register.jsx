import React, { useState, useRef } from 'react';
import PasswordField from './PasswordField.jsx';
import { registrationErrors } from '../registrationPolicy.js';
import { checkUsername, registerAccount } from '../api/registrationApi.js';

export default function Register() {
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [confirmation, setConfirmation] = useState('');
  const [errors, setErrors] = useState({});
  const [availability, setAvailability] = useState('');
  const [checked, setChecked] = useState('');
  const [busy, setBusy] = useState(false);
  const [checking, setChecking] = useState(false);
  const [message, setMessage] = useState('');
  const [success, setSuccess] = useState(false);
  const revision = useRef(0);
  const submitting = useRef(false);
  const changeUsername = event => {
    revision.current++; setUsername(event.target.value); setChecked(''); setAvailability(''); setChecking(false);
  };
  const check = async () => {
    const invalid = registrationErrors(username, '', '').username;
    if (invalid) { setErrors({username: invalid}); return; }
    const current = ++revision.current;
    setChecking(true); setAvailability(''); setChecked('');
    try {
      const {data} = await checkUsername(username);
      if (current !== revision.current) return;
      setChecked(data.available ? username : '');
      setAvailability(data.available ? '사용 가능한 아이디입니다.' : '이미 사용 중인 아이디입니다.');
    } catch { if (current === revision.current) setAvailability('중복 확인에 실패했습니다. 다시 시도하세요.'); }
    finally { if (current === revision.current) setChecking(false); }
  };
  const submit = async event => {
    event.preventDefault();
    if (submitting.current) return;
    const invalid = registrationErrors(username, password, confirmation);
    if (!invalid.username && checked !== username) invalid.username = '아이디 중복 확인을 완료하세요.';
    setErrors(invalid); setMessage('');
    if (Object.keys(invalid).length) return;
    submitting.current = true; setBusy(true);
    try {
      await registerAccount({username, password, confirmation});
      setPassword(''); setConfirmation(''); setSuccess(true);
      setMessage('회원가입이 완료되었습니다. DEVELOPER 승인 후 로그인할 수 있습니다.');
    } catch (error) {
      setMessage(error?.response?.data?.message || '회원가입에 실패했습니다. 잠시 후 다시 시도하세요.');
      setErrors(error?.response?.data?.fieldErrors || {});
      if (error?.response?.status === 409) { setChecked(''); setAvailability('이미 사용 중인 아이디인지 다시 확인하세요.'); }
    } finally { submitting.current = false; setBusy(false); }
  };
  return <section>
    <p>가입 후 DEVELOPER의 승인이 필요합니다. 승인되면 USER 조회 권한으로 이용합니다.</p>
    <p id="password-policy">비밀번호: 10~64자, 영문 대문자·소문자·숫자·ASCII 특수문자 각 1개 이상. 공백은 사용할 수 없습니다.</p>
    {message && <p role={success ? 'status' : 'alert'}>{message}</p>}
    {!success && <form onSubmit={submit} noValidate>
      <fieldset disabled={busy}>
        <div className="mb-3"><label htmlFor="register-username">아이디</label>
          <input id="register-username" name="username" autoComplete="username" value={username} onChange={changeUsername}
            required maxLength={50} aria-invalid={!!errors.username} aria-describedby="username-help" />
          <button type="button" disabled={checking} onClick={check}>중복 확인</button>
          <p id="username-help">영문, 숫자, 밑줄, 점, 하이픈 1~50자</p>
          {errors.username && <p role="alert">{errors.username}</p>}
          {availability && <p role="status">{availability}</p>}
        </div>
        <PasswordField id="register-password" label="비밀번호" value={password} onChange={event => setPassword(event.target.value)} error={errors.password} />
        <PasswordField id="register-confirmation" label="비밀번호 확인" value={confirmation} onChange={event => setConfirmation(event.target.value)} error={errors.confirmation} />
        <button type="submit" disabled={busy || checking}>{busy ? '가입 처리 중...' : '회원가입 신청'}</button>
      </fieldset>
    </form>}
    {success && <a href="/login">로그인 화면으로</a>}
  </section>;
}
