(() => {
    const form = document.getElementById('login-form');
    const username = document.getElementById('username');
    const rememberUsername = document.getElementById('remember-username');
    const storageKey = 'erp.rememberedUsername';

    // 브라우저 저장소가 차단되어도 로그인 폼은 정상 제출한다.
    try {
        const remembered = localStorage.getItem(storageKey);
        if (remembered) {
            username.value = remembered.slice(0, 50);
            rememberUsername.checked = true;
        }
    } catch { /* 저장소 사용 불가 */ }

    rememberUsername.addEventListener('change', () => {
        if (!rememberUsername.checked) {
            try { localStorage.removeItem(storageKey); } catch { /* 저장소 사용 불가 */ }
        }
    });

    form.addEventListener('submit', () => {
        try {
            if (rememberUsername.checked) localStorage.setItem(storageKey, username.value);
            else localStorage.removeItem(storageKey);
        } catch { /* 저장소 사용 불가 */ }
    });
})();
