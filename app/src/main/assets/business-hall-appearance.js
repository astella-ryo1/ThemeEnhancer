(function (cards, background, accent) {
    const key = "__notificationGlassBusinessHall";
    const previous = window[key];
    const signature = JSON.stringify([cards, background, accent]);
    if (previous && previous.signature === signature) return previous.report;
    if (previous) previous.dispose();
    if ((!cards && !background) || !document.body || !document.head) return;

    const mainLabels = new Set(["通话时长", "余额查询", "已用流量", "话费充值", "流量充值"]);
    const serviceLabels = new Set(["特惠流量", "热门彩铃", "宽带中心", "国际上网"]);
    const simPillRe = /^(?:中国电信|中国移动|中国联通|中国广电|电信|移动|联通|广电|SIM|sim|卡)\s*[12一二]?$/;
    const assigned = new Set();
    const simPills = new Set();
    const blueFixed = new Set();
    const changes = new Set();
    const style = document.createElement("style");
    const rgb = [(accent >>> 16) & 255, (accent >>> 8) & 255, accent & 255];
    const outer = rgb.join(",");
    const inner = rgb.map(value => Math.round(value * .79)).join(",");
    const pillActive = rgb.map(value => Math.min(255, Math.round(value * 1.12 + 24))).join(",");
    const glassTint = "linear-gradient(180deg,#5e637224 0%,#00000010 26%,#00000019 72%,#5e637226 100%)";
    style.textContent = `
        [data-ng-page] { background:transparent !important; }
        [data-ng-card="color"] { background:rgb(${outer}) !important; }
        [data-ng-card="inner"] { background:rgb(${inner}) !important; }
        [data-ng-card="glass"] {
            background: ${glassTint} !important;
            -webkit-backdrop-filter:blur(18px) !important;
            backdrop-filter:blur(18px) !important;
            box-shadow:inset 0 1px 1px #ffffffb0,inset 0 -1px 1px #ffffff65,
                inset 1px 0 1px #ffffff46,inset -1px 0 1px #ffffff46 !important;
        }
        [data-ng-card="glass-inner"] { background:rgba(255,255,255,.10) !important; }
        [data-ng-service-row] { border-radius:22px !important; }
        [data-ng-sim-pill="active"] {
            background:rgba(${pillActive},.62) !important;
            background-image:none !important;
            color:#ffffff !important;
            border-color:rgba(255,255,255,.42) !important;
            -webkit-backdrop-filter:blur(16px) !important;
            backdrop-filter:blur(16px) !important;
            box-shadow:inset 0 1px 1px rgba(255,255,255,.48) !important;
        }
        [data-ng-sim-pill="active"] * {
            background:transparent !important;
            background-image:none !important;
            color:#ffffff !important;
            border-color:transparent !important;
        }
        [data-ng-sim-pill="inactive"] {
            background:rgba(${inner},.38) !important;
            background-image:none !important;
            color:rgba(255,255,255,.88) !important;
            border-color:rgba(255,255,255,.22) !important;
            -webkit-backdrop-filter:blur(14px) !important;
            backdrop-filter:blur(14px) !important;
            box-shadow:inset 0 1px 1px rgba(255,255,255,.26) !important;
        }
        [data-ng-sim-pill="inactive"] * {
            background:transparent !important;
            background-image:none !important;
            color:rgba(255,255,255,.88) !important;
            border-color:transparent !important;
        }
        [data-ng-blue-fix="fill"] {
            background-color:rgba(${outer},.58) !important;
            background-image:none !important;
            border-color:rgba(255,255,255,.28) !important;
        }
        [data-ng-blue-fix="text"] {
            color:rgb(${pillActive}) !important;
        }
    `;
    document.head.append(style);

    function visibleRounded(element, minWidth, minHeight) {
        const rect = element.getBoundingClientRect();
        if (rect.width < minWidth || rect.height < minHeight) return false;
        const css = getComputedStyle(element);
        return parseFloat(css.borderTopLeftRadius) > 4
                && (assigned.has(element) || css.backgroundImage !== "none"
                    || (css.backgroundColor !== "rgba(0, 0, 0, 0)" && css.backgroundColor !== "transparent"));
    }

    function nearest(element, minWidth, minHeight) {
        for (let candidate = element; candidate && candidate !== document.body; candidate = candidate.parentElement) {
            if (visibleRounded(candidate, minWidth, minHeight)) return candidate;
        }
        return null;
    }

    function servicePanel(panels, recharge) {
        if (!recharge) return null;
        const rechargeRect = recharge.getBoundingClientRect();
        const statsBottom = Math.max(...Array.from(panels, panel => panel.getBoundingClientRect().bottom)
            .filter(bottom => bottom < rechargeRect.top));
        let panel = null;
        let strength = 0;
        for (const candidate of document.querySelectorAll("div,section,ul,nav")) {
            const rect = candidate.getBoundingClientRect();
            if (rect.width < rechargeRect.width * .88 || rect.width > rechargeRect.width * 1.12
                    || rect.height < 36 || rect.height > rechargeRect.height * .9
                    || rect.top < statsBottom - 3 || rect.bottom > rechargeRect.top + 2
                    || rechargeRect.top - rect.bottom > 110
                    || Math.abs(rect.left - rechargeRect.left) > 20) continue;
            const text = compact(candidate.textContent);
            const matches = Array.from(serviceLabels).filter(label => text.includes(label)).length;
            const rounded = visibleRounded(candidate, 1, 1);
            if (matches < 3 && (!rounded || matches < 1
                    && candidate.querySelectorAll("img,svg,i").length < 3)) continue;
            const score = matches * 4 + (rounded ? 2 : 0);
            if (score > strength) {
                panel = candidate;
                strength = score;
            }
        }
        if (panel && cards && !visibleRounded(panel, 1, 1)) panel.setAttribute("data-ng-service-row", "");
        return panel;
    }

    const compact = text => text.replace(/[\s\u200B]+/g, "");

    function collectExtraCards(panels, recharge) {
        if (!recharge) return;
        const rechargeRect = recharge.getBoundingClientRect();
        const minTop = rechargeRect.top - 4;
        const existing = Array.from(panels);
        const candidates = [];
        for (const candidate of document.querySelectorAll("div,section,li,a,article")) {
            if (panels.has(candidate)) continue;
            if (existing.some(p => p.contains(candidate) || candidate.contains(p))) continue;
            const rect = candidate.getBoundingClientRect();
            if (rect.top < minTop) continue;
            if (rect.width < innerWidth * .34 || rect.width > innerWidth * .96) continue;
            if (rect.height < 64 || rect.height > 360) continue;
            if (!visibleRounded(candidate, 94, 54)) continue;
            if (compact(candidate.textContent).length < 2) continue;
            candidates.push(candidate);
        }
        for (const candidate of candidates) {
            if (candidates.some(other => other !== candidate && other.contains(candidate))) {
                continue;
            }
            panels.add(candidate);
        }
    }

    function parseRgba(value) {
        if (!value || value === "transparent") return null;
        const m = value.match(/rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)(?:\s*,\s*([\d.]+))?\s*\)/i);
        if (!m) return null;
        return [parseFloat(m[1]), parseFloat(m[2]), parseFloat(m[3]), m[4] === undefined ? 1 : parseFloat(m[4])];
    }

    function isBlueRgba(rgba) {
        if (!rgba || rgba[3] <= 0.04) return false;
        return rgba[2] >= rgba[0] + 10 && rgba[2] >= rgba[1];
    }

    function pillLuminance(rgba) {
        if (!rgba) return 0;
        return (0.2126 * rgba[0] + 0.7152 * rgba[1] + 0.0722 * rgba[2]) * rgba[3];
    }

    function styleSimPillsAndBlueTags(panels) {
        const nextPills = new Set();
        const nextBlue = new Set();
        const found = [];
        for (const el of document.querySelectorAll("div,span,button,a,li,p")) {
            const text = compact(el.textContent);
            if (!text || text.length > 14 || !simPillRe.test(text)) continue;
            let pill = el;
            for (let cur = el; cur && cur !== document.body; cur = cur.parentElement) {
                const r = cur.getBoundingClientRect();
                if (r.width >= 48 && r.width <= innerWidth * 0.52 && r.height >= 22 && r.height <= 64) {
                    const css = getComputedStyle(cur);
                    const rad = parseFloat(css.borderTopLeftRadius) || 0;
                    const bg = parseRgba(css.backgroundColor);
                    if (rad >= 8 || (bg && bg[3] > 0.05) || css.backgroundImage !== "none") {
                        pill = cur;
                    }
                }
                if (cur.parentElement && compact(cur.parentElement.textContent).length > 16) break;
            }
            const rect = pill.getBoundingClientRect();
            if (rect.width < 44 || rect.height < 20 || rect.height > 76) continue;
            if (!found.includes(pill)) found.push(pill);
        }
        if (found.length > 0) {
            const scores = found.map(el => {
                const css = getComputedStyle(el);
                const bg = parseRgba(css.backgroundColor);
                const cls = String(el.className || "").toLowerCase();
                let score = pillLuminance(bg);
                if (el.getAttribute("aria-selected") === "true" || cls.includes("active") || cls.includes("select") || cls.includes("check")) {
                    score += 300;
                }
                return { el, score };
            });
            let maxScore = -1;
            scores.forEach(item => { if (item.score > maxScore) maxScore = item.score; });
            scores.forEach(item => {
                const active = scores.length === 1 || item.score >= maxScore - 4;
                item.el.setAttribute("data-ng-sim-pill", active ? "active" : "inactive");
                nextPills.add(item.el);
            });
        }
        // Neutralize any remaining blue-tinted pill/tag/tab/chip background or blue highlight text.
        for (const el of document.querySelectorAll("div,span,button,a,li,label")) {
            if (nextPills.has(el) || panels.has(el)) continue;
            const rect = el.getBoundingClientRect();
            if (rect.width < 18 || rect.height < 14 || rect.width > innerWidth * 0.65 || rect.height > 88) continue;
            const css = getComputedStyle(el);
            const bg = parseRgba(css.backgroundColor);
            if (isBlueRgba(bg)) {
                el.setAttribute("data-ng-blue-fix", "fill");
                nextBlue.add(el);
            } else if (el.childElementCount === 0 && compact(el.textContent).length > 0) {
                const fg = parseRgba(css.color);
                if (isBlueRgba(fg) && fg[2] >= fg[0] + 24) {
                    el.setAttribute("data-ng-blue-fix", "text");
                    nextBlue.add(el);
                }
            }
        }
        for (const el of simPills) {
            if (!nextPills.has(el)) el.removeAttribute("data-ng-sim-pill");
        }
        simPills.clear();
        nextPills.forEach(el => simPills.add(el));
        for (const el of blueFixed) {
            if (!nextBlue.has(el)) el.removeAttribute("data-ng-blue-fix");
        }
        blueFixed.clear();
        nextBlue.forEach(el => blueFixed.add(el));
    }

    function clearCard(element) {
        element.removeAttribute("data-ng-card");
        element.removeAttribute("data-ng-service-row");
    }

    function update() {
        const panels = new Set();
        let recharge = null;
        const labels = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT);
        while (labels.nextNode()) {
            const node = labels.currentNode;
            const name = compact(node.data);
            const area = node.parentElement.getBoundingClientRect();
            if (!area.width || !area.height) continue;
            if (mainLabels.has(name)) {
                const panel = nearest(node.parentElement, 94, 54);
                if (panel) {
                    panels.add(panel);
                    if (name === "话费充值") recharge = panel;
                }
            }
        }
        const services = servicePanel(panels, recharge);
        if (services) panels.add(services);
        collectExtraCards(panels, recharge);
        styleSimPillsAndBlueTags(panels);
        window[key].report = [panels.size, services !== null];
        if (background && panels.size > 0) {
            changes.add(document.documentElement);
            changes.add(document.body);
            for (const element of panels) {
                for (let parent = element.parentElement; parent && parent !== document.body; parent = parent.parentElement) {
                    if (!panels.has(parent) && parent.getBoundingClientRect().width >= innerWidth * .92) {
                        changes.add(parent);
                    }
                }
            }
            changes.forEach(node => node.setAttribute("data-ng-page", ""));
        }
        if (!cards) return;
        const current = new Set();
        for (const element of panels) {
            element.setAttribute("data-ng-card", cards === 2 ? "glass" : "color");
            current.add(element);
            for (const child of element.querySelectorAll("div,section,li,button")) {
                if (child !== element && !panels.has(child) && child.childElementCount > 0
                        && visibleRounded(child, 54, 35)
                        && child.getBoundingClientRect().width < element.getBoundingClientRect().width * .65) {
                    child.setAttribute("data-ng-card", cards === 2 ? "glass-inner" : "inner");
                    current.add(child);
                }
            }
        }
        for (const element of assigned) {
            if (!current.has(element)) clearCard(element);
        }
        assigned.clear();
        current.forEach(element => assigned.add(element));
    }

    let pending = false;
    let scrollTimer = 0;
    function scheduleUpdate() {
        if (pending) return;
        pending = true;
        requestAnimationFrame(() => {
            pending = false;
            if (window[key] && window[key].signature === signature) update();
        });
    }
    function onScroll() {
        clearTimeout(scrollTimer);
        scrollTimer = setTimeout(scheduleUpdate, 60);
    }
    const observer = new MutationObserver(scheduleUpdate);
    window[key] = {
        signature,
        report: [0, false],
        dispose() {
            observer.disconnect();
            clearTimeout(scrollTimer);
            document.removeEventListener("scroll", onScroll, true);
            window.removeEventListener("resize", scheduleUpdate);
            assigned.forEach(clearCard);
            simPills.forEach(el => el.removeAttribute("data-ng-sim-pill"));
            blueFixed.forEach(el => el.removeAttribute("data-ng-blue-fix"));
            changes.forEach(node => node.removeAttribute("data-ng-page"));
            style.remove();
            delete window[key];
        },
    };
    document.addEventListener("scroll", onScroll, {capture:true, passive:true});
    window.addEventListener("resize", scheduleUpdate);
    observer.observe(document.body, {childList:true,subtree:true,characterData:true});
    update();
    return window[key].report;
})
