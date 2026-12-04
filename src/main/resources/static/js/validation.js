document.querySelectorAll('form[data-validate]').forEach(form => {
    const fields = [...form.querySelectorAll('input, select, textarea')];
    const deptno = fields.find(field => field.hasAttribute('data-deptno'));
    const checkUrl = deptno?.dataset.checkUrl;
    const submitButtons = [...form.querySelectorAll('button[type="submit"], input[type="submit"], button:not([type])')];
    let checkVersion = 0;
    let checkedValue = null;
    let checking = false;
    let duplicateMessage = '';
    let request = null;
    const numberValue = () => String(Number(deptno.value.trim()));

    function updateSubmitState() {
        if (!checkUrl) return;
        const blocked = checking || checkedValue !== numberValue() || fields.some(field => !field.validity.valid);
        submitButtons.forEach(button => { button.disabled = blocked; });
    }

    function validate(field, required) {
        field.setCustomValidity('');
        if (field === deptno) {
            const value = field.value.trim();
            if (!value) field.setCustomValidity('부서 번호를 입력하세요.');
            else if (!/^\d+$/.test(value)) field.setCustomValidity('부서 번호는 정수로 입력하세요.');
            else if (Number(value) < 1 || Number(value) > 99) field.setCustomValidity('부서 번호는 1~99 범위로 입력하세요.');
            else if (duplicateMessage) field.setCustomValidity(duplicateMessage);
        } else if (field.dataset.maxBytes && new TextEncoder().encode(field.value).length > Number(field.dataset.maxBytes)) {
            field.setCustomValidity(`${field.dataset.maxBytes}바이트 이내로 입력하세요.`);
        } else if (field.required && !field.value.trim() && required) {
            field.setCustomValidity('필수 입력 항목입니다.');
        }
        const message = field !== deptno && field.validity.valueMissing && !required ? '' : field.validationMessage;
        const error = document.getElementById(`${field.id}-error`);
        if (error) error.textContent = message || (field === deptno && checkUrl
            ? checking ? '부서 번호 중복 확인 중입니다.' : checkedValue === numberValue() ? '사용 가능한 부서 번호입니다.' : ''
            : '');
        field.setAttribute('aria-invalid', message ? 'true' : 'false');
        updateSubmitState();
        return !message;
    }

    async function checkDepartmentNumber() {
        if (!checkUrl || !validate(deptno, true)) return;
        const value = numberValue();
        const version = ++checkVersion;
        request?.abort();
        request = new AbortController();
        checking = true;
        checkedValue = null;
        duplicateMessage = '';
        validate(deptno, true);
        try {
            const response = await fetch(`${checkUrl}?deptno=${encodeURIComponent(value)}`, {
                method: 'GET', cache: 'no-store', signal: request.signal
            });
            if (!response.ok) throw new Error('Duplicate check failed');
            const result = await response.json();
            if (typeof result.exists !== 'boolean') throw new Error('Invalid duplicate response');
            if (version !== checkVersion) return;
            checkedValue = value;
            duplicateMessage = result.exists ? '이미 등록된 부서 번호입니다.' : '';
        } catch (error) {
            if (version !== checkVersion) return;
            duplicateMessage = '중복 확인에 실패했습니다. 번호를 다시 입력하고 확인하세요.';
        } finally {
            if (version === checkVersion) {
                checking = false;
                validate(deptno, true);
            }
        }
    }

    fields.forEach(field => {
        field.addEventListener('input', () => {
            if (field === deptno && checkUrl) {
                ++checkVersion;
                request?.abort();
                checking = false;
                checkedValue = null;
                duplicateMessage = '';
            }
            validate(field, field === deptno);
        });
        field.addEventListener('blur', () => {
            if (field === deptno && checkUrl) checkDepartmentNumber();
            else validate(field, true);
        });
    });
    form.noValidate = true;
    form.addEventListener('submit', event => {
        const results = fields.map(field => validate(field, true));
        if (results.includes(false) || (checkUrl && (checking || checkedValue !== numberValue()))) {
            event.preventDefault();
            if (results.includes(false)) fields[results.indexOf(false)].focus();
            else if (!checking) { deptno.focus(); checkDepartmentNumber(); }
        }
    });
    updateSubmitState();
});
