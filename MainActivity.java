package local.foldnav;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class MainActivity extends Activity {
    private boolean dark;
    private int canvas, cardBg, cardStroke, pillBg, accent, accentContainer, accentStroke;
    private int amberAccent, amberContainer, amberStroke, dangerInk, popupBg, popupStroke;
    private int ink, onAccent, secondary, muted, divider, rippleColor, switchOffTrack, thumbColor;

    private SharedPreferences prefs;
    private ScrollView scroll;
    private LinearLayout page, hero;
    private TextView heroTitle, heroSub;
    private TextView chipTop, chipBottom, chipScreen;
    private TextView rotationHint, paddingHint, heightHint;
    private TextView[] segmentViews = new TextView[3];
    private final int[] segmentModes = {1, 0, 2};
    private LinearLayout heightRow, paddingRow;
    private SeekBar heightSlider, paddingSlider;
    private ImageButton powerBtn;
    private PopupWindow powerPopup;
    private Dialog confirmDialog;
    private volatile boolean restarting;
    private int currentRotationMode = 1;
    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                if ("loaded".equals(key) || "version".equals(key)) {
                    runOnUiThread(() -> {
                        refresh();
                        if (scroll != null) scroll.requestApplyInsets();
                    });
                }
            };

    private void initPalette() {
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            canvas = 0xff0d1114;
            cardBg = 0xff161b20;
            cardStroke = 0xff232b33;
            pillBg = 0xff20272f;
            accent = 0xff34d399;
            accentContainer = 0xff132e25;
            accentStroke = 0xff1e4739;
            amberAccent = 0xfffbbf24;
            amberContainer = 0xff2d2312;
            amberStroke = 0xff4a3717;
            dangerInk = 0xfff87171;
            popupBg = 0xf21c2229;
            popupStroke = 0x29ffffff;
            ink = 0xfff1f5f9;
            onAccent = 0xff052e20;
            secondary = 0xff94a3b8;
            muted = 0xff64748b;
            divider = 0xff222931;
            rippleColor = 0x26ffffff;
            switchOffTrack = 0xff2d3742;
            thumbColor = 0xffffffff;
        } else {
            canvas = 0xfff3f6f8;
            cardBg = 0xffffffff;
            cardStroke = 0xffe5ebf0;
            pillBg = 0xffebf0f4;
            accent = 0xff0d7a63;
            accentContainer = 0xffe1f3ec;
            accentStroke = 0xffbfe4d5;
            amberAccent = 0xffb45309;
            amberContainer = 0xfffef3c7;
            amberStroke = 0xfffde68a;
            dangerInk = 0xffdc2626;
            popupBg = 0xfaffffff;
            popupStroke = 0xffdde5ec;
            ink = 0xff111920;
            onAccent = 0xffffffff;
            secondary = 0xff5b6772;
            muted = 0xff86939e;
            divider = 0xffeceff2;
            rippleColor = 0x18000000;
            switchOffTrack = 0xffd2dae2;
            thumbColor = 0xffffffff;
        }
    }

    private int dp(float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private GradientDrawable roundRect(int fill, float radiusDp, int strokeColor, float strokeDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(radiusDp));
        if (strokeDp > 0 && strokeColor != 0) d.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        return d;
    }

    private TextView text(String content, float sp, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(content);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        else view.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        return view;
    }

    private TextView chip(String content, int bg, int fg) {
        TextView badge = text(content, 12, fg, true);
        badge.setBackground(roundRect(bg, 999, 0, 0));
        badge.setPadding(dp(11), dp(5), dp(11), dp(5));
        badge.setSingleLine(true);
        return badge;
    }

    private View makeDivider() {
        View line = new View(this);
        line.setBackgroundColor(divider);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.75f)));
        lp.leftMargin = dp(20);
        lp.rightMargin = dp(20);
        line.setLayoutParams(lp);
        return line;
    }

    private LinearLayout card(String header) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 24, cardStroke, 1));
        box.setPadding(0, dp(6), 0, dp(8));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        page.addView(box, lp);

        if (header != null && !header.isEmpty()) {
            TextView title = text(header, 12.5f, accent, true);
            title.setLetterSpacing(0.04f);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.setMargins(dp(20), dp(12), dp(20), dp(4));
            box.addView(title, tlp);
        }
        return box;
    }

    private Switch modernSwitch(boolean checked) {
        Switch s = new Switch(this);
        s.setShowText(false);
        s.setSplitTrack(false);

        int trackW = dp(48);
        int trackH = dp(28);
        int thumbD = dp(22);

        GradientDrawable trackOn = new GradientDrawable();
        trackOn.setShape(GradientDrawable.RECTANGLE);
        trackOn.setCornerRadius(trackH / 2f);
        trackOn.setColor(accent);
        trackOn.setSize(trackW, trackH);

        GradientDrawable trackOff = new GradientDrawable();
        trackOff.setShape(GradientDrawable.RECTANGLE);
        trackOff.setCornerRadius(trackH / 2f);
        trackOff.setColor(switchOffTrack);
        trackOff.setSize(trackW, trackH);

        StateListDrawable track = new StateListDrawable();
        track.addState(new int[]{android.R.attr.state_checked}, trackOn);
        track.addState(new int[]{}, trackOff);

        GradientDrawable thumbCircle = new GradientDrawable();
        thumbCircle.setShape(GradientDrawable.OVAL);
        thumbCircle.setColor(thumbColor);
        thumbCircle.setSize(thumbD, thumbD);
        LayerDrawable thumb = new LayerDrawable(new Drawable[]{thumbCircle});
        int inset = dp(3);
        thumb.setLayerInset(0, inset, inset, inset, inset);

        s.setTrackDrawable(track);
        s.setThumbDrawable(thumb);
        s.setChecked(checked);
        return s;
    }

    private void addToggleRow(LinearLayout parent, String title, String desc, String key, boolean initial) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(20), dp(14), dp(18), dp(14));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 16, 0, 0)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = text(title, 15.5f, ink, true);
        TextView d = text(desc, 12.5f, secondary, false);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(2);
        texts.addView(t);
        texts.addView(d, dlp);

        Switch toggle = modernSwitch(prefs.getBoolean(key, initial));
        toggle.setOnCheckedChangeListener((view, checked) -> {
            save(prefs.edit().putBoolean(key, checked));
            if ("enabled".equals(key)) scroll.requestApplyInsets();
        });
        row.setOnClickListener(v -> toggle.toggle());

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.rightMargin = dp(14);
        row.addView(texts, textLp);
        row.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(row, -1, -2);
    }

    private LinearLayout addSliderRow(LinearLayout parent, String name, String key, int min, int max, int initial) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(14), dp(20), dp(10));

        LinearLayout topLine = new LinearLayout(this);
        topLine.setOrientation(LinearLayout.HORIZONTAL);
        topLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = text(name, 15f, ink, true);
        TextView badge = chip((prefs.getInt(key, initial)) + " px", accentContainer, accent);
        topLine.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
        topLine.addView(badge, new LinearLayout.LayoutParams(-2, -2));
        wrap.addView(topLine, -1, -2);

        SeekBar bar = new SeekBar(this);
        bar.setMax(max - min);
        bar.setContentDescription(name);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));

        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setShape(GradientDrawable.RECTANGLE);
        trackBg.setColor(pillBg);
        trackBg.setCornerRadius(dp(4));
        trackBg.setSize(-1, dp(6));

        GradientDrawable trackFill = new GradientDrawable();
        trackFill.setShape(GradientDrawable.RECTANGLE);
        trackFill.setColor(accent);
        trackFill.setCornerRadius(dp(4));
        trackFill.setSize(-1, dp(6));

        LayerDrawable progressDrawable = new LayerDrawable(new Drawable[]{
                trackBg,
                new ClipDrawable(trackFill, Gravity.START, ClipDrawable.HORIZONTAL)
        });
        progressDrawable.setId(0, android.R.id.background);
        progressDrawable.setId(1, android.R.id.progress);
        progressDrawable.setLayerHeight(0, dp(6));
        progressDrawable.setLayerHeight(1, dp(6));
        progressDrawable.setLayerGravity(0, Gravity.CENTER_VERTICAL);
        progressDrawable.setLayerGravity(1, Gravity.CENTER_VERTICAL);
        bar.setProgressDrawable(progressDrawable);

        GradientDrawable thumb = new GradientDrawable();
        thumb.setShape(GradientDrawable.OVAL);
        thumb.setColor(accent);
        thumb.setStroke(dp(3), cardBg);
        thumb.setSize(dp(22), dp(22));
        bar.setThumb(thumb);
        bar.setThumbOffset(dp(10));
        bar.setSplitTrack(false);

        int current = Math.max(min, Math.min(max, prefs.getInt(key, initial)));
        bar.setProgress(current - min);
        badge.setText(current + " px");

        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar slider, int progress, boolean user) {
                int val = min + progress;
                badge.setText(val + " px");
                if (user) save(prefs.edit().putInt(key, val));
                updatePaddingHint();
            }
            public void onStartTrackingTouch(SeekBar slider) {}
            public void onStopTrackingTouch(SeekBar slider) {}
        });

        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(40));
        blp.topMargin = dp(4);
        wrap.addView(bar, blp);
        parent.addView(wrap, -1, -2);

        if ("height".equals(key)) heightSlider = bar;
        else paddingSlider = bar;
        return wrap;
    }

    private void addRotationSegmented(LinearLayout parent) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(14), dp(20), dp(16));

        TextView title = text("系统旋转建议", 15.5f, ink, true);
        wrap.addView(title);

        currentRotationMode = prefs.contains("rotationMode")
                ? prefs.getInt("rotationMode", 1)
                : (prefs.contains("rotation") ? (prefs.getBoolean("rotation", true) ? 1 : 0) : 1);

        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(roundRect(pillBg, 14, 0, 0));
        track.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(10);

        String[] labels = {"仅内屏", "关闭", "全部"};
        for (int i = 0; i < 3; i++) {
            final int mode = segmentModes[i];
            TextView seg = text(labels[i], 13.5f, secondary, true);
            seg.setGravity(Gravity.CENTER);
            seg.setMinHeight(dp(36));
            seg.setClickable(true);
            seg.setFocusable(true);
            seg.setOnClickListener(v -> {
                if (currentRotationMode == mode) return;
                currentRotationMode = mode;
                updateSegmentedUI();
                save(prefs.edit().putInt("rotationMode", mode).putBoolean("rotation", mode != 0));
            });
            segmentViews[i] = seg;
            track.addView(seg, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        wrap.addView(track, tlp);

        rotationHint = text("", 12f, muted, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(8);
        wrap.addView(rotationHint, hlp);
        updateSegmentedUI();

        parent.addView(wrap, -1, -2);
    }

    private void updateSegmentedUI() {
        for (int i = 0; i < 3; i++) {
            boolean selected = segmentModes[i] == currentRotationMode;
            TextView seg = segmentViews[i];
            if (seg == null) continue;
            if (selected) {
                seg.setBackground(roundRect(accent, 11, 0, 0));
                seg.setTextColor(onAccent);
            } else {
                seg.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 11, 0, 0)));
                seg.setTextColor(secondary);
            }
        }
        if (rotationHint != null) {
            if (currentRotationMode == 1) {
                rotationHint.setText("推荐：仅内屏启用，合盖瞬间同步摘除按钮，避免拖慢切外屏");
            } else if (currentRotationMode == 0) {
                rotationHint.setText("内外屏均关闭系统旋转建议按钮");
            } else {
                rotationHint.setText("原厂行为：内外屏均允许弹出旋转建议");
            }
        }
    }

    private void updatePaddingHint() {
        int h = heightSlider != null ? (88 + heightSlider.getProgress()) : prefs.getInt("height", 110);
        if (paddingHint != null && paddingSlider != null) {
            int delta = -58 + paddingSlider.getProgress();
            int raw = Math.max(0, 58 + delta);
            int actual = Math.min(Math.max(0, h - 48), raw);
            paddingHint.setText("原始顶部内边距 58 px，当前实际 " + actual + " px"
                    + (actual < raw ? "（受高度限制已钳位）" : "（至少保留 48 px 内容区）"));
        }
        if (heightHint != null) {
            heightHint.setVisibility(h != 110 ? View.VISIBLE : View.GONE);
        }
    }

    private void save(SharedPreferences.Editor edit) {
        edit.putInt("revision", prefs.getInt("revision", 0) + 1).apply();
        refresh();
    }

    private void refresh() {
        long loaded = prefs.getLong("loaded", 0);
        boolean enabled = prefs.getBoolean("enabled", true);
        boolean pending = prefs.getInt("version", -1) != prefs.getInt("revision", 0);

        if (!enabled) {
            hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
            heroTitle.setTextColor(ink);
            heroTitle.setText("已暂停");
            heroSub.setText("模块总开关已关闭，点击右上角重启系统界面后生效");
        } else if (loaded == 0) {
            hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
            heroTitle.setTextColor(ink);
            heroTitle.setText("等待系统界面读取");
            heroSub.setText("请在 LSPosed 勾选「系统界面」，再点击右上角重启系统界面");
        } else if (pending) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText("待应用 · 配置已修改");
            heroSub.setText("上次读取 " + new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(loaded))
                    + "，请点击右上角重启系统界面");
        } else {
            hero.setBackground(roundRect(accentContainer, 24, accentStroke, 1));
            heroTitle.setTextColor(accent);
            heroTitle.setText("已生效 · 配置已同步");
            heroSub.setText("系统界面上次读取 "
                    + new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(loaded)));
        }

        boolean editing = prefs.getBoolean("experimentalLayout", false) && enabled;
        float alpha = editing ? 1f : 0.42f;
        if (heightSlider != null) heightSlider.setEnabled(editing);
        if (paddingSlider != null) paddingSlider.setEnabled(editing);
        if (heightRow != null) heightRow.setAlpha(alpha);
        if (paddingRow != null) paddingRow.setAlpha(alpha);
        if (heightHint != null) heightHint.setAlpha(alpha);
        if (paddingHint != null) paddingHint.setAlpha(alpha);
        updatePaddingHint();
    }

    private LinearLayout makePopupItem(String title, String subtitle, int titleColor, int subtitleColor, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(20), dp(13), dp(20), dp(13));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 14, 0, 0)));
        row.addView(text(title, 15.5f, titleColor, true));
        TextView sub = text(subtitle, 12f, subtitleColor, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(2);
        row.addView(sub, slp);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private void showPowerMenu(View anchor) {
        if (powerPopup != null && powerPopup.isShowing()) {
            powerPopup.dismiss();
            return;
        }
        int menuWidth = dp(224);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(roundRect(popupBg, 22, popupStroke, 1));
        menu.setClipToOutline(true);
        menu.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        menu.setElevation(dp(18));
        menu.setPadding(0, dp(8), 0, dp(8));

        menu.addView(makePopupItem("重启系统界面", "推荐 · 约 2 秒生效", ink, accent, () -> {
            if (powerPopup != null) powerPopup.dismiss();
            confirmRestart(false);
        }), -1, -2);

        View sep = new View(this);
        sep.setBackgroundColor(divider);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.75f)));
        slp.leftMargin = dp(18);
        slp.rightMargin = dp(18);
        menu.addView(sep, slp);

        menu.addView(makePopupItem("软重启 Android", "慎用 · 关闭全部应用", dangerInk, secondary, () -> {
            if (powerPopup != null) powerPopup.dismiss();
            confirmRestart(true);
        }), -1, -2);

        powerPopup = new PopupWindow(menu, menuWidth, ViewGroup.LayoutParams.WRAP_CONTENT, true);
        powerPopup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        powerPopup.setOutsideTouchable(true);
        powerPopup.setElevation(dp(18));

        int xOff = anchor.getWidth() - menuWidth;
        powerPopup.showAsDropDown(anchor, xOff, dp(8));

        menu.setPivotX(menuWidth);
        menu.setPivotY(0);
        menu.setScaleX(0.92f);
        menu.setScaleY(0.92f);
        menu.setAlpha(0f);
        menu.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(150)
                .setInterpolator(new DecelerateInterpolator())
                .start();
    }

    private void confirmRestart(boolean framework) {
        if (confirmDialog != null && confirmDialog.isShowing()) {
            confirmDialog.dismiss();
        }
        String title = framework ? "软重启 Android" : "重启系统界面";
        String msg = framework
                ? "将通过 Root 重启 Android 运行环境，所有应用会关闭且 HyperOS 偶发卡动画，请先保存工作。"
                : "将通过 Root 重新加载系统界面，状态栏和导航栏会短暂消失约 2 秒。";

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(24), dp(22), dp(24), dp(20));

        box.addView(text(title, 18f, framework ? dangerInk : ink, true));

        TextView body = text(msg, 14f, secondary, false);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(10);
        box.addView(body, blp);

        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, -2);
        barLp.topMargin = dp(22);

        TextView cancelBtn = text("取消", 14.5f, ink, true);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(pillBg, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        cancelBtn.setClickable(true);
        cancelBtn.setFocusable(true);
        cancelBtn.setOnClickListener(v -> dialog.dismiss());

        TextView okBtn = text("确认执行", 14.5f, framework ? 0xffffffff : onAccent, true);
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x33ffffff),
                roundRect(framework ? dangerInk : accent, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        okBtn.setClickable(true);
        okBtn.setFocusable(true);
        okBtn.setOnClickListener(v -> {
            dialog.dismiss();
            runRootRestart(framework);
        });

        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        cancelLp.rightMargin = dp(10);
        btnBar.addView(cancelBtn, cancelLp);
        btnBar.addView(okBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));
        box.addView(btnBar, barLp);

        dialog.setContentView(box);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(340), getResources().getDisplayMetrics().widthPixels - dp(40));
            win.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.45f);
        }
        confirmDialog = dialog;
        dialog.show();
    }

    private void runRootRestart(boolean framework) {
        if (restarting) return;
        restarting = true;
        new Thread(() -> {
            boolean ok = false;
            try {
                String command = framework
                        ? "setprop ctl.restart zygote"
                        : "PID=$(pidof com.android.systemui); [ -n \"$PID\" ] && kill -TERM $PID";
                Process process = new ProcessBuilder("su", "-c", command).start();
                ok = process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS)
                        && process.exitValue() == 0;
                if (process.isAlive()) process.destroy();
            } catch (Exception ignored) {
            } finally {
                restarting = false;
            }
            final boolean succeeded = ok;
            String message = succeeded ? "已请求重启" : "重启失败，请检查 Root 授权";
            runOnUiThread(() -> {
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
                if (succeeded && !framework && scroll != null) {
                    scroll.postDelayed(this::refresh, 3500);
                }
            });
        }).start();
    }

    @Override protected void onStart() {
        super.onStart();
        if (prefs != null) prefs.registerOnSharedPreferenceChangeListener(prefsListener);
    }

    @Override protected void onStop() {
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(prefsListener);
        super.onStop();
    }

    @Override protected void onDestroy() {
        if (powerPopup != null && powerPopup.isShowing()) powerPopup.dismiss();
        if (confirmDialog != null && confirmDialog.isShowing()) confirmDialog.dismiss();
        super.onDestroy();
    }

    @Override protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        initPalette();
        prefs = ConfigProvider.settings(this);

        getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);

        scroll = new ScrollView(this);
        scroll.setBackgroundColor(canvas);
        scroll.setFillViewport(true);
        scroll.setForceDarkAllowed(false);

        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(page, -1, -2);

        // Top Header Bar (KernelSU-inspired)
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(4), dp(4), dp(2), dp(6));

        LinearLayout titleWrap = new LinearLayout(this);
        titleWrap.setOrientation(LinearLayout.HORIZONTAL);
        titleWrap.setGravity(Gravity.CENTER_VERTICAL);
        TextView appName = text("FoldNav", 28, ink, true);
        appName.setLetterSpacing(-0.02f);
        titleWrap.addView(appName);

        TextView verBadge = chip("v0.9", accentContainer, accent);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
        vlp.leftMargin = dp(10);
        titleWrap.addView(verBadge, vlp);

        header.addView(titleWrap, new LinearLayout.LayoutParams(0, -2, 1f));

        powerBtn = new ImageButton(this);
        powerBtn.setImageResource(R.drawable.ic_power);
        powerBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        powerBtn.setColorFilter(ink);
        powerBtn.setContentDescription("重启选项");
        powerBtn.setPadding(dp(11), dp(11), dp(11), dp(11));
        powerBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(cardBg, 999, cardStroke, 1),
                roundRect(0xffffffff, 999, 0, 0)));
        powerBtn.setOnClickListener(v -> showPowerMenu(v));
        header.addView(powerBtn, new LinearLayout.LayoutParams(dp(44), dp(44)));
        page.addView(header, -1, -2);

        // Hero Status Card
        hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(roundRect(accentContainer, 24, accentStroke, 1));
        hero.setPadding(dp(20), dp(18), dp(20), dp(16));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(10);
        page.addView(hero, hlp);

        heroTitle = text("", 16.5f, accent, true);
        heroSub = text("", 12.5f, secondary, false);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-1, -2);
        hslp.topMargin = dp(4);
        hero.addView(heroTitle);
        hero.addView(heroSub, hslp);

        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(12);
        chipTop = chip("状态栏 -- px", cardBg, ink);
        chipBottom = chip("底占位 -- px", cardBg, ink);
        chipScreen = chip("检测中", cardBg, accent);
        LinearLayout.LayoutParams cgap = new LinearLayout.LayoutParams(-2, -2);
        cgap.leftMargin = dp(8);
        chips.addView(chipTop, new LinearLayout.LayoutParams(-2, -2));
        chips.addView(chipBottom, cgap);
        LinearLayout.LayoutParams cgap2 = new LinearLayout.LayoutParams(-2, -2);
        cgap2.leftMargin = dp(8);
        chips.addView(chipScreen, cgap2);
        hero.addView(chips, clp);

        // Card 1: Core & Gesture Navigation
        LinearLayout navCard = card("核心与手势导航");
        addToggleRow(navCard, "启用 FoldNav", "模块总开关，修改后点右上角重启系统界面", "enabled", true);
        navCard.addView(makeDivider());
        addToggleRow(navCard, "隐藏手势横条", "保留手势操作，隐藏底部小白条", "hide", true);
        navCard.addView(makeDivider());
        addToggleRow(navCard, "移除底部导航栏占位", "消除底部空白，保留手势触发区", "clear", true);
        navCard.addView(makeDivider());
        addRotationSegmented(navCard);

        // Card 2: Inner Screen Status Bar Layout
        LinearLayout topCard = card("内屏状态栏布局");
        addToggleRow(topCard, "调整内屏四向布局", "正反横竖屏共用参数，外屏保持原厂不变", "experimentalLayout", false);
        topCard.addView(makeDivider());
        heightRow = addSliderRow(topCard, "状态栏高度", "height", 88, 140, 110);
        heightHint = text("提示：KSU 模块已固定全局内屏为 110 px，建议保持 110 px 以避免应用顶栏高度不一致", 12f, amberAccent, false);
        LinearLayout.LayoutParams hhlp = new LinearLayout.LayoutParams(-1, -2);
        hhlp.setMargins(dp(20), 0, dp(20), dp(10));
        heightHint.setVisibility(View.GONE);
        topCard.addView(heightHint, hhlp);
        topCard.addView(makeDivider());
        paddingRow = addSliderRow(topCard, "顶部内边距偏移", "paddingDelta", -58, 0, -30);

        paddingHint = text("", 12f, muted, false);
        LinearLayout.LayoutParams phlp = new LinearLayout.LayoutParams(-1, -2);
        phlp.setMargins(dp(20), dp(2), dp(20), dp(10));
        topCard.addView(paddingHint, phlp);

        // Footer note
        TextView footer = text("仅勾选「系统界面」即可 · 全局内屏 110 px 由 KernelSU 模块提供", 12, muted, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(-1, -2);
        flp.topMargin = dp(18);
        page.addView(footer, flp);

        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            DisplayMetrics dm = v.getResources().getDisplayMetrics();
            int side = Math.max(dp(18), (dm.widthPixels - dp(560)) / 2);
            page.setPadding(side + safe.left, dp(12) + safe.top, side + safe.right, dp(32) + safe.bottom);

            int statusTop = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int navBottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
            Display d = getDisplay();
            Display.Mode m = d != null ? d.getMode() : null;
            boolean isInner;
            if (m != null) {
                int pw = m.getPhysicalWidth(), ph = m.getPhysicalHeight();
                isInner = Math.min(pw, ph) == 1672 && Math.max(pw, ph) == 2364;
            } else {
                isInner = Math.min(dm.widthPixels, dm.heightPixels) >= dp(550);
            }
            chipTop.setText("状态栏 " + statusTop + " px");
            chipBottom.setText("底占位 " + navBottom + " px");
            chipScreen.setText(isInner ? "内屏" : "外屏");
            return insets;
        });

        setContentView(scroll);
        scroll.post(() -> {
            WindowInsetsController controller = scroll.getWindowInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
        });
        refresh();
    }
}
