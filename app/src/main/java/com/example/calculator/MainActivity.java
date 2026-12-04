package com.example.calculator;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.RelativeSizeSpan;
import android.text.style.SuperscriptSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

public class MainActivity extends Activity {

    // ---- palette (taken from the reference screenshot) ----
    static final int C_BG       = 0xFF000000;
    static final int C_KEY_DIGIT = 0xFF45434F;   // 0-9 . and top pills
    static final int C_KEY_SMALL = 0xFF3E3C48;   // scientific keys
    static final int C_KEY_LIGHT = 0xFFC3C0D2;   // AC % ⌫ ÷ × − +
    static final int C_KEY_EQ    = 0xFFF8AF53;   // =
    static final int C_TEXT      = 0xFFFFFFFF;
    static final int C_DIM       = 0xFF9E9BAD;

    static final String[][] ROWS = {
        {"INV", "DEG", "x!", "(", ")"},
        {"sin", "cos", "tan", "log", "ln"},
        {"x^2", "x^y", "π", "e", "√"},
        {"AC", "%", "⌫", "÷"},
        {"7", "8", "9", "×"},
        {"4", "5", "6", "−"},
        {"1", "2", "3", "+"},
        {"MODE", "0", ".", "="}
    };
    static final List<String> LIGHT = Arrays.asList("AC", "%", "⌫", "÷", "×", "−", "+");
    static final String OPS = "÷×−+";

    StringBuilder expr = new StringBuilder();
    TextView display, preview, modeLabel;
    FrameLayout frame;
    LinearLayout histBox;
    ScrollView histScroll;
    final HashMap<String, View> keys = new HashMap<>();
    final List<String[]> history = new ArrayList<>();   // {expression, result}, newest first
    boolean inv = false, rad = true, done = false, haptic = true;
    Typeface fRegular, fBold;
    SharedPreferences prefs;

    int dp(float v) { return (int) (v * getResources().getDisplayMetrics().density + .5f); }

    // =====================================================================
    //  UI
    // =====================================================================
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = getSharedPreferences("calc", MODE_PRIVATE);
        haptic = prefs.getBoolean("haptic", true);
        fRegular = getResources().getFont(R.font.comic_relief);
        fBold = getResources().getFont(R.font.comic_relief_bold);
        loadHistory();

        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(10), dp(16), dp(16));

        // ---------- top bar ----------
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);

        ImageView copy = icon(R.drawable.ic_window, 22);
        copy.setBackground(ripple(C_KEY_DIGIT, 100));
        top.addView(copy, new LinearLayout.LayoutParams(dp(48), dp(48)));

        View spacer = new View(this);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));

        LinearLayout right = new LinearLayout(this);
        right.setGravity(Gravity.CENTER);
        right.setBackground(new KeyDrawable(C_KEY_DIGIT, dp(1.4f)));
        ImageView clock = icon(R.drawable.ic_history, 24);
        ImageView menu = icon(R.drawable.ic_more, 24);
        clock.setBackground(plainRipple());
        menu.setBackground(plainRipple());
        right.addView(clock, new LinearLayout.LayoutParams(dp(58), dp(48)));
        right.addView(menu, new LinearLayout.LayoutParams(dp(58), dp(48)));
        top.addView(right);
        root.addView(top);

        copy.setOnClickListener(v -> copyToClipboard(currentText()));
        clock.setOnClickListener(v -> showHistory());
        menu.setOnClickListener(v -> showMenu(right));

        // ---------- history (previous calculations) ----------
        histScroll = new ScrollView(this);
        histScroll.setFillViewport(true);
        histScroll.setVerticalScrollBarEnabled(false);
        histScroll.setVerticalFadingEdgeEnabled(true);
        histScroll.setFadingEdgeLength(dp(48));
        histBox = new LinearLayout(this);
        histBox.setOrientation(LinearLayout.VERTICAL);
        histBox.setGravity(Gravity.BOTTOM | Gravity.END);
        histBox.setPadding(dp(4), dp(8), dp(4), dp(8));
        histScroll.addView(histBox, new ViewGroup.LayoutParams(-1, -2));
        root.addView(histScroll, new LinearLayout.LayoutParams(-1, 0, 1));

        // ---------- display: RAD | expression ----------
        LinearLayout line = new LinearLayout(this);
        line.setGravity(Gravity.BOTTOM);
        modeLabel = new TextView(this);
        modeLabel.setText("RAD");
        modeLabel.setTextColor(0xFFE2E0EA);
        modeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        modeLabel.setTypeface(fRegular);
        modeLabel.setPadding(dp(4), 0, dp(10), dp(12));
        line.addView(modeLabel);

        display = new TextView(this);
        display.setTextColor(C_TEXT);
        display.setTypeface(fRegular);
        display.setGravity(Gravity.END | Gravity.BOTTOM);
        display.setMaxLines(2);
        display.setIncludeFontPadding(false);
        display.setAutoSizeTextTypeUniformWithConfiguration(20, 40, 1, TypedValue.COMPLEX_UNIT_SP);
        display.setText("0");
        line.addView(display, new LinearLayout.LayoutParams(0, dp(86), 1));
        root.addView(line);

        // ---------- small live preview (answer before pressing "=") ----------
        preview = new TextView(this);
        preview.setTextColor(C_DIM);
        preview.setTypeface(fRegular);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        preview.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        preview.setSingleLine(true);
        preview.setPadding(0, 0, dp(2), 0);
        root.addView(preview, new LinearLayout.LayoutParams(-1, dp(48)));

        // ---------- keypad ----------
        LinearLayout pad = new LinearLayout(this);
        pad.setOrientation(LinearLayout.VERTICAL);
        pad.setPadding(0, dp(8), 0, dp(12));
        for (int r = 0; r < ROWS.length; r++) {
            boolean small = r < 3;
            LinearLayout row = new LinearLayout(this);
            for (String k : ROWS[r]) {
                View v = key(k, small);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(small ? 42 : 46), 1);
                lp.setMargins(dp(4), dp(3), dp(4), dp(3));
                row.addView(v, lp);
                keys.put(k, v);
            }
            pad.addView(row);
        }
        root.addView(pad);

        frame = new FrameLayout(this);
        frame.setBackgroundColor(C_BG);
        frame.addView(root, new FrameLayout.LayoutParams(-1, -1));

        // edge-to-edge with correct padding for status / navigation bars
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        frame.setOnApplyWindowInsetsListener((v, i) -> {
            root.setPadding(dp(16), i.getSystemWindowInsetTop() + dp(10),
                    dp(16), i.getSystemWindowInsetBottom() + dp(16));
            return i;
        });
        setContentView(frame);
        renderHistory();
        refresh();
    }

    ImageView icon(int res, int sizeDp) {
        ImageView iv = new ImageView(this);
        iv.setImageResource(res);
        iv.setScaleType(ImageView.ScaleType.CENTER);
        iv.setColorFilter(C_TEXT);
        return iv;
    }

    RippleDrawable ripple(int fill, int radiusDp) {
        KeyDrawable g = new KeyDrawable(fill, dp(1.4f));
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(100));
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), g, mask);
    }

    RippleDrawable plainRipple() {
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(dp(100));
        return new RippleDrawable(ColorStateList.valueOf(0x44FFFFFF), null, mask);
    }

    CharSequence label(String raw) {
        int p = raw.indexOf('^');
        if (p < 0) return raw;
        SpannableStringBuilder sb = new SpannableStringBuilder(raw.substring(0, p) + raw.substring(p + 1));
        sb.setSpan(new SuperscriptSpan(), p, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new RelativeSizeSpan(.72f), p, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return sb;
    }

    View key(String k, boolean small) {
        int fill = k.equals("=") ? C_KEY_EQ : LIGHT.contains(k) ? C_KEY_LIGHT
                : small ? C_KEY_SMALL : C_KEY_DIGIT;
        View v;
        int res = 0;
        switch (k) {
            case "⌫": res = R.drawable.ic_backspace; break;
            case "MODE": res = R.drawable.ic_calc_mode; break;
            case "÷": res = R.drawable.ic_op_div; break;
            case "×": res = R.drawable.ic_op_times; break;
            case "−": res = R.drawable.ic_op_minus; break;
            case "+": res = R.drawable.ic_op_plus; break;
            case "=": res = R.drawable.ic_op_eq; break;
        }
        if (res != 0) {
            ImageView iv = icon(res, 22);
            v = iv;
        } else {
            TextView t = new TextView(this);
            t.setText(label(k));
            t.setTextColor(C_TEXT);
            t.setGravity(Gravity.CENTER);
            t.setTypeface(fBold);
            t.setIncludeFontPadding(false);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, small ? 14 : 23);
            if (k.equals("AC") || k.equals("%")) {
                t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
                t.getPaint().setFakeBoldText(true);                  // extra-heavy like the reference
            }
            v = t;
        }
        v.setBackground(ripple(fill, 100));
        v.setOnClickListener(x -> {
            if (haptic) x.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            press(k);
        });
        v.setOnTouchListener((x, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) x.animate().scaleX(.94f).scaleY(.94f).setDuration(70).start();
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL)
                x.animate().scaleX(1f).scaleY(1f).setDuration(110).start();
            return false;
        });
        if (k.equals("⌫")) v.setOnLongClickListener(x -> { press("AC"); return true; });
        return v;
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }


    // =====================================================================
    //  Menu (⋮) – glass card with animation
    // =====================================================================
    void showMenu(View anchor) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(8), dp(8), dp(8), dp(8));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF2A2931);
        bg.setCornerRadius(dp(26));
        bg.setStroke(dp(1), 0x33FFFFFF);
        card.setBackground(bg);

        final PopupWindow pw = new PopupWindow(card, ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, true);
        pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        pw.setElevation(dp(16));

        String[] items = {"Copy result", "Clear history", haptic ? "Vibration: On" : "Vibration: Off"};
        for (int n = 0; n < items.length; n++) {
            final int idx = n;
            TextView t = new TextView(this);
            t.setText(items[n]);
            t.setTypeface(fBold);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            t.setTextColor(n == 1 ? C_KEY_EQ : C_TEXT);
            t.setMinWidth(dp(200));
            t.setPadding(dp(18), dp(13), dp(18), dp(13));
            t.setBackground(plainRipple());
            t.setAlpha(0f);
            t.setTranslationY(-dp(6));
            t.setOnClickListener(v -> {
                pw.dismiss();
                if (idx == 0) copyToClipboard(currentText());
                else if (idx == 1) { history.clear(); saveHistory(); renderHistory(); refresh(); toast("History cleared"); }
                else { haptic = !haptic; prefs.edit().putBoolean("haptic", haptic).apply(); }
            });
            card.addView(t, new LinearLayout.LayoutParams(-1, -2));
            t.animate().alpha(1f).translationY(0f).setStartDelay(60 + n * 45L).setDuration(200).start();
        }
        card.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        card.setPivotX(card.getMeasuredWidth());
        card.setPivotY(0f);
        card.setScaleX(.82f);
        card.setScaleY(.82f);
        card.setAlpha(0f);
        pw.showAsDropDown(anchor, 0, dp(6), Gravity.END);
        card.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190)
                .setInterpolator(new DecelerateInterpolator(1.4f)).start();
    }

    // =====================================================================
    //  "=" animation: the small answer grows and rises into the display
    // =====================================================================
    void riseAnimation(final String result, final float startSizePx, final float startRight, final float startBottom) {
        display.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                display.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                startRise(result, startSizePx, startRight, startBottom);
            }
        });
        // safety net: never leave the display hidden
        display.postDelayed(() -> { display.setAlpha(1f); preview.setAlpha(1f); }, 1000);
    }

    void startRise(String result, float startSizePx, float startRight, float startBottom) {
        int[] fl = new int[2], dl = new int[2];
        frame.getLocationInWindow(fl);
        display.getLocationInWindow(dl);
        final float endSize = display.getTextSize();

        final TextView ov = new TextView(this);
        ov.setText(result);
        ov.setTypeface(fRegular);
        ov.setIncludeFontPadding(false);
        ov.setSingleLine(true);
        ov.setGravity(Gravity.END | Gravity.BOTTOM);
        ov.setTextSize(TypedValue.COMPLEX_UNIT_PX, endSize);
        ov.setTextColor(C_DIM);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(display.getWidth(), display.getHeight());
        lp.leftMargin = dl[0] - fl[0];
        lp.topMargin = dl[1] - fl[1];
        frame.addView(ov, lp);
        ov.setPivotX(display.getWidth());
        ov.setPivotY(display.getHeight());

        final float s0 = startSizePx / endSize;
        final float dx0 = startRight - (dl[0] + display.getWidth());
        final float dy0 = (startBottom - dp(11)) - (dl[1] + display.getHeight());
        final ArgbEvaluator ev = new ArgbEvaluator();
        ValueAnimator va = ValueAnimator.ofFloat(0f, 1f);
        va.setDuration(440);
        va.setInterpolator(new DecelerateInterpolator(1.8f));
        va.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            float sc = s0 + (1f - s0) * t;
            ov.setScaleX(sc);
            ov.setScaleY(sc);
            ov.setTranslationX(dx0 * (1f - t));
            ov.setTranslationY(dy0 * (1f - t));
            ov.setTextColor((int) ev.evaluate(t, C_DIM, C_TEXT));
        });
        va.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator an) {
                display.setAlpha(1f);
                frame.removeView(ov);
            }
        });
        preview.animate().alpha(1f).setStartDelay(160).setDuration(300).start();
        va.start();
    }

    // =====================================================================
    //  History
    // =====================================================================
    TextView histText(String s, float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(bold ? fBold : fRegular);
        t.setGravity(Gravity.END);
        return t;
    }

    /** Previous calculations shown above the current input (oldest on top). */
    void renderHistory() {
        histBox.removeAllViews();
        int start = done ? 1 : 0;   // right after "=" the newest one is already on the main display
        for (int i = history.size() - 1; i >= start; i--) {
            final String[] h = history.get(i);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.END);
            item.setPadding(0, dp(6), 0, dp(6));
            item.addView(histText(h[0], 16, 0xFF8A8799, false));
            item.addView(histText("= " + h[1], 22, 0xFFD6D3E4, true));
            item.setOnClickListener(v -> insert(h[1], true));
            histBox.addView(item, new LinearLayout.LayoutParams(-2, -2));
        }
        histScroll.post(() -> histScroll.fullScroll(View.FOCUS_DOWN));
    }

    void showHistory() {
        Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(dp(22), dp(18), dp(22), dp(22));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF1B1A21);
        float r = dp(30);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("History");
        title.setTextColor(C_TEXT);
        title.setTypeface(fBold);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView clear = new TextView(this);
        clear.setText("Clear");
        clear.setTextColor(C_KEY_EQ);
        clear.setTypeface(fBold);
        clear.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        clear.setPadding(dp(14), dp(8), dp(14), dp(8));
        clear.setOnClickListener(v -> {
            history.clear(); saveHistory(); renderHistory(); refresh(); d.dismiss();
        });
        if (!history.isEmpty()) head.addView(clear);
        sheet.addView(head);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        if (history.isEmpty()) {
            TextView e = new TextView(this);
            e.setText("No history yet");
            e.setTextColor(C_DIM);
            e.setTypeface(fRegular);
            e.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            e.setGravity(Gravity.CENTER);
            e.setPadding(0, dp(48), 0, dp(48));
            list.addView(e, new LinearLayout.LayoutParams(-1, -2));
        }
        int idxCount = 0;
        for (String[] h : history) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setPadding(0, dp(12), 0, dp(12));
            TextView a = histText(h[0], 15, 0xFF8A8799, false);
            a.setGravity(Gravity.START);
            TextView c = histText("= " + h[1], 24, C_TEXT, true);
            c.setGravity(Gravity.START);
            item.addView(a);
            item.addView(c);
            item.setOnClickListener(v -> { insert(h[1], true); d.dismiss(); });
            list.addView(item, new LinearLayout.LayoutParams(-1, -2));
            item.setAlpha(0f);
            item.setTranslationY(dp(18));
            item.animate().alpha(1f).translationY(0f).setStartDelay(140 + Math.min(idxCount++, 8) * 45L).setDuration(260).start();
            View div = new View(this);
            div.setBackgroundColor(0xFF2B2A33);
            list.addView(div, new LinearLayout.LayoutParams(-1, dp(1)));
        }
        sv.addView(list);
        sheet.addView(sv, new LinearLayout.LayoutParams(-1, dp(380)));

        d.setContentView(sheet);
        if (d.getWindow() != null) d.getWindow().setWindowAnimations(R.style.SheetAnim);
        d.show();
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
    }

    void loadHistory() {
        String raw = prefs.getString("history", "");
        history.clear();
        if (raw.isEmpty()) return;
        for (String e : raw.split("\u0001")) {
            String[] p = e.split("\u0002");
            if (p.length == 2) history.add(p);
        }
    }

    void saveHistory() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(history.size(), 100); i++) {
            if (i > 0) sb.append('\u0001');
            sb.append(history.get(i)[0]).append('\u0002').append(history.get(i)[1]);
        }
        prefs.edit().putString("history", sb.toString()).apply();
    }

    // =====================================================================
    //  Input handling
    // =====================================================================
    String currentText() {
        String s = display.getText().toString();
        return s.equals("Error") ? "" : s;
    }

    void copyToClipboard(String s) {
        if (s.isEmpty()) return;
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("calculator", s));
        toast("Copied");
    }

    void refresh() {
        display.setText(expr.length() == 0 ? "0" : expr.toString());
        if (done && !history.isEmpty()) {
            preview.setText(history.get(0)[0] + " =");          // like the stock calculator
        } else {
            String p = Engine.preview(expr.toString(), !rad);
            preview.setText(p == null ? "" : "= " + p);         // answer shown small, before "="
        }
    }

    void insert(String s, boolean startsNew) {
        if (done && startsNew) expr.setLength(0);
        boolean wasDone = done;
        done = false;
        expr.append(s);
        if (wasDone) renderHistory();
        refresh();
    }

    boolean lastIsOp() {
        return expr.length() > 0 && OPS.indexOf(expr.charAt(expr.length() - 1)) >= 0;
    }

    boolean numberHasDot() {
        for (int i = expr.length() - 1; i >= 0; i--) {
            char c = expr.charAt(i);
            if (c == '.') return true;
            if (!Character.isDigit(c)) return false;
        }
        return false;
    }

    void press(String k) {
        switch (k) {
            case "INV":
                inv = !inv;
                setLabel("sin", inv ? "sin^−1" : "sin");
                setLabel("cos", inv ? "cos^−1" : "cos");
                setLabel("tan", inv ? "tan^−1" : "tan");
                setLabel("log", inv ? "10^x" : "log");
                setLabel("ln", inv ? "e^x" : "ln");
                ((KeyDrawable) ((RippleDrawable) keys.get("INV").getBackground()).getDrawable(0))
                        .setFill(inv ? C_KEY_LIGHT : C_KEY_SMALL);
                break;
            case "DEG":
                rad = !rad;
                modeLabel.setText(rad ? "RAD" : "DEG");
                setLabel("DEG", rad ? "DEG" : "RAD");
                refresh();
                break;
            case "AC":
                expr.setLength(0);
                if (done) { done = false; renderHistory(); }
                refresh();
                break;
            case "⌫": {
                if (done) { expr.setLength(0); done = false; renderHistory(); }
                else {
                    String s = expr.toString();
                    if (s.endsWith("√(")) s = s.substring(0, s.length() - 2);
                    else if (s.matches(".*[a-z]+\\($")) s = s.replaceAll("[a-z]+\\($", "");
                    else if (s.length() > 0) s = s.substring(0, s.length() - 1);
                    expr = new StringBuilder(s);
                }
                refresh();
                break;
            }
            case "=": evaluate(); break;
            case "MODE":
                haptic = !haptic;
                prefs.edit().putBoolean("haptic", haptic).apply();
                toast(haptic ? "Vibration on" : "Vibration off");
                break;
            case "sin": case "cos": case "tan":
                insert((inv ? "a" : "") + k + "(", true); break;
            case "log": insert(inv ? "10^(" : "log(", true); break;
            case "ln":  insert(inv ? "e^(" : "ln(", true); break;
            case "√":   insert("√(", true); break;
            case "x^2": insert("²", false); break;
            case "x^y": insert("^", false); break;
            case "x!":  insert("!", false); break;
            case "%":   insert("%", false); break;
            case ".":
                if (!done && numberHasDot()) break;
                insert(expr.length() == 0 || done || !Character.isDigit(expr.charAt(expr.length() - 1)) ? "0." : ".", true);
                break;
            case "÷": case "×": case "−": case "+": {
                if (expr.length() == 0) {                 // nothing typed yet
                    if (k.equals("−")) insert(k, false);
                    break;
                }
                if (lastIsOp()) {
                    char last = expr.charAt(expr.length() - 1);
                    boolean allowNeg = k.equals("−") && (last == '×' || last == '÷');   // 5×−3
                    if (!allowNeg) expr.setLength(expr.length() - 1);
                }
                insert(k, false);
                break;
            }
            default: insert(k, true);   // digits  π  e  (  )
        }
    }

    void setLabel(String key, String raw) {
        View v = keys.get(key);
        if (v instanceof TextView) ((TextView) v).setText(label(raw));
        if (key.equals("DEG") || key.equals("sin")) { /* refresh preview on mode change */ }
    }

    void evaluate() {
        if (expr.length() == 0 || done) return;
        try {
            String e = expr.toString();
            String r = Engine.eval(e, !rad);

            // remember where the small answer is right now
            boolean animate = preview.getText().length() > 0;
            int[] pl = new int[2];
            preview.getLocationInWindow(pl);
            float startSize = preview.getTextSize();
            float startRight = pl[0] + preview.getWidth() - preview.getPaddingRight();
            float startBottom = pl[1] + preview.getHeight();

            if (history.isEmpty() || !history.get(0)[0].equals(e) || !history.get(0)[1].equals(r)) {
                history.add(0, new String[]{e, r});
                saveHistory();
            }
            expr = new StringBuilder(r);
            done = true;
            if (animate) { display.setAlpha(0f); preview.setAlpha(0f); }
            renderHistory();
            refresh();
            if (animate) riseAnimation(r, startSize, startRight, startBottom);
        } catch (Exception ex) {
            expr.setLength(0);
            done = false;
            display.setAlpha(1f);
            display.setText("Error");
            preview.setText("");
        }
    }
}
