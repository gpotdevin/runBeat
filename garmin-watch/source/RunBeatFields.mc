import Toybox.Activity;
import Toybox.Application;
import Toybox.Communications;
import Toybox.Graphics;
import Toybox.Lang;
import Toybox.Math;
import Toybox.System;
import Toybox.WatchUi;

// RunBeat data field — ONE full-screen data field app.
//
// "RunBeat Controls": target cadence [- num +], measured cadence (tap=FIX BPM), Not for run
//
// Add it to a full-screen data screen in the run activity.

// ============================================================
// Shared base
// ============================================================

class RunBeatFieldBase extends WatchUi.DataField {

    protected var _state;
    protected var _messages;
    protected var _cadenceBuffer;

    protected var _strAppName as String;
    protected var _strNoPlayback as String;
    protected var _strNoValue as String;
    protected var _strConnecting as String;
    protected var _strPhoneNotConnected as String;
    protected var _strPhoneNotSupported as String;

    function initialize() {
        WatchUi.DataField.initialize();
        _state = new WatchState();
        _cadenceBuffer = new CadenceRingBuffer();
        _messages = new MessageHandler(_state);
        _strAppName = WatchUi.loadResource(Rez.Strings.AppName) as String;
        _strNoPlayback = WatchUi.loadResource(Rez.Strings.NoPlayback) as String;
        _strNoValue = WatchUi.loadResource(Rez.Strings.NoValue) as String;
        _strConnecting = WatchUi.loadResource(Rez.Strings.Connecting) as String;
        _strPhoneNotConnected = WatchUi.loadResource(Rez.Strings.PhoneNotConnected) as String;
        _strPhoneNotSupported = WatchUi.loadResource(Rez.Strings.PhoneNotSupported) as String;
    }

    // True once registerForPhoneAppMessages has succeeded. On old CIQ API
    // levels (fr245 = 3.3.1) the call throws an UNCATCHABLE "Permission
    // Required" system error in a data-field context — the try/catch does
    // not suppress it — so we must guard proactively: only attempt the
    // registration on devices known to support it (CIQ >= 3.4.0). The
    // fr245 is the only target below that.
    private var _phoneOk as Boolean = false;

    function onShow() as Void {
        var supported = phoneMessagingSupported();
        _messages.phoneEnabled = supported;
        if (supported) {
            try {
                Communications.registerForPhoneAppMessages(_messages.method(:onPhoneMessage));
                _phoneOk = true;
                _messages.sendRequestState();
            } catch (e) {}
        }
    }

    function onHide() as Void {
        if (_phoneOk) {
            try {
                _messages.sendBye();
                Communications.registerForPhoneAppMessages(null);
            } catch (e) {}
            _phoneOk = false;
        }
    }

    // Toybox.Communications in a data field is only supported since CIQ
    // API 5.0.0 (per SDK docs, App_Types.html footnote "**"). On devices
    // running CIQ < 5.0.0, registerForPhoneAppMessages throws an
    // uncatchable "Permission Required" system error. Detected via
    // System.getDeviceSettings().monkeyVersion (available since API 1.0.0,
    // returns [major, minor, patch]).
    protected function phoneMessagingSupported() as Boolean {
        try {
            var v = System.getDeviceSettings().monkeyVersion;
            if (v != null && (v as Array)[0] < 5) {
                return false;
            }
        } catch (e) {}
        return true;
    }

    function onUpdate(dc as Graphics.Dc) as Void {
        var now = System.getTimer();
        sampleCadence(now);
        draw(dc, now);
    }

    function onTimerStart() as Void { safeReq(); }
    function onTimerResume() as Void { safeReq(); }
    function onTimerLap() as Void {
        // Auto km/lap splits also fire onTimerLap — keep this a no-op.
    }
    function onTimerStop() as Void {
        if (_phoneOk) {
            try { _messages.sendBye(); Communications.registerForPhoneAppMessages(null); } catch (e) {}
            _phoneOk = false;
        }
    }
    function onTimerPause() as Void { if (_phoneOk) { try { _messages.sendBye(); } catch (e) {} } }

    protected function safeReq() as Void {
        if (_phoneOk) {
            try { _messages.sendRequestState(); } catch (e) {}
        }
    }

    protected function sampleCadence(now as Number) as Void {
        try {
            var info = Activity.getActivityInfo();
            if (info != null) {
                var i = info as Activity.Info;
                if (i.currentCadence != null) { _cadenceBuffer.add(i.currentCadence, now); }
            }
        } catch (ex) {}
    }

    protected function connColor() as Number {
        if (!phoneMessagingSupported()) {
            return Graphics.COLOR_DK_GRAY;
        }
        if (!_state.hasConnected() || _state.isStale(System.getTimer())) {
            return Graphics.COLOR_YELLOW;
        }
        return _state.isRunBeatActive() ? Graphics.COLOR_GREEN : Graphics.COLOR_LT_GRAY;
    }

    // Status line shown when the phone link is unavailable: a distinct
    // message on devices that cannot do phone messaging at all (fr245 /
    // fr245m, CIQ 3.3.1) so the user can tell the field did start.
    protected function connText() as String {
        if (!phoneMessagingSupported()) {
            return _strPhoneNotSupported;
        }
        if (!_state.hasConnected()) {
            return _strConnecting;
        }
        if (_state.isStale(System.getTimer())) {
            return _strPhoneNotConnected;
        }
        return _strAppName;
    }

    protected function hitTest(rect, x as Number, y as Number) as Boolean {
        if (rect == null) { return false; }
        var r = rect as Array;
        return x >= (r[0] as Number) && x < (r[0] as Number) + (r[2] as Number) &&
               y >= (r[1] as Number) && y < (r[1] as Number) + (r[3] as Number);
    }

    protected function truncate(dc as Graphics.Dc, text as String, font, maxW as Number) as String {
        if (dc.getTextWidthInPixels(text, font) <= maxW) { return text; }
        var t = text;
        while (t.length() > 0 && dc.getTextWidthInPixels(t + "...", font) > maxW) {
            t = t.substring(0, t.length() - 1);
        }
        return t + "...";
    }

    function draw(dc as Graphics.Dc, now as Number) as Void {}
    function onTap(x as Number, y as Number) as Boolean { return false; }
}

// ============================================================
// CONTROLS — full screen
//   Row 1: TARGET  [-] [num] [+]   num tap = toggle speed corr (green/gray)
//   Row 2: measured cadence (blue, centered, tap=FIX BPM)
//   Row 3: Not for run (red, centered below measured cadence)
// ============================================================

class RunBeatControlsField extends RunBeatFieldBase {

    // Marquee scroll step in px per 1 Hz repaint for overlong title/artist
    // lines in the top section.
    static const MARQUEE_STEP = 2;
    static const MUSIC_ICON_WIDTH = 44;
    static const MUSIC_ICON_HEIGHT = 44;
    static const FOOT_ICON_WIDTH = 52;
    static const FOOT_ICON_HEIGHT = 36;
    static const BPM_GREEN = 0x00FF00;
    static const SHOE_BLUE = 0x0061C8;

    private var _strMarkLabel as String;
    private var _musicGreenIcon;
    private var _musicGrayIcon;
    private var _footBlueIcon;
    private var _zoneTop;              // title/artist tap zone (favorite toggle)
    private var _zonesT as Array = [];  // [minus, num, plus]
    private var _zonesB as Array = [];  // [measured cadence/FIX BPM, mark]
    private var _scrollTitle as Number = 0;  // marquee offset of the title line
    private var _scrollSub as Number = 0;    // marquee offset of the artist/album line
    private var _focus as Number = 0;        // focused zone index for button navigation

    function initialize() {
        RunBeatFieldBase.initialize();
        _strMarkLabel = WatchUi.loadResource(Rez.Strings.MarkNotForRunning) as String;
        _musicGreenIcon = WatchUi.loadResource(Rez.Drawables.MusicIconGreen) as BitmapResource;
        _musicGrayIcon = WatchUi.loadResource(Rez.Drawables.MusicIconGray) as BitmapResource;
        _footBlueIcon = WatchUi.loadResource(Rez.Drawables.FootIconBlue) as BitmapResource;
    }

    function draw(dc as Graphics.Dc, now as Number) as Void {
        var w = dc.getWidth();
        var h = dc.getHeight();
        dc.setColor(Graphics.COLOR_BLACK, Graphics.COLOR_BLACK);
        dc.clear();

        var fhTiny = dc.getFontHeight(Graphics.FONT_TINY);
        var fhSmall = dc.getFontHeight(Graphics.FONT_SMALL);
        var fhLarge = dc.getFontHeight(Graphics.FONT_LARGE);
        var fhNum = dc.getFontHeight(Graphics.FONT_NUMBER_MEDIUM);
        var runBeat = _state.isRunBeatActive();

        // Four compact rows: title, target, measured cadence, mark.
        var topH = fhLarge + fhTiny + 4;
        var midH = fhNum + 4;
        if (midH < MUSIC_ICON_HEIGHT) { midH = MUSIC_ICON_HEIGHT; }
        var cadenceH = fhNum + 2;
        if (cadenceH < FOOT_ICON_HEIGHT) { cadenceH = FOOT_ICON_HEIGHT; }
        var markH = fhTiny + 2;
        var totalH = topH + midH + cadenceH + markH;
        var topY = ((h - totalH) / 2).toNumber();  // center the whole group vertically
        if (topY < 0) { topY = 0; }
        var midY = topY + topH;
        var cadenceY = midY + midH;
        var markY = cadenceY + cadenceH;

        // ---- Top: track title + artist/album (tap = favorite toggle) ----
        // Title/artist turn yellow while the current track is a favorite;
        // overlong lines scroll (marquee) instead of being truncated.
        var topCy = topY + topH / 2;
        if (runBeat) {
            var textColor = _state.isFavorite ? Graphics.COLOR_YELLOW : Graphics.COLOR_WHITE;
            var title = _state.title.length() > 0 ? _state.title : _strNoValue;
            _scrollTitle = drawMarquee(dc, title, Graphics.FONT_LARGE,
                topY + fhLarge / 2 + 1, fhLarge, textColor, _scrollTitle);


            var sub = _state.artist;
            if (_state.album.length() > 0) {
                sub = sub.length() > 0 ? sub + " - " + _state.album : _state.album;
            }
            if (sub.length() > 0) {
                _scrollSub = drawMarquee(dc, sub, Graphics.FONT_TINY,
                    topY + fhLarge + 2 + fhTiny / 2, fhTiny, textColor, _scrollSub);


            }
        } else {
            // When the phone link is unavailable on this device entirely
            // (fr245/fr245m, CIQ 3.3.1), show that instead of "Nothing
            // playing" so the user can tell the field did start.
            var msg = phoneMessagingSupported() ? _strNoPlayback : connText();
            dc.setColor(phoneMessagingSupported() ? Graphics.COLOR_LT_GRAY : Graphics.COLOR_DK_GRAY,
                Graphics.COLOR_BLACK);
            dc.drawText(w / 2, topCy, Graphics.FONT_SMALL, msg,
                Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
        }
        _zoneTop = [0, topY, w, topH];

        // ---- Middle: [-] [num] [+] ----
        // Keep the controls in narrow side zones and give the icon + value
        // group the wider center so the larger artwork cannot collide with -/+.
        var sideW = (w / 4).toNumber();
        var centerW = w - sideW * 2;
        var numY = midY + midH / 2;

        dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_BLACK);
        dc.drawText((sideW / 2).toNumber(), numY, Graphics.FONT_NUMBER_MEDIUM, "-",
            Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);

        var target = _state.targetCadenceText();
        if (target.length() == 0) { target = _strNoValue; }
        var numColor = !runBeat ? Graphics.COLOR_DK_GRAY
            : (_state.speedCorrection ? BPM_GREEN : Graphics.COLOR_LT_GRAY);
        var musicIcon = (runBeat && _state.speedCorrection) ? _musicGreenIcon : _musicGrayIcon;
        dc.setColor(numColor, Graphics.COLOR_BLACK);
        var targetWidth = dc.getTextWidthInPixels(target, Graphics.FONT_NUMBER_MEDIUM);
        var targetGroupWidth = targetWidth + 4 + MUSIC_ICON_WIDTH;
        var targetLeft = sideW + ((centerW - targetGroupWidth) / 2).toNumber();
        drawMusicIcon(dc, targetLeft, numY - (MUSIC_ICON_HEIGHT / 2), musicIcon);
        dc.drawText(targetLeft + MUSIC_ICON_WIDTH + 4, numY, Graphics.FONT_NUMBER_MEDIUM, target,
            Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);

        dc.setColor(Graphics.COLOR_LT_GRAY, Graphics.COLOR_BLACK);
        dc.drawText(w - (sideW / 2).toNumber(), numY, Graphics.FONT_NUMBER_MEDIUM, "+",
            Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);

        _zonesT = [
            [0, midY, sideW, midH],
            [sideW, midY, centerW, midH],
            [w - sideW, midY, sideW, midH]
        ];

        // ---- Measured cadence: centered blue value with foot icon; tap = FIX BPM ----
        var mean = _cadenceBuffer.mean(now);
        var meanText = mean == null ? _strNoValue : (mean as Float).format("%.0f");
        var meanWidth = dc.getTextWidthInPixels(meanText, Graphics.FONT_NUMBER_MEDIUM);
        var meanGroupWidth = meanWidth + 4 + FOOT_ICON_WIDTH;
        var meanLeft = ((w - meanGroupWidth) / 2).toNumber();
        var meanY = cadenceY + cadenceH / 2;
        dc.setColor(SHOE_BLUE, Graphics.COLOR_BLACK);
        drawFootIcon(dc, meanLeft, meanY - (FOOT_ICON_HEIGHT / 2), _footBlueIcon);
        dc.drawText(meanLeft + FOOT_ICON_WIDTH + 4, meanY, Graphics.FONT_NUMBER_MEDIUM, meanText,
            Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);

        // ---- Mark: centered below the measured cadence ----
        var markCy = markY + markH / 2;
        var markColor = runBeat ? Graphics.COLOR_RED : Graphics.COLOR_DK_GRAY;
        var markMaxW = (chordWidthAt(dc, markCy) * 0.98).toNumber();
        if (markMaxW > 0) {
            dc.setColor(markColor, Graphics.COLOR_BLACK);
            dc.drawText(w / 2, markCy, Graphics.FONT_TINY,
                truncate(dc, _strMarkLabel, Graphics.FONT_TINY, markMaxW),
                Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
        }

        _zonesB = [
            [0, cadenceY, w, cadenceH],
            [0, markY, w, markH]
        ];

        // Focus outline on button-only devices (fr245/fr245m); touch
        // devices keep the tap-only UI with no indicator.
        if (!System.getDeviceSettings().isTouchScreen) {
            var fr = focusRect();
            if (fr != null) {
                dc.setPenWidth(2);
                dc.setColor(Graphics.COLOR_WHITE, Graphics.COLOR_BLACK);
                dc.drawRectangle(fr[0] as Number, fr[1] as Number,
                    fr[2] as Number, fr[3] as Number);
            }
        }
    }

    // Bitmap artwork keeps the icons consistent across watch displays.
    private function drawMusicIcon(dc as Graphics.Dc, x as Number, y as Number, icon) as Void {
        dc.drawBitmap(x, y, icon);
    }

    private function drawFootIcon(dc as Graphics.Dc, x as Number, y as Number, icon) as Void {
        dc.drawBitmap(x, y, icon);
    }

    // Draws one line of the top section. Text that fits is centered; wider
    // text scrolls left by MARQUEE_STEP px per repaint (draw runs at the 1 Hz
    // onUpdate cadence), clipped to maxW, and the offset wraps once the tail
    // has scrolled past the left edge. Returns the next scroll offset (0 for
    // text that fits, which also resets the marquee).
    // Available width at vertical position y, accounting for round screens:
    // on a round display the usable chord at y is 2*sqrt(r^2 - dy^2).
    private function chordWidthAt(dc as Graphics.Dc, y as Number) as Number {
        var w = dc.getWidth();
        var h = dc.getHeight();
        if (System.getDeviceSettings().screenShape != System.SCREEN_SHAPE_ROUND) {
            return (w * 0.94).toNumber();
        }
        var r = w / 2;
        var dy = y - h / 2;
        if (dy < 0) { dy = -dy; }
        if (dy >= r) { return 0; }
        var chord = 2 * Math.sqrt(r * r - dy * dy);
        var maxW = (w * 0.94).toNumber();
        return chord < maxW ? chord.toNumber() : maxW;
    }

    private function drawMarquee(dc as Graphics.Dc, text as String, font, y as Number,
                                 lineH as Number, color as Number,
                                 scroll as Number) as Number {
        var w = dc.getWidth();
        var maxW = chordWidthAt(dc, y);
        if (maxW <= 0) { return 0; }
        var tw = dc.getTextWidthInPixels(text, font);
        if (tw <= maxW) {
            dc.setColor(color, Graphics.COLOR_BLACK);
            dc.drawText((w / 2).toNumber(), y, font, text,
                Graphics.TEXT_JUSTIFY_CENTER | Graphics.TEXT_JUSTIFY_VCENTER);
            return 0;
        }
        var x0 = ((w - maxW) / 2).toNumber();
        dc.setColor(color, Graphics.COLOR_BLACK);
        dc.setClip(x0, (y - lineH / 2).toNumber(), maxW, lineH);
        dc.drawText(x0 - scroll, y, font, text,
            Graphics.TEXT_JUSTIFY_LEFT | Graphics.TEXT_JUSTIFY_VCENTER);
        dc.clearClip();
        var next = scroll + MARQUEE_STEP;
        if (next > tw) { next = 0; }
        return next;
    }
    // Zone indices in visual reading order:
    // 0=top(favorite), 1=minus, 2=num(speed-corr), 3=plus, 4=measured/FIX BPM, 5=mark.
    // Zones 4/5 only count while a RunBeat session is active.
    function zoneCount() as Number {
        return _state.isRunBeatActive() ? 6 : 4;
    }

    function focus() as Number { return _focus; }

    // Shared dispatch for touch and buttons: sends exactly the same
    // messages the old per-zone onTap branches sent.
    function activateZone(index as Number) as Void {
        switch (index) {
            case 0:
                _messages.sendFavoriteToggle();
                break;
            case 1:
                _messages.sendCadenceDelta(-1);
                break;
            case 2:
                _messages.sendSpeedCorrectionToggle();
                break;
            case 3:
                _messages.sendCadenceDelta(1);
                break;
            case 4:
                if (_state.isRunBeatActive()) {
                    var mean = _cadenceBuffer.mean(System.getTimer());
                    if (mean != null) { _messages.sendCadenceAvg(mean as Float); }
                }
                break;
            case 5:
                if (_state.isRunBeatActive()) { _messages.sendMarkNotForRunning(); }
                break;
        }
        try { WatchUi.requestUpdate(); } catch (e) {}
    }

    private function zoneAt(x as Number, y as Number) as Number {
        if (_zoneTop != null && hitTest(_zoneTop, x, y)) { return 0; }
        var zt = _zonesT;
        if (zt.size() >= 3) {
            if (hitTest(zt[0], x, y)) { return 1; }
            if (hitTest(zt[1], x, y)) { return 2; }
            if (hitTest(zt[2], x, y)) { return 3; }
        }
        var zb = _zonesB;
        if (zb.size() >= 2) {
            if (hitTest(zb[0], x, y)) { return 4; }
            if (hitTest(zb[1], x, y)) { return 5; }
        }
        return -1;
    }

    private function focusRect() {
        var n = zoneCount();
        if (_focus < 0 || _focus >= n) { return null; }
        switch (_focus) {
            case 0: return _zoneTop;
            case 1: return _zonesT.size() >= 1 ? _zonesT[0] : null;
            case 2: return _zonesT.size() >= 2 ? _zonesT[1] : null;
            case 3: return _zonesT.size() >= 3 ? _zonesT[2] : null;
            case 4: return _zonesB.size() >= 1 ? _zonesB[0] : null;
            case 5: return _zonesB.size() >= 2 ? _zonesB[1] : null;
        }
        return null;
    }

    function onTap(x as Number, y as Number) as Boolean {
        var idx = zoneAt(x, y);
        if (idx < 0) { return false; }
        activateZone(idx);
        return true;
    }

    // Button input on button-only devices: UP/DOWN move the focus with
    // wrap-around over the active zone list, ENTER activates it.
    function onKeyEvent(keyEvent as WatchUi.KeyEvent) as Boolean {
        var key = keyEvent.getKey();
        if (key == WatchUi.KEY_UP || key == WatchUi.KEY_DOWN) {
            var n = zoneCount();
            if (_focus >= n) { _focus = 0; }
            _focus = (_focus + (key == WatchUi.KEY_UP ? -1 : 1) + n) % n;
            try { WatchUi.requestUpdate(); } catch (e) {}
            return true;
        }
        if (key == WatchUi.KEY_ENTER) {
            activateZone(_focus);
            return true;
        }
        return false;
    }
}

class RunBeatControlsApp extends Application.AppBase {
    function initialize() { AppBase.initialize(); }
    function getInitialView() {
        var f = new RunBeatControlsField();
        return [f, new RunBeatFieldDelegate(f)];
    }
}

// ============================================================
// Shared input delegate
// ============================================================

class RunBeatFieldDelegate extends WatchUi.BehaviorDelegate {

    private var _field;

    function initialize(field) {
        BehaviorDelegate.initialize();
        _field = field;
    }

    function onSelect() as Boolean {
        _field.activateZone(_field.focus());
        return true;
    }

    function onKey(keyEvent as WatchUi.KeyEvent) as Boolean {
        // UP/DOWN/ENTER are handled by the field; anything else (incl.
        // BACK) falls through to the system default.
        return _field.onKeyEvent(keyEvent);
    }

    function onTap(clickEvent as WatchUi.ClickEvent) as Boolean {
        var c = clickEvent.getCoordinates();
        return _field.onTap(c[0] as Number, c[1] as Number);
    }

    function onBack() as Boolean { return false; }
}
