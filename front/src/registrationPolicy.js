export function registrationErrors(username, password, confirmation) {
  const errors = {};
  if (typeof username !== 'string' || username.length < 1 || username.length > 50 || /[^A-Za-z0-9_.-]/.test(username)) errors.username = '아이디는 영문, 숫자, 밑줄, 점, 하이픈으로 1~50자 입력하세요.';
  if (!password || password.length < 10 || password.length > 64) errors.password = '비밀번호는 10~64자로 입력하세요.';
  else if (/[^!-~]/.test(password)) errors.password = '비밀번호에는 공백 없이 영문, 숫자, ASCII 특수문자만 사용하세요.';
  else if (!/[A-Z]/.test(password)) errors.password = '영문 대문자를 1개 이상 포함하세요.';
  else if (!/[a-z]/.test(password)) errors.password = '영문 소문자를 1개 이상 포함하세요.';
  else if (!/[0-9]/.test(password)) errors.password = '숫자를 1개 이상 포함하세요.';
  else if (!/[^A-Za-z0-9]/.test(password)) errors.password = '특수문자를 1개 이상 포함하세요.';
  else if (password === username) errors.password = '비밀번호는 아이디와 다르게 입력하세요.';
  if (confirmation == null || confirmation !== password) errors.confirmation = '비밀번호 확인이 일치하지 않습니다.';
  return errors;
}
