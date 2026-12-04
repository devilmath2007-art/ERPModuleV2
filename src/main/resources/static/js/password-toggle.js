(() => {
    document.querySelectorAll('[data-password-toggle]').forEach(button => {
        button.addEventListener('click', () => {
            const input = document.getElementById(button.dataset.passwordToggle);
            const visible = input.type === 'password';
            input.type = visible ? 'text' : 'password';
            button.setAttribute('aria-pressed', String(visible));
            button.setAttribute('aria-label', visible ? '비밀번호 숨김' : '비밀번호 표시');
            const slash = button.querySelector('[data-eye-slash]');
            if (slash) slash.style.display = visible ? '' : 'none';
        });
    });
})();
