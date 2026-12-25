(function (cards, background, accent, glassBlur, glassSpecular, glassTint, glassGrain, transparency,
        wpUri, wpOffX, wpOffY, wpW, wpH, detail, palette, nativeGlass) {
    const key = "__notificationGlassBusinessHall";
    const previous = window[key];
    const blurPct = typeof glassBlur === "number" ? glassBlur : 100;
    const specPct = typeof glassSpecular === "number" ? glassSpecular : 100;
    const tintPct = typeof glassTint === "number" ? glassTint : 100;
    const grainPct = typeof glassGrain === "number" ? glassGrain : 0;
    const transPct = typeof transparency === "number" ? transparency : 30;
    const hasWp = typeof wpUri === "string" && wpUri.length > 0 && wpW > 0 && wpH > 0;
    const wpSig = hasWp ? (wpUri.length + ":" + wpUri.slice(-24) + ":" + wpOffX + "," + wpOffY + "," + wpW + "x" + wpH) : "";
    const pal = palette && typeof palette === "object" ? palette : null;
    const palSig = pal ? JSON.stringify(pal) : "";
    const useNativeGlass = nativeGlass === true || (nativeGlass === undefined && background >= 2);
    const signature = JSON.stringify([cards, background, accent, blurPct, specPct, tintPct, grainPct, transPct, wpSig, detail, palSig, useNativeGlass]);
    if (previous && previous.signature === signature && previous.valid?.()) {
        return previous.refresh();
    }
    if (previous) previous.dispose();
    if (!cards && !background) return [0, false, false, 0, 0];
    if (!document.body || !document.head) return;

    function makeGrainUrl(pct) {
        if (pct <= 0) return "";
        try {
            const sz = 64;
            const c = document.createElement("canvas");
            c.width = sz;
            c.height = sz;
            const ctx = c.getContext("2d");
            const img = ctx.createImageData(sz, sz);
            const d = img.data;
            let seed = 0x6d2b79f5;
            const scale = Math.min(1, pct / 100);
            for (let i = 0; i < sz * sz; i++) {
                seed = (seed ^ (seed << 13)) | 0;
                seed = (seed ^ (seed >>> 17)) | 0;
                seed = (seed ^ (seed << 5)) | 0;
                const v = (seed & 1) === 0 ? 255 : 0;
                const a = Math.round((((seed >>> 8) & 255) * 84 / 255) * scale);
                const o = i << 2;
                d[o] = v;
                d[o + 1] = v;
                d[o + 2] = v;
                d[o + 3] = a;
            }
            ctx.putImageData(img, 0, 0);
            return `url("${c.toDataURL("image/png")}")`;
        } catch (e) {
            return "";
        }
    }

    const mainLabels = new Set(["通话时长", "余额查询", "已用流量", "话费充值", "流量充值"]);
    const serviceLabels = new Set(["特惠流量", "热门彩铃", "宽带中心", "国际上网"]);
    const simPillRe = /^(?:中国电信|中国移动|中国联通|中国广电|电信|移动|联通|广电|SIM|sim|卡)\s*[12一二]?$/;
    const assigned = new Set();
    const simPills = new Set();
    const simBars = new Set();
    const blueFixed = new Set();
    const iconMasks = new Set();
    const iconImgs = new Set();
    const changes = new Set();
    const captions = new Set();
    const menus = new Set();
    const protectedArea = "form,dialog,[role=dialog],[role=alertdialog],[aria-modal=true],"
        + "[role=menu],[popover],.color-overlay,.van-overlay,.van-popup,.modal,.mask,.toast,.popup";
    const protectedName = /(?:^|[-_ ])(?:overlay|scrim|backdrop|mask|modal|popup|toast|dialog|sheet|drawer|captcha|payment|banner|advert)(?:$|[-_ ])/i;
    const detailNavs = new Set();
    const detailNavPseudos = new Set();
    const style = document.createElement("style");
    const staleWp = document.getElementById("__ng_bh_wp");
    if (staleWp) staleWp.remove();
    const wpLayer = null;
    if (hasWp) {
        document.documentElement.style.setProperty("--ng-wx", wpOffX + "px");
        document.documentElement.style.setProperty("--ng-wy", wpOffY + "px");
        document.documentElement.style.setProperty("--ng-ww", wpW + "px");
        document.documentElement.style.setProperty("--ng-wh", wpH + "px");
    }
    const fallbackRgb = [(accent >>> 16) & 255, (accent >>> 8) & 255, accent & 255].join(",");
    const outer = (pal && pal.outer) || fallbackRgb;
    const inner = (pal && pal.inner) || outer;
    const pillActive = (pal && pal.pillActive) || outer;
    const cardBorder = (pal && pal.border) || "rgba(255,255,255,.22)";
    const textPrimary = (pal && pal.textPrimary) || "rgba(255,255,255,.96)";
    const textSecondary = (pal && pal.textSecondary) || "rgba(255,255,255,.88)";
    const textAccent = (pal && pal.textAccent) || `rgb(${pillActive})`;
    const iconPrimary = (pal && pal.iconPrimary) || "rgba(255,255,255,.92)";
    const blurPx = blurPct <= 0 ? 0 : Math.max(1, Math.min(32, Math.round(10 * blurPct / 100)));
    const specScale = Math.max(0, Math.min(2.0, specPct / 100));
    const tintScale = Math.max(0, Math.min(2.0, tintPct / 100));
    const grainUrl = makeGrainUrl(grainPct);
    const wpUrl = hasWp && blurPct > 0 ? `url("${wpUri}")` : "";
    const bodyBase = Math.max(0.06, Math.min(0.32, (100 - transPct) / 100 * 0.24));
    const bodyAlpha = Math.min(0.55, bodyBase * tintScale).toFixed(2);
    const bodyDeep = Math.min(0.62, bodyBase * 1.18 * tintScale).toFixed(2);
    const edgeTop = Math.min(0.95, 0.72 * specScale).toFixed(2);
    const edgeSide = Math.min(0.82, 0.36 * specScale).toFixed(2);
    const edgeBottom = Math.min(0.86, 0.48 * specScale).toFixed(2);
    const innerBloom = Math.min(0.36, 0.16 * specScale).toFixed(2);
    const cornerSheen = Math.min(0.34, 0.18 * specScale).toFixed(2);
    const glassGrad = `radial-gradient(120% 90% at 14% 6%,rgba(255,255,255,${cornerSheen}) 0%,rgba(255,255,255,0) 48%),`
        + `linear-gradient(180deg,rgba(255,255,255,${Math.min(0.36, 0.11 * specScale).toFixed(2)}) 0%,rgba(16,24,38,${bodyAlpha}) 32%,`
        + `rgba(16,24,38,${bodyDeep}) 78%,rgba(255,255,255,${Math.min(0.28, 0.08 * specScale).toFixed(2)}) 100%)`;
    const glassLayers = [];
    const glassSizes = [];
    const glassRepeats = [];
    const glassPositions = [];
    const glassAttach = [];
    if (grainUrl) {
        glassLayers.push(grainUrl);
        glassSizes.push("16px 16px");
        glassRepeats.push("repeat");
        glassPositions.push("0 0");
        glassAttach.push("scroll");
    }
    glassLayers.push(glassGrad);
    glassSizes.push("100% 100%", "100% 100%");
    glassRepeats.push("no-repeat", "no-repeat");
    glassPositions.push("0 0", "0 0");
    glassAttach.push("scroll", "scroll");
    if (wpUrl) {
        glassLayers.push(wpUrl);
        glassSizes.push("var(--ng-ww) var(--ng-wh)");
        glassRepeats.push("no-repeat");
        glassPositions.push("calc(var(--ng-wx) - var(--ng-left, 0px)) calc(var(--ng-wy) - var(--ng-top, 0px))");
        glassAttach.push("scroll");
    }
    const glassBgImg = glassLayers.join(",");
    const glassBgSize = glassSizes.join(",");
    const glassBgRepeat = glassRepeats.join(",");
    const glassBgPos = glassPositions.join(",");
    const glassBgAttach = glassAttach.join(",");
    const glassBackdrop = wpUrl ? "none" : (blurPx > 0 ? `blur(${blurPx}px) saturate(1.42) brightness(1.06)` : "none");
    const glassShadow = specScale > 0.01
        ? `inset 0 1.5px 1.5px rgba(255,255,255,${edgeTop}),inset 0 -1.5px 2px rgba(255,255,255,${edgeBottom}),`
            + `inset 1.5px 0 1.5px rgba(255,255,255,${edgeSide}),inset -1.5px 0 1.5px rgba(255,255,255,${edgeSide}),`
            + `inset 0 0 12px rgba(255,255,255,${innerBloom}),0 6px 18px rgba(0,0,0,.22)`
        : "0 6px 18px rgba(0,0,0,.22)";
    const flatA0 = Math.min(0.36, 0.14 * tintScale).toFixed(2);
    const flatA1 = Math.min(0.24, 0.06 * tintScale).toFixed(2);
    const flatA2 = Math.min(0.30, 0.10 * tintScale).toFixed(2);
    const flatA3 = Math.min(0.38, 0.15 * tintScale).toFixed(2);
    const flatGrad = `linear-gradient(180deg,rgba(94,99,114,${flatA0}) 0%,rgba(0,0,0,${flatA1}) 26%,`
        + `rgba(0,0,0,${flatA2}) 72%,rgba(94,99,114,${flatA3}) 100%)`;
    const flatLayers = [];
    const flatSizes = [];
    const flatRepeats = [];
    const flatPositions = [];
    const flatAttach = [];
    if (grainUrl) {
        flatLayers.push(grainUrl);
        flatSizes.push("16px 16px");
        flatRepeats.push("repeat");
        flatPositions.push("0 0");
        flatAttach.push("scroll");
    }
    flatLayers.push(flatGrad);
    flatSizes.push("100% 100%");
    flatRepeats.push("no-repeat");
    flatPositions.push("0 0");
    flatAttach.push("scroll");
    if (wpUrl) {
        flatLayers.push(wpUrl);
        flatSizes.push("var(--ng-ww) var(--ng-wh)");
        flatRepeats.push("no-repeat");
        flatPositions.push("calc(var(--ng-wx) - var(--ng-left, 0px)) calc(var(--ng-wy) - var(--ng-top, 0px))");
        flatAttach.push("scroll");
    }
    const flatBgImg = flatLayers.join(",");
    const flatBgSize = flatSizes.join(",");
    const flatBgRepeat = flatRepeats.join(",");
    const flatBgPos = flatPositions.join(",");
    const flatBgAttach = flatAttach.join(",");
    const flatBackdrop = "none";
    const flatRimTop = Math.min(0.95, 0.69 * specScale).toFixed(2);
    const flatRimBot = Math.min(0.85, 0.40 * specScale).toFixed(2);
    const flatRimSide = Math.min(0.75, 0.27 * specScale).toFixed(2);
    const flatShadow = specScale > 0.01
        ? `inset 0 1px 1px rgba(255,255,255,${flatRimTop}),inset 0 -1px 1px rgba(255,255,255,${flatRimBot}),`
            + `inset 1px 0 1px rgba(255,255,255,${flatRimSide}),inset -1px 0 1px rgba(255,255,255,${flatRimSide})`
        : "none";
    const subGlassAlpha = Math.min(0.28, 0.10 * tintScale).toFixed(2);
    const detailCss = detail && background ? `
        html body .sim-segment-tab.sim-segment-tab, html body .broad-band-filter.is-fixed {
            background:rgb(${pal?.page || outer}) !important;
            transition-property:none !important;
            overscroll-behavior-y:none !important;
            opacity:1 !important;
        }
        html body .sim-segment-tab.sim-segment-tab {
            transform:none !important;
            visibility:visible !important;
            top:0 !important;
        }
        html body .sim-segment-tab .sim-segment-tab__track {
            background:rgba(0,0,0,.13) !important;
            border-radius:24px !important;
        }
        html body .sim-segment-tab .sim-segment-tab__track :is(button,[role=tab]) {
            color:${textSecondary} !important;
            border-radius:24px !important;
        }
        html body .sim-segment-tab .sim-segment-tab__track :is(.active,.is-active,[aria-selected=true],[aria-checked=true]) {
            color:${textPrimary} !important;
            background:rgba(255,255,255,.2) !important;
        }
        html body .broadband-home .broadband-home__list--bg {
            background:transparent !important;
        }
        html body .broadband-home :is(.head-item-title,.card-title,.list-head-title,.info-title,.filter-text,.item-tag) {
            color:${textPrimary} !important;
        }
        html body .broadband-home :is(.card-subtitle,.info-subTitle,.item-right-contract,.list-head-location,
                .list-head-location-text,.color-toptip__wrap,.color-toptip__text,.color-toptip__text *),
        html body .business-aggregate :is(.sku-cell__desc,.service-area__desc,.business-aggregate__location,.business-aggregate__location *) {
            color:${textSecondary} !important;
        }
        html body .broadband-home .head-item-icon {
            background:rgb(${outer}) !important;
            box-shadow:inset 0 0 0 1px ${cardBorder} !important;
        }
        html body .broadband-home :is(.head-item-icon img,.color-toptip__left-icon,.location-icon,.info-subTitle-icon) {
            filter:brightness(0) invert(1) !important;
        }
        html body .broadband-home .filter-item.active .filter-text {
            font-weight:700 !important;
            text-decoration:underline !important;
            text-underline-offset:4px !important;
        }
        html body .broadband-home .item-left-product {
            color:#204573 !important;
        }
        html body .broadband-home .item-right-price :is(.item-price,.item-price *) {
            color:#ffdbac !important;
        }
        html body .broadband-home .item-tag {
            background:rgba(255,255,255,.12) !important;
        }
        html body .broadband-home .broad-band-filter.is-fixed {
            box-shadow:0 2px 6px rgba(0,0,0,.12) !important;
        }
    ` : "";
    style.textContent = `
        ${detailCss}
        html[data-ng-page], body[data-ng-page], html body [data-ng-page][data-ng-page] {
            background:transparent !important;
            background-color:transparent !important;
            background-image:none !important;
            --lightBg:transparent !important;
            --darkBg:transparent !important;
        }
        html body [data-ng-menu][data-ng-menu] {
            border-radius:20px !important;
            overflow:hidden !important;
            background:rgba(${outer},${cards >= 2 ? .91 : 1}) !important;
            box-shadow:inset 0 0 0 1px ${cardBorder},0 6px 20px rgba(0,0,0,.16) !important;
            backdrop-filter:${cards >= 2 && blurPx ? "blur("+blurPx+"px)" : "none"} !important;
        }
        html body [data-ng-menu], html body [data-ng-menu] :is(div,span,li,p,a,button) {
            color:${textPrimary} !important;
            border-color:${cardBorder} !important;
        }
        html body [data-ng-menu] :is(div,li,button):not(:active) {
            background-color:transparent !important;
        }
        html body [data-ng-menu] img {filter:brightness(0) invert(1) !important;}
        html body [data-ng-caption="primary"] {color:${textPrimary} !important;}
        html body [data-ng-caption="secondary"] {color:${textSecondary} !important;}
        html body [data-ng-detail-nav][data-ng-detail-nav] {
            background:transparent !important;
            background-color:transparent !important;
            background-image:none !important;
            box-shadow:none !important;
            border-bottom-color:transparent !important;
        }
        html body [data-ng-detail-nav-pseudo][data-ng-detail-nav-pseudo]::before,
        html body [data-ng-detail-nav-pseudo][data-ng-detail-nav-pseudo]::after {
            background-color:transparent !important;
            background-image:none !important;
        }
        [data-ng-group][data-ng-card] *:not([data-ng-sim-pill]):not([data-ng-blue-fix]):not([data-ng-icon-mask]):not([data-ng-icon-img]) {
            background-color:transparent !important;
            background-image:none !important;
            color:${textPrimary} !important;
        }
        [data-ng-group][data-ng-card] *:not([data-ng-sim-pill]):not([data-ng-blue-fix]):not([data-ng-icon-mask]):not([data-ng-icon-img])::before,
        [data-ng-group][data-ng-card] *:not([data-ng-sim-pill]):not([data-ng-blue-fix]):not([data-ng-icon-mask]):not([data-ng-icon-img])::after {
            background-color:transparent !important;
            background-image:none !important;
        }
        [data-ng-card] .service_row_icon[data-ng-icon-mask] {
            background-color:${iconPrimary} !important;
        }
        [data-ng-card="native-flat"], [data-ng-card="native-glass"] { background:transparent !important; box-shadow:none !important; }
        [data-ng-card="color"] { background:rgb(${outer}) !important; box-shadow:inset 0 0 0 1px ${cardBorder} !important; }
        [data-ng-card="inner"] { background:rgb(${inner}) !important; }
        [data-ng-card="glass"] {
            background-color:transparent !important;
            background-image:${glassBgImg} !important;
            background-size:${glassBgSize} !important;
            background-repeat:${glassBgRepeat} !important;
            background-position:${glassBgPos} !important;
            background-attachment:${glassBgAttach} !important;
            -webkit-backdrop-filter:${glassBackdrop} !important;
            backdrop-filter:${glassBackdrop} !important;
            box-shadow:${glassShadow} !important;
        }
        [data-ng-card="glass-inner"] { background:rgba(255,255,255,${subGlassAlpha}) !important; }
        [data-ng-card="flat-glass"] {
            background-color:transparent !important;
            background-image:${flatBgImg} !important;
            background-size:${flatBgSize} !important;
            background-repeat:${flatBgRepeat} !important;
            background-position:${flatBgPos} !important;
            background-attachment:${flatBgAttach} !important;
            -webkit-backdrop-filter:${flatBackdrop} !important;
            backdrop-filter:${flatBackdrop} !important;
            box-shadow:${flatShadow} !important;
        }
        [data-ng-card="flat-glass-inner"] { background:rgba(255,255,255,${subGlassAlpha}) !important; }
        [data-ng-group-clip][data-ng-card] {
            position:relative !important;
            background:transparent !important;
            background-image:none !important;
            -webkit-backdrop-filter:none !important;
            backdrop-filter:none !important;
            box-shadow:none !important;
        }
        [data-ng-group-clip][data-ng-card] > * {
            position:relative !important;
            z-index:1 !important;
        }
        [data-ng-group-clip][data-ng-card]::before {
            content:"" !important;
            position:absolute !important;
            left:0 !important;
            top:0 !important;
            right:0 !important;
            height:var(--ng-group-h, 100%) !important;
            border-radius:var(--ng-group-rad, inherit) !important;
            pointer-events:none !important;
            z-index:0 !important;
        }
        [data-ng-group-clip][data-ng-card="color"]::before { background:rgb(${outer}) !important; box-shadow:inset 0 0 0 1px ${cardBorder} !important; }
        [data-ng-group-clip][data-ng-card="glass"]::before {
            background-color:transparent !important;
            background-image:${glassBgImg} !important;
            background-size:${glassBgSize} !important;
            background-repeat:${glassBgRepeat} !important;
            background-position:${glassBgPos} !important;
            background-attachment:${glassBgAttach} !important;
            -webkit-backdrop-filter:${glassBackdrop} !important;
            backdrop-filter:${glassBackdrop} !important;
            box-shadow:${glassShadow} !important;
        }
        [data-ng-group-clip][data-ng-card="flat-glass"]::before {
            background-color:transparent !important;
            background-image:${flatBgImg} !important;
            background-size:${flatBgSize} !important;
            background-repeat:${flatBgRepeat} !important;
            background-position:${flatBgPos} !important;
            background-attachment:${flatBgAttach} !important;
            -webkit-backdrop-filter:${flatBackdrop} !important;
            backdrop-filter:${flatBackdrop} !important;
            box-shadow:${flatShadow} !important;
        }
        [data-ng-service-row] { border-radius:22px !important; }
        html body [data-ng-sim-bar][data-ng-sim-bar][data-ng-sim-bar] {
            background:rgba(${pal?.page || outer},${background === 1 ? 1 : .89}) !important;
        }
        [data-ng-sim-pill="active"] {
            background:rgba(${pillActive},.62) !important;
            background-image:none !important;
            color:${textPrimary} !important;
            border-color:rgba(255,255,255,.42) !important;
            -webkit-backdrop-filter:blur(16px) !important;
            backdrop-filter:blur(16px) !important;
            box-shadow:inset 0 1px 1px rgba(255,255,255,.48) !important;
        }
        [data-ng-sim-pill="active"] * {
            background:transparent !important;
            background-image:none !important;
            color:${textPrimary} !important;
            border-color:transparent !important;
        }
        [data-ng-sim-pill="inactive"] {
            background:rgba(${inner},.38) !important;
            background-image:none !important;
            color:${textSecondary} !important;
            border-color:rgba(255,255,255,.22) !important;
            -webkit-backdrop-filter:blur(14px) !important;
            backdrop-filter:blur(14px) !important;
            box-shadow:inset 0 1px 1px rgba(255,255,255,.26) !important;
        }
        [data-ng-sim-pill="inactive"] * {
            background:transparent !important;
            background-image:none !important;
            color:${textSecondary} !important;
            border-color:transparent !important;
        }
        [data-ng-blue-fix="fill"] {
            background-color:rgb(${outer}) !important;
            background-image:linear-gradient(180deg,rgba(255,255,255,.20),rgba(255,255,255,.12)) !important;
            color:${textPrimary} !important;
            border-color:rgba(255,255,255,.32) !important;
            box-shadow:inset 0 0 0 1px rgba(255,255,255,.30) !important;
        }
        [data-ng-blue-fix="text"] {
            color:${textAccent} !important;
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

    function isMaskIcon(el, css) {
        const mask = css.webkitMaskImage || css.maskImage || "";
        if (mask && mask !== "none") return true;
        const cls = String(el.className || "");
        return cls.includes("service_row_icon")
            || Boolean(el.parentElement && String(el.parentElement.className || "").includes("has-icon"));
    }

    function isImageIcon(el, css) {
        const tag = el.tagName;
        if (tag === "IMG" || tag === "SVG" || tag === "CANVAS") return true;
        const bgImg = css.backgroundImage || "";
        if (!bgImg.includes("url(")) return false;
        const r = el.getBoundingClientRect();
        return r.width > 0 && r.height > 0 && r.width <= 96 && r.height <= 96;
    }

    function protectIcons(panels) {
        const nextMasks = new Set();
        const nextImgs = new Set();
        for (const panel of panels) {
            for (const el of panel.querySelectorAll("div,span,i,img,svg,canvas")) {
                if (panels.has(el)) continue;
                const css = getComputedStyle(el);
                if (isMaskIcon(el, css)) {
                    el.setAttribute("data-ng-icon-mask", "");
                    nextMasks.add(el);
                } else if (isImageIcon(el, css)) {
                    el.setAttribute("data-ng-icon-img", "");
                    nextImgs.add(el);
                }
            }
        }
        for (const el of iconMasks) {
            if (!nextMasks.has(el)) el.removeAttribute("data-ng-icon-mask");
        }
        iconMasks.clear();
        nextMasks.forEach(el => iconMasks.add(el));
        for (const el of iconImgs) {
            if (!nextImgs.has(el)) el.removeAttribute("data-ng-icon-img");
        }
        iconImgs.clear();
        nextImgs.forEach(el => iconImgs.add(el));
    }

    function styleSimPillsAndBlueTags(panels) {
        const nextPills = new Set();
        const nextBlue = new Set();
        const found = [];
        for (const el of document.querySelectorAll("div,span,button,a,li,p")) {
            const text = compact(el.textContent);
            if (!text || text.length > 14 || !simPillRe.test(text)) continue;
            if (detail && background && el.closest(".sim-segment-tab")) continue;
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
        simBars.forEach(el => el.removeAttribute("data-ng-sim-bar"));
        simBars.clear();
        if (detail && background) {
            for (const pill of found) {
                for (let row = pill.parentElement; row && row !== document.body; row = row.parentElement) {
                    const r = row.getBoundingClientRect();
                    // The WebView extends under the native toolbar, including its inset in the sticky row.
                    if (r.height > 184 || r.height > innerHeight * .38 || r.bottom < 16) break;
                    if (r.top <= 10 && r.width >= innerWidth * .94 && !row.closest(protectedArea)
                            && !row.querySelector("form,iframe,input") && !row.hasAttribute("data-ng-card")) {
                        row.setAttribute("data-ng-sim-bar", "");
                        simBars.add(row);
                    }
                }
            }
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
            if (nextPills.has(el) || panels.has(el) || el.closest(".sim-segment-tab,.broad-band-filter")
                    || el.hasAttribute("data-ng-icon-mask") || el.hasAttribute("data-ng-icon-img")
                    || el.hasAttribute("data-ng-detail-nav") || el.closest("[data-ng-detail-nav]")) continue;
            const rect = el.getBoundingClientRect();
            if (rect.width < 18 || rect.height < 14 || rect.width > innerWidth * 0.65 || rect.height > 88) continue;
            const css = getComputedStyle(el);
            if (isMaskIcon(el, css) || isImageIcon(el, css)) continue;
            if (blueFixed.has(el) && el.getAttribute("data-ng-blue-fix") === "fill") {
                nextBlue.add(el);
                continue;
            }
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
        element.style.removeProperty("--ng-left");
        element.style.removeProperty("--ng-top");
        element.style.removeProperty("--ng-group-h");
        element.style.removeProperty("--ng-group-rad");
        element.removeAttribute("data-ng-card");
        element.removeAttribute("data-ng-group-clip");
        element.removeAttribute("data-ng-service-row");
    }

    let wallpaperPanels = [];
    function alignWallpaper() {
        const origins = wallpaperPanels.map(el => {
            const r = el.getBoundingClientRect();
            return [r.left + el.clientLeft, r.top + el.clientTop];
        });
        wallpaperPanels.forEach((el, i) => {
            el.style.setProperty("--ng-left", origins[i][0] + "px");
            el.style.setProperty("--ng-top", origins[i][1] + "px");
        });
    }

    const groups = new Set();
    function visibleGroupRows(el) {
        return Array.from(el.children).filter(row => {
            const rr = row.getBoundingClientRect();
            return rr.width > 0 && rr.height > 0;
        });
    }
    function collectDetailGroups(panels) {
        groups.forEach(el => {
            el.removeAttribute("data-ng-group");
            el.removeAttribute("data-ng-group-clip");
            el.style.removeProperty("--ng-group-h");
            el.style.removeProperty("--ng-group-rad");
        });
        groups.clear();
        for (const el of document.querySelectorAll("div,section,ul")) {
            if (el.childElementCount < 2 || el.closest(protectedArea)) continue;
            const rows = visibleGroupRows(el);
            if (rows.length < 2) continue;
            const r = el.getBoundingClientRect();
            const selfRad = parseFloat(getComputedStyle(el).borderTopLeftRadius) || 0;
            const firstRad = parseFloat(getComputedStyle(rows[0]).borderTopLeftRadius) || 0;
            const lastRad = parseFloat(getComputedStyle(rows[rows.length - 1]).borderBottomLeftRadius) || 0;
            if (r.width < innerWidth * .7 || r.width > innerWidth * .98
                    || (selfRad < 6 && firstRad < 6)
                    || !(firstRad > 4)
                    || !(lastRad > 4)
                    || el.querySelector("input,textarea,iframe,button")) continue;
            if (!rows.every(row => Math.abs(row.getBoundingClientRect().width - r.width) < 2)) continue;
            groups.add(el);
            panels.add(el);
            el.setAttribute("data-ng-group", "");
        }
    }

    function collectDetailNavs(panels) {
        const nextNavs = new Set();
        const nextPseudos = new Set();
        if (detail && background) {
            const panelList = Array.from(panels);
            const minPanelTop = panelList.length > 0
                ? Math.min(...panelList.map(p => p.getBoundingClientRect().top))
                : Math.min(innerHeight * 0.25, 160);
            for (const el of document.querySelectorAll("div,section,header,nav,ul,li")) {
                if (panels.has(el) || el.closest(protectedArea) || el.closest("[data-ng-menu],.sim-segment-tab,.broad-band-filter,.broadband-home__head,.broadband-home__list")
                        || protectedName.test(el.className) || getComputedStyle(el).backgroundImage.includes("url(")) continue;
                if (panelList.some(p => el.contains(p))) continue;
                const r = el.getBoundingClientRect();
                if (r.width < innerWidth * 0.85 || r.height < 24 || r.height > 120
                        || r.top < -4 || r.bottom > minPanelTop + 12) continue;
                nextNavs.add(el);
                for (let anc = el.parentElement; anc && anc !== document.body; anc = anc.parentElement) {
                    if (panels.has(anc) || panelList.some(p => anc.contains(p))) break;
                    const ar = anc.getBoundingClientRect();
                    if (ar.width >= innerWidth * 0.85 && ar.height <= 120 && ar.bottom <= minPanelTop + 12) {
                        nextNavs.add(anc);
                    }
                }
                for (const child of el.querySelectorAll("div,section,nav,ul,li,a,span,button")) {
                    const cr = child.getBoundingClientRect();
                    if (cr.height >= 20 && cr.width >= 36 && !child.closest(protectedArea)
                            && !getComputedStyle(child).backgroundImage.includes("url(")) {
                        nextNavs.add(child);
                    }
                }
            }
            for (const node of nextNavs) {
                for (const pseudo of ["::before", "::after"]) {
                    const pcs = getComputedStyle(node, pseudo);
                    if (pcs.content === "none") continue;
                    const hasBg = pcs.backgroundImage !== "none"
                            || (pcs.backgroundColor !== "rgba(0, 0, 0, 0)" && pcs.backgroundColor !== "transparent");
                    if (!hasBg) continue;
                    const ph = parseFloat(pcs.height);
                    if (!(ph > 0 && ph <= 10)) {
                        nextPseudos.add(node);
                    }
                }
            }
        }
        detailNavs.forEach(el => {
            if (!nextNavs.has(el)) {
                el.removeAttribute("data-ng-detail-nav");
            }
        });
        detailNavs.clear();
        nextNavs.forEach(el => {
            el.setAttribute("data-ng-detail-nav", "");
            detailNavs.add(el);
        });
        detailNavPseudos.forEach(el => {
            if (!nextPseudos.has(el)) el.removeAttribute("data-ng-detail-nav-pseudo");
        });
        detailNavPseudos.clear();
        nextPseudos.forEach(el => {
            el.setAttribute("data-ng-detail-nav-pseudo", "");
            detailNavPseudos.add(el);
        });
    }

    function update() {
        observer.disconnect();
        try {
            if (document.body && document.head) {
                if (!style.isConnected) document.head.appendChild(style);
                render();
                return window[key].report;
            }
        } finally {
            observer.observe(document, {childList:true, subtree:true, characterData:true,
                attributes:true, attributeFilter:["class","style","hidden","aria-busy","aria-hidden"]});
        }
    }

    function updateMenus() {
        const next = new Set();
        if (detail && (background || cards)) {
            for (const el of document.querySelectorAll("div,ul,nav,[role=menu]")) {
                const r = el.getBoundingClientRect();
                if (r.top < -2 || r.top > innerHeight * .25 || r.right < innerWidth * .78
                        || r.width < 94 || r.width > innerWidth * .78 || r.height < 48
                        || r.height > innerHeight * .65 || el.closest("dialog,form,[role=dialog]")
                        || el.querySelector("input,textarea,iframe")) continue;
                const name = String(el.className);
                const labels = compact(el.textContent);
                if (labels !== "历史订单常见问题" && labels !== "常见问题历史订单"
                        && !(el.matches("[role=menu]") || /menu|popover|dropdown/i.test(name)
                            && el.children.length >= 2 && getComputedStyle(el).position !== "static")) continue;
                next.add(el);
            }
        }
        for (const el of menus) if (!next.has(el)) el.removeAttribute("data-ng-menu");
        menus.clear();
        for (const el of next) {
            if (Array.from(next).some(other => other !== el && other.contains(el))) {
                el.removeAttribute("data-ng-menu");
                continue;
            }
            el.setAttribute("data-ng-menu", "");
            menus.add(el);
        }
    }

    function render() {
        updateMenus();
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
        if (detail && (cards || background)) {
            collectDetailGroups(panels);
            for (const tile of document.querySelectorAll(".service-area__card,.broad-band-optional .card")) {
                const r = tile.getBoundingClientRect();
                if (r.width >= 90 && r.width <= innerWidth * .55 && r.height >= 48
                        && !tile.closest(protectedArea)) panels.add(tile);
            }
            for (const el of document.querySelectorAll("div,section,article,ul,ol,li")) {
                const rect = el.getBoundingClientRect();
                if (rect.width < innerWidth * .55 || rect.width > innerWidth * .98
                        || !visibleRounded(el, 100, 54) || !el.textContent.trim()
                        || el.closest(protectedArea) || el.querySelector("input,textarea,iframe")
                        || Array.from(panels).some(p => p.contains(el) || el.contains(p))) continue;
                const css = getComputedStyle(el);
                if (css.backgroundImage.includes("url(") || css.position === "fixed") continue;
                if (Array.from(el.querySelectorAll("div,section,article,ul")).some(child =>
                        child !== el && child.getBoundingClientRect().width >= innerWidth * .55
                        && visibleRounded(child, 100, 54))) continue;
                panels.add(el);
            }
        }
        for (const panel of panels) {
            if (panel.closest("[data-ng-menu]") || panel.closest(protectedArea)) panels.delete(panel);
        }
        const services = servicePanel(panels, recharge);
        if (services) panels.add(services);
        collectExtraCards(panels, recharge);
        collectDetailNavs(panels);
        protectIcons(panels);
        styleSimPillsAndBlueTags(panels);
        const next = new Set();
        const panelList = Array.from(panels);
        let fixed = 0;
        if (background && (panels.size || detail)) {
            next.add(document.documentElement);
            next.add(document.body);
            const ancestors = new Set();
            for (const panel of panels) {
                for (let p = panel.parentElement; p && p !== document.body; p = p.parentElement) ancestors.add(p);
            }
            const candidates = detail ? document.querySelectorAll("div,section,main,article,ul") : ancestors;
            for (const el of candidates) {
                if (panels.has(el) || el.closest(protectedArea) || el.closest(".sim-segment-tab,.broad-band-filter") || protectedName.test(el.className)
                        || panelList.some(p => p.contains(el))) continue;
                const r = el.getBoundingClientRect();
                if (r.width < innerWidth * .88 || r.height < 40) continue;
                const css = getComputedStyle(el);
                if (css.visibility === "hidden" || css.backgroundImage.includes("url(")
                        || isMaskIcon(el, css) || parseFloat(css.borderTopLeftRadius) > 4) continue;
                const name = el.className + " " + el.id;
                const shell = /(?:page|layout|wrap|container|root|content|loading|skeleton|__nuxt|__next)/i.test(name);
                if (css.position === "fixed") {
                    if (!detail || !shell || r.left > 4 || r.top > 4 || r.right < innerWidth - 4
                            || r.bottom < innerHeight * .85 || Number(css.opacity) < .95
                            || el.querySelector("dialog,[role=dialog],iframe,form,input,textarea")) continue;
                    fixed++;
                } else if (!ancestors.has(el) && !shell && el.tagName !== "MAIN"
                        && (r.width < innerWidth * .96 || r.height < innerHeight * .65)) continue;
                next.add(el);
            }
        }
        for (const el of changes) if (!next.has(el)) el.removeAttribute("data-ng-page");
        changes.clear();
        for (const el of next) {
            el.setAttribute("data-ng-page", "");
            changes.add(el);
        }
        for (const el of captions) el.removeAttribute("data-ng-caption");
        captions.clear();
        if (detail && background) {
            for (const el of document.querySelectorAll('[class*="empty"],[class*="loading"],[class*="no-data"],'
                    + '[class*="nodata"],[class*="error"],[role=status],[aria-busy=true]')) {
                if (el.closest(protectedArea) || el.closest("[data-ng-menu],button,a,[role=button]")
                        || panelList.some(p => p.contains(el))) continue;
                const walker = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
                while (walker.nextNode()) {
                    const node = walker.currentNode;
                    const label = node.parentElement;
                    if (!node.data.trim() || captions.has(label) || panelList.some(p => p.contains(label)) || label.closest(protectedArea)
                            || label.closest("button,a,[role=button],script,style,svg")) continue;
                    const fg = parseRgba(getComputedStyle(label).color);
                    if (!fg || fg[3] < .2 || Math.max(...fg.slice(0,3)) > 175
                            || Math.max(...fg.slice(0,3)) - Math.min(...fg.slice(0,3)) > 32) continue;
                    label.setAttribute("data-ng-caption", fg[3] < .7 ? "secondary" : "primary");
                    captions.add(label);
                }
            }
        }
        let blocked = 0;
        for (const el of next) {
            const css = getComputedStyle(el);
            if (parseRgba(css.backgroundColor)?.[3] > .05 || css.backgroundImage !== "none") blocked++;
        }
        window[key].report = [panels.size, services !== null, next.size >= 2 && !blocked, fixed, blocked, captions.size, menus.size,
            Boolean(detail && background && document.querySelector(".sim-segment-tab,.broad-band-filter"))];
        if (!cards) return;
        const current = new Set();
        const cardAttr = cards === 2
            ? (useNativeGlass ? "native-glass" : "glass")
            : cards === 3
                ? (useNativeGlass ? "native-flat" : "flat-glass")
                : "color";
        const innerAttr = cards === 2 ? "glass-inner" : cards === 3 ? "flat-glass-inner" : "inner";
        for (const element of panels) {
            element.setAttribute("data-ng-card", cardAttr);
            current.add(element);
            if (groups.has(element)) {
                const rows = visibleGroupRows(element);
                if (rows.length > 0) {
                    const lastRect = rows[rows.length - 1].getBoundingClientRect();
                    const r = element.getBoundingClientRect();
                    const contentH = Math.max(0, Math.round(lastRect.bottom - r.top));
                    if (cardAttr !== "native-flat" && cardAttr !== "native-glass" && contentH > 0 && r.bottom > lastRect.bottom + 8) {
                        const rad = Math.round(parseFloat(getComputedStyle(rows[0]).borderTopLeftRadius)
                                || parseFloat(getComputedStyle(element).borderTopLeftRadius) || 16);
                        element.setAttribute("data-ng-group-clip", "");
                        element.style.setProperty("--ng-group-h", contentH + "px");
                        element.style.setProperty("--ng-group-rad", rad + "px");
                    } else {
                        element.removeAttribute("data-ng-group-clip");
                        element.style.removeProperty("--ng-group-h");
                        element.style.removeProperty("--ng-group-rad");
                    }
                }
            }
            for (const child of element.querySelectorAll("div,section,li,button")) {
                if (child !== element && !panels.has(child) && child.childElementCount > 0
                        && visibleRounded(child, 54, 35)
                        && child.getBoundingClientRect().width < element.getBoundingClientRect().width * .65) {
                    child.setAttribute("data-ng-card", innerAttr);
                    current.add(child);
                }
            }
        }
        for (const element of assigned) {
            if (!current.has(element)) clearCard(element);
        }
        assigned.clear();
        current.forEach(element => assigned.add(element));
        wallpaperPanels = wpUrl && (cardAttr === "glass" || cardAttr === "flat-glass") ? Array.from(panels) : [];
        alignWallpaper();
    }

    let pending = false;
    let scrollTimer = 0;
    let clickTimers = [];
    function scheduleUpdate() {
        if (pending) return;
        pending = true;
        requestAnimationFrame(() => {
            pending = false;
            if (window[key]?.refresh === update) update();
        });
    }
    function onClick() {
        scheduleUpdate();
        clickTimers.forEach(clearTimeout);
        clickTimers = [setTimeout(scheduleUpdate, 120), setTimeout(scheduleUpdate, 320)];
    }
    let alignmentFrame = 0;
    function onScroll() {
        if (wallpaperPanels.length && !alignmentFrame) {
            alignmentFrame = requestAnimationFrame(() => {
                alignmentFrame = 0;
                alignWallpaper();
            });
        }
        clearTimeout(scrollTimer);
        scrollTimer = setTimeout(scheduleUpdate, 60);
    }
    const observer = new MutationObserver(records => {
        if (records.some(r => r.type !== "attributes" || r.attributeName !== "style"
                || (!assigned.has(r.target) && r.target !== document.documentElement))) scheduleUpdate();
    });
    window[key] = {
        signature,
        valid: () => style.isConnected && !!document.body,
        refresh: update,
        geometry() {
            const rows = [];
            for (const el of assigned) {
                const kind = el.getAttribute("data-ng-card");
                if (kind !== "native-flat" && kind !== "native-glass") continue;
                const r = el.getBoundingClientRect();
                if (r.width <= 0 || r.height <= 0) continue;
                const groupRows = groups.has(el) ? visibleGroupRows(el) : [];
                const bottom = groupRows.length > 0
                    ? Math.min(r.bottom, groupRows[groupRows.length - 1].getBoundingClientRect().bottom) : r.bottom;
                if (bottom <= r.top || r.right <= 0 || r.left >= innerWidth) continue;
                const radius = groupRows.length > 0
                    ? (parseFloat(getComputedStyle(groupRows[0]).borderTopLeftRadius)
                        || parseFloat(getComputedStyle(el).borderTopLeftRadius) || 16)
                    : (parseFloat(getComputedStyle(el).borderTopLeftRadius) || 0);
                rows.push([r.left + scrollX, r.top + scrollY, r.right + scrollX, bottom + scrollY, radius].map(Math.round));
            }
            return [innerWidth, rows];
        },
        report: [0, false],
        dispose() {
            observer.disconnect();
            cancelAnimationFrame(alignmentFrame);
            clearTimeout(scrollTimer);
            clickTimers.forEach(clearTimeout);
            clickTimers = [];
            document.removeEventListener("click", onClick, true);
            document.removeEventListener("scroll", onScroll, true);
            window.removeEventListener("resize", scheduleUpdate);
            groups.forEach(el => {
                el.removeAttribute("data-ng-group");
                el.removeAttribute("data-ng-group-clip");
                el.style.removeProperty("--ng-group-h");
                el.style.removeProperty("--ng-group-rad");
            });
            assigned.forEach(clearCard);
            simBars.forEach(el => el.removeAttribute("data-ng-sim-bar"));
            simPills.forEach(el => el.removeAttribute("data-ng-sim-pill"));
            blueFixed.forEach(el => el.removeAttribute("data-ng-blue-fix"));
            iconMasks.forEach(el => el.removeAttribute("data-ng-icon-mask"));
            iconImgs.forEach(el => el.removeAttribute("data-ng-icon-img"));
            detailNavs.forEach(el => {
                el.removeAttribute("data-ng-detail-nav");
            });
            detailNavPseudos.forEach(el => el.removeAttribute("data-ng-detail-nav-pseudo"));
            menus.forEach(node => node.removeAttribute("data-ng-menu"));
            captions.forEach(node => node.removeAttribute("data-ng-caption"));
            changes.forEach(node => node.removeAttribute("data-ng-page"));
            if (wpLayer) wpLayer.remove();
            style.remove();
            delete window[key];
        },
    };
    document.addEventListener("click", onClick, true);
    document.addEventListener("scroll", onScroll, {capture:true, passive:true});
    window.addEventListener("resize", scheduleUpdate);
    return update();
})
