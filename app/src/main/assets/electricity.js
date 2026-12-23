// Evaluated one step at a time, only on the HTTPS payment portal. No native bridge.
(function (target, stage) {
    'use strict';
    if (window !== window.top || location.origin !== 'https://pay.ntu.edu.cn') return 'manual';

    function field(name) {
        return document.querySelector('select#' + name + ',select[name="' + name + '"]');
    }
    const fields = [field('schoolid'), field('building'), field('room')];

    if (!fields.every(Boolean)) {
        // Open only the electricity project. Never submit a form or click a payment control.
        if (stage !== 'inspect') return stage;
        const project = document.querySelector(
            'a[onclick*="elecdetails5118E017"],a[href*="elecdetails5118E017"]'
        );
        if (!project) return 'inspect';
        project.click();
        return 'opening';
    }

    function normalize(text) {
        return text.replace(/\s+/g, '');
    }

    function option(index) {
        const select = fields[index];
        const name = normalize(target[index + 3]);
        return Array.from(select.options).find(function (item) {
            return !item.disabled && item.value === target[index] && normalize(item.text) === name;
        });
    }

    function selected(index) {
        const item = option(index);
        return !!item && fields[index].selectedIndex === item.index;
    }

    function change(index) {
        const select = fields[index];
        const item = option(index);
        if (!item || select.disabled) return false;
        select.selectedIndex = item.index;
        select.dispatchEvent(new Event('change', { bubbles: true }));
        return true;
    }

    if (stage === 'inspect' || stage === 'opening') stage = 'campus';
    if (stage === 'campus') {
        if (selected(0) && option(1)) return 'building';
        return change(0) ? 'building' : 'campus';
    }
    if (!selected(0)) return 'changed';
    if (stage === 'building') {
        if (selected(1) && option(2)) return 'room';
        return change(1) ? 'room' : 'building';
    }
    if (!selected(1)) return 'changed';

    const cell = document.getElementById('zhye');
    if (stage === 'room') {
        if (!option(2) || fields[2].disabled) return 'room';
        // A previous room's non-empty reading is not evidence of a new result.
        // Observe rewrites, including a second room with the same numeric reading.
        const prior = window.__ecoCheckReading;
        if (prior && prior.observer) prior.observer.disconnect();
        const reading = { cell: cell, updated: false };
        if (cell) {
            reading.observer = new MutationObserver(function () {
                reading.updated = true;
                reading.observer.disconnect();
            });
            reading.observer.observe(cell, { childList: true, subtree: true, characterData: true });
        }
        window.__ecoCheckReading = reading;
        change(2);
        return 'balance';
    }
    if (stage !== 'balance' || !selected(2)) return 'changed';
    const reading = window.__ecoCheckReading;
    if (!cell || !reading || (!reading.updated && cell === reading.cell)) return 'balance';
    // Prefer what is visible: some portal versions keep hidden hints in the same cell.
    const text = (cell.innerText || cell.textContent).trim().replace(/\s+/g, ' ');
    if (!text || /^(?:--?|—|正在查询|查询中|加载中|[.…]+|[°º度])[.…]*$/.test(text)) return 'balance';
    return text.length <= 64 ? 'result:' + text : 'manual';
})
