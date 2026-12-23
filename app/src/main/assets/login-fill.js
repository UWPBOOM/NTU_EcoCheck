// Only receives a one-use MessagePort. Login details never appear in this script or its result.
(function (requestId) {
    'use strict';
    const expected = location.href;
    function isLogin() {
        return window === window.top && location.origin === 'https://authserver.ntu.edu.cn' &&
            location.pathname === '/authserver/login' && location.href === expected;
    }
    if (!isLogin()) return false;

    function visible(input) {
        if (!input || input.disabled || input.readOnly || !input.getClientRects().length) return false;
        const style = getComputedStyle(input);
        return style.visibility === 'visible' && style.opacity !== '0';
    }

    function passwordForm() {
        if (!isLogin() || document.hidden) return null;
        // The SMS form also has #username. Locate the password form first.
        const candidates = Array.from(document.querySelectorAll(
            'form#loginFromId input#password[type="password"][name="userPassword"]'
        )).filter(visible);
        if (candidates.length !== 1) return null;
        const pass = candidates[0];
        const form = pass.form;
        if (!form || form.method !== 'post') return null;
        const action = new URL(form.action || location.href, location.href);
        if (action.origin !== location.origin || action.pathname !== location.pathname) return null;
        const user = form.querySelector('input#username[name="username"][type="text"]');
        if (!visible(user) || user.form !== form || pass.value.length !== 0) return null;
        return {user, pass};
    }

    function accept(event) {
        if (event.data !== requestId || event.ports.length !== 1 || !isLogin()) return;
        window.removeEventListener('message', accept);
        const port = event.ports[0];
        let asked = false;
        const observe = new MutationObserver(tryForm);
        const timeout = setTimeout(stop, 60000);

        function stop() {
            clearTimeout(timeout);
            observe.disconnect();
            document.removeEventListener('visibilitychange', tryForm);
            port.close();
        }
        function tryForm() {
            if (asked || !passwordForm()) return;
            asked = true;
            observe.disconnect();
            port.postMessage('ready');
        }
        port.onmessage = function (message) {
            try {
                const fields = passwordForm();
                if (!fields || !asked) return;
                const [account, password] = JSON.parse(message.data);
                if (typeof account !== 'string' || typeof password !== 'string') return;
                if (fields.user.value !== '' && fields.user.value !== account) return;
                if (fields.pass.maxLength > 0 && password.length > fields.pass.maxLength) return;
                if (!fields.user.value) {
                    fields.user.value = account;
                    fields.user.dispatchEvent(new Event('input', {bubbles: true}));
                }
                const current = passwordForm();
                if (!current || current.pass !== fields.pass || current.user !== fields.user ||
                    fields.user.value !== account) return;
                fields.pass.value = password;
                fields.pass.dispatchEvent(new Event('input', {bubbles: true}));
                port.postMessage('filled');
            } finally {
                stop();
            }
        };
        observe.observe(document.documentElement, {
            attributes: true, attributeFilter: ['class', 'style', 'hidden', 'disabled', 'readonly'],
            childList: true, subtree: true
        });
        document.addEventListener('visibilitychange', tryForm);
        tryForm();
    }

    window.addEventListener('message', accept);
    setTimeout(function () { window.removeEventListener('message', accept); }, 10000);
    return true;
})
