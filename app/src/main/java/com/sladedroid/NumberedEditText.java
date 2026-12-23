package com.sladedroid;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.Layout;
import android.widget.EditText;

/** EditText with a fixed line-number gutter. Numbers are logical lines (a wrapped line shows one number). */
class NumberedEditText extends EditText {
    boolean numbers = true, ready;
    Runnable onCursor;                              // called when the cursor line / column may have changed
    int gutter, basePad, lines = 1, curLine = 1, lastDigits = 2;
    int cachePos, cacheLine;                       // newline-count cache: newlines before offset cachePos = cacheLine
    final Paint np = new Paint(Paint.ANTI_ALIAS_FLAG), bgp = new Paint(), lnp = new Paint();

    NumberedEditText(Context c) {
        super(c);
        np.setTypeface(Typeface.MONOSPACE); np.setTextAlign(Paint.Align.RIGHT);
        np.setTextSize(getTextSize() * 0.85f);
        ready = true;
        recount();
    }

    void setNumbers(boolean on) { numbers = on; applyPad(); invalidate(); }

    void setBasePadding(int left, int top, int right, int bottom) {
        basePad = left;
        super.setPadding(left + (numbers ? gutter : 0), top, right, bottom);
    }

    @Override public void setTextSize(float sp) {
        super.setTextSize(sp);
        if (ready) { np.setTextSize(getTextSize() * 0.85f); applyPad(); }
    }

    void applyPad() {
        if (!ready) return;
        np.setTextSize(getTextSize() * 0.85f);
        int digits = Math.max(2, String.valueOf(lines).length());
        gutter = numbers ? (int) (np.measureText("0") * digits) + Ui.dp(14) : 0;
        if (getPaddingLeft() != basePad + gutter) super.setPadding(basePad + gutter, getPaddingTop(), getPaddingRight(), getPaddingBottom());
    }

    /** Total number of logical lines and the cursor line (O(n), only when the text or selection changes). */
    void recount() {
        CharSequence t = getText();
        int n = 1;
        for (int i = 0, len = t.length(); i < len; i++) if (t.charAt(i) == '\n') n++;
        lines = n;
        cachePos = 0; cacheLine = 0;
        int d = Math.max(2, String.valueOf(lines).length());
        if (d != lastDigits) { lastDigits = d; post(this::applyPad); }
        cursor();
    }

    void cursor() {
        int sel = Math.max(0, Math.min(getSelectionStart(), getText().length()));
        curLine = 1 + newlinesBefore(sel);
        if (onCursor != null) onCursor.run();
    }

    /** 1-based column of the cursor inside its logical line. */
    int column() {
        CharSequence t = getText();
        int sel = Math.max(0, Math.min(getSelectionStart(), t.length())), p = sel;
        while (p > 0 && t.charAt(p - 1) != '\n') p--;
        return sel - p + 1;
    }

    @Override protected void onTextChanged(CharSequence text, int start, int before, int after) {
        super.onTextChanged(text, start, before, after);
        if (ready) recount();
    }

    @Override protected void onSelectionChanged(int selStart, int selEnd) {
        super.onSelectionChanged(selStart, selEnd);
        if (ready) { cursor(); invalidate(); }
    }

    /** Number of '\n' in [0, pos). Walks from the last answer (either direction), so scrolling costs only the distance moved. */
    int newlinesBefore(int pos) {
        CharSequence t = getText();
        int end = Math.max(0, Math.min(pos, t.length()));
        if (cachePos > t.length()) { cachePos = 0; cacheLine = 0; }
        int n = cacheLine, p = cachePos;
        if (end < p && end < p / 2) { n = 0; p = 0; }          // far behind: restart from the top
        for (; p < end; p++) if (t.charAt(p) == '\n') n++;
        for (; p > end; p--) if (t.charAt(p - 1) == '\n') n--;
        cachePos = p; cacheLine = n;
        return n;
    }

    /** Offset of the start of logical line n (1-based), clamped to the text. */
    int offsetOfLine(int n) {
        CharSequence t = getText();
        int off = 0;
        for (int line = 1; line < n && off < t.length(); ) { if (t.charAt(off++) == '\n') line++; }
        return Math.min(off, t.length());
    }

    @Override protected void onDraw(Canvas c) {
        super.onDraw(c);
        if (!numbers || !ready) return;
        Layout lay = getLayout();
        if (lay == null) return;
        int sx = getScrollX(), sy = getScrollY(), h = getHeight(), top = getExtendedPaddingTop();
        bgp.setColor(Theme.bg);
        c.drawRect(sx, sy, sx + gutter, sy + h, bgp);
        lnp.setColor(Theme.line);
        c.drawRect(sx + gutter - 1, sy, sx + gutter, sy + h, lnp);
        int first = lay.getLineForVertical(Math.max(0, sy - top)), last = Math.min(lay.getLineCount() - 1, lay.getLineForVertical(Math.max(0, sy - top + h)));
        CharSequence t = getText();
        int n = 1 + newlinesBefore(lay.getLineStart(first));
        for (int i = first; i <= last; i++) {
            int st = lay.getLineStart(i);
            boolean logical = st == 0 || t.charAt(st - 1) == '\n';
            if (i > first && logical) n++;
            if (!logical) continue;
            boolean cur = n == curLine;
            np.setColor(cur ? Theme.accent : Theme.sub);
            np.setFakeBoldText(cur);
            c.drawText(String.valueOf(n), sx + gutter - Ui.dp(7), lay.getLineBaseline(i) + top, np);
        }
    }
}
