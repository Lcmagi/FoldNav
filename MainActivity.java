package local.foldnav;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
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
import android.net.Uri;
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
import android.widget.HorizontalScrollView;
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
    private static final class Tier {
        final String name;
        final String tag;
        final String desc;
        final int portH;
        final int landH;
        final int portPad;
        final int landPad;

        Tier(String name, String tag, String desc, int portH, int landH, int portPad, int landPad) {
            this.name = name;
            this.tag = tag;
            this.desc = desc;
            this.portH = portH;
            this.landH = landH;
            this.portPad = portPad;
            this.landPad = landPad;
        }
    }

    // Calibrated linked portrait/landscape tiers for Xiaomi 18 Fold (41px icon strip, r=142px corners).
    // Top padding leaves comfortable breathing space below the top bezel while trimming wasted bottom gap,
    // and portrait icon bottom stays <= landscape height on Comfort/Compact to prevent cross-rotation overlap.
    private static final Tier[] TIERS = {
            new Tier("舒适", null, "观感舒展 · 跨向零重叠", 110, 92, 42, 34),
            new Tier("紧凑", "推荐", "呼吸感与空间最平衡", 96, 76, 28, 24),
            new Tier("超紧凑", null, "更高屏占比 · 紧贴内容", 88, 66, 24, 16),
            new Tier("极致", null, "极限压缩 · 偶需切向重开", 80, 56, 18, 10)
    };
    private static final int DEFAULT_TIER_INDEX = 1; // 紧凑 (96 / 76)

    private boolean dark;
    private int canvas, cardBg, cardStroke, pillBg, accent, accentContainer, accentStroke;
    private int amberAccent, amberContainer, amberStroke, dangerInk, popupBg, popupStroke;
    private int ink, onAccent, secondary, muted, divider, rippleColor, switchOffTrack, thumbColor;

    private SharedPreferences prefs;
    private ScrollView scroll;
    private LinearLayout page, hero;
    private TextView heroTitle, heroSub, heroActionBtn;
    private TextView chipTop, chipBottom, chipRro, chipScreen;
    private TextView rotationHint, ksuDesc, layoutDesc, layoutLockBadge;

    private LinearLayout ksuRow, layoutRow, tierSection, advToggleRow, advPanel;
    private Switch ksuSwitch, layoutSwitch;
    private TextView tierSummaryHint, advToggleLabel, advCustomBadge, advChevron;

    private final LinearLayout[] tierCards = new LinearLayout[TIERS.length];
    private final TextView[] tierTitles = new TextView[TIERS.length];
    private final TextView[] tierTags = new TextView[TIERS.length];
    private final TextView[] tierMetrics = new TextView[TIERS.length];
    private final TextView[] tierDescs = new TextView[TIERS.length];

    private TextView portHBadge, landHBadge, portPadBadge, landPadBadge;
    private SeekBar portHSlider, landHSlider, portPadSlider, landPadSlider;

    private final TextView[] segmentViews = new TextView[3];
    private final int[] segmentModes = {1, 0, 2};
    private ImageButton powerBtn;
    private PopupWindow powerPopup;
    private Dialog confirmDialog;
    private TextView updateBadge, updateSub;
    private boolean checkingUpdate;

    private int currentRotationMode = 1;
    private int activePortRro = -1;
    private int activeLandRro = -1;
    private int lastPortraitCutoutTop = -1;
    private int ksuConfiguredPort = -1;
    private int ksuConfiguredLand = -1;
    private boolean ksuModuleInstalled;
    private boolean ksuBusy;
    private boolean advExpanded;
    private boolean suppressEvents;
    private volatile boolean restarting;

    private final SharedPreferences.OnSharedPreferenceChangeListener prefsListener =
            (sp, key) -> {
                if ("loaded".equals(key) || "version".equals(key)) {
                    runOnUiThread(() -> {
                        activePortRro = KsuModuleManager.getActivePortRroHeight(this);
                        activeLandRro = KsuModuleManager.getActiveLandRroHeight(this);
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
        TextView badge = text(content, 11.5f, fg, true);
        badge.setBackground(roundRect(bg, 999, 0, 0));
        badge.setPadding(dp(10), dp(4.5f), dp(10), dp(4.5f));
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
        d.setLineSpacing(dp(2), 1f);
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

    private void addKsuModuleRow(LinearLayout parent) {
        ksuRow = new LinearLayout(this);
        ksuRow.setOrientation(LinearLayout.HORIZONTAL);
        ksuRow.setGravity(Gravity.CENTER_VERTICAL);
        ksuRow.setPadding(dp(20), dp(14), dp(18), dp(14));
        ksuRow.setClickable(true);
        ksuRow.setFocusable(true);
        ksuRow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 16, 0, 0)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = text("全局状态栏高度模块（KernelSU RRO）", 15.5f, ink, true);
        ksuDesc = text("", 12.5f, secondary, false);
        ksuDesc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(3);
        texts.addView(t);
        texts.addView(ksuDesc, dlp);

        boolean initialKsu = prefs.getBoolean("ksuEnabled", activePortRro > 0);
        ksuSwitch = modernSwitch(initialKsu);
        ksuSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            applyKsuAsync(checked, getSelectedPortHeight(), getSelectedLandHeight(), true);
        });
        ksuRow.setOnClickListener(v -> {
            if (!ksuBusy && ksuSwitch.isEnabled()) ksuSwitch.toggle();
        });

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.rightMargin = dp(14);
        ksuRow.addView(texts, textLp);
        ksuRow.addView(ksuSwitch, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(ksuRow, -1, -2);
    }

    private void addInterlockedLayoutRow(LinearLayout parent) {
        layoutRow = new LinearLayout(this);
        layoutRow.setOrientation(LinearLayout.HORIZONTAL);
        layoutRow.setGravity(Gravity.CENTER_VERTICAL);
        layoutRow.setPadding(dp(20), dp(14), dp(18), dp(14));
        layoutRow.setClickable(true);
        layoutRow.setFocusable(true);
        layoutRow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 16, 0, 0)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);

        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text("调整内屏四向布局", 15.5f, ink, true);
        layoutLockBadge = chip("已由 KSU 模块锁定", accentContainer, accent);
        layoutLockBadge.setVisibility(View.GONE);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
        blp.leftMargin = dp(8);
        titleLine.addView(t);
        titleLine.addView(layoutLockBadge, blp);

        layoutDesc = text("", 12.5f, secondary, false);
        layoutDesc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(3);
        texts.addView(titleLine);
        texts.addView(layoutDesc, dlp);

        layoutSwitch = modernSwitch(prefs.getBoolean("experimentalLayout", false));
        layoutSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (isLayoutLocked()) {
                suppressEvents = true;
                layoutSwitch.setChecked(true);
                suppressEvents = false;
                return;
            }
            save(prefs.edit().putBoolean("experimentalLayout", checked));
        });
        layoutRow.setOnClickListener(v -> {
            if (!isLayoutLocked()) layoutSwitch.toggle();
        });

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.rightMargin = dp(14);
        layoutRow.addView(texts, textLp);
        layoutRow.addView(layoutSwitch, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(layoutRow, -1, -2);
    }

    private void addTierSelectorSection(LinearLayout parent) {
        tierSection = new LinearLayout(this);
        tierSection.setOrientation(LinearLayout.VERTICAL);
        tierSection.setPadding(dp(18), dp(14), dp(18), dp(12));

        TextView heading = text("横竖屏联动档位", 15f, ink, true);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.leftMargin = dp(2);
        tierSection.addView(heading, hlp);

        for (int rowIdx = 0; rowIdx < 2; rowIdx++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(10);
            for (int colIdx = 0; colIdx < 2; colIdx++) {
                final int idx = rowIdx * 2 + colIdx;
                Tier tier = TIERS[idx];

                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(dp(14), dp(12), dp(14), dp(12));
                tile.setClickable(true);
                tile.setFocusable(true);
                tile.setOnClickListener(v -> selectTier(idx));

                LinearLayout topRow = new LinearLayout(this);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                TextView nameView = text(tier.name, 15.5f, ink, true);
                topRow.addView(nameView, new LinearLayout.LayoutParams(0, -2, 1f));

                TextView tagView = chip(tier.tag != null ? tier.tag : "", accentContainer, accent);
                tagView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tagView.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
                tagView.setVisibility(tier.tag != null ? View.VISIBLE : View.GONE);
                topRow.addView(tagView, new LinearLayout.LayoutParams(-2, -2));

                TextView metricView = text("竖 " + tier.portH + " · 横 " + tier.landH + " px", 12.5f, accent, true);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
                mlp.topMargin = dp(5);

                TextView descView = text(tier.desc, 11.5f, secondary, false);
                descView.setLineSpacing(dp(1.5f), 1f);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
                dlp.topMargin = dp(3);

                tile.addView(topRow, -1, -2);
                tile.addView(metricView, mlp);
                tile.addView(descView, dlp);

                tierCards[idx] = tile;
                tierTitles[idx] = nameView;
                tierTags[idx] = tagView;
                tierMetrics[idx] = metricView;
                tierDescs[idx] = descView;

                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(0, -1, 1f);
                if (colIdx == 0) tileLp.rightMargin = dp(10);
                row.addView(tile, tileLp);
            }
            tierSection.addView(row, rlp);
        }

        tierSummaryHint = text("", 12f, secondary, false);
        tierSummaryHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams shlp = new LinearLayout.LayoutParams(-1, -2);
        shlp.topMargin = dp(10);
        shlp.leftMargin = dp(2);
        tierSection.addView(tierSummaryHint, shlp);

        parent.addView(tierSection, -1, -2);
    }

    private void addAdvancedDrawer(LinearLayout parent) {
        advToggleRow = new LinearLayout(this);
        advToggleRow.setOrientation(LinearLayout.HORIZONTAL);
        advToggleRow.setGravity(Gravity.CENTER_VERTICAL);
        advToggleRow.setPadding(dp(20), dp(13), dp(20), dp(13));
        advToggleRow.setClickable(true);
        advToggleRow.setFocusable(true);
        advToggleRow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 16, 0, 0)));

        advToggleLabel = text("高级微调（自定义高度与文字位置）", 14f, secondary, true);
        advCustomBadge = chip("自定义", amberContainer, amberAccent);
        advCustomBadge.setVisibility(View.GONE);
        advChevron = text("展开 ▾", 12.5f, muted, true);

        advToggleRow.addView(advToggleLabel, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams cblp = new LinearLayout.LayoutParams(-2, -2);
        cblp.rightMargin = dp(8);
        advToggleRow.addView(advCustomBadge, cblp);
        advToggleRow.addView(advChevron, new LinearLayout.LayoutParams(-2, -2));
        advToggleRow.setOnClickListener(v -> {
            advExpanded = !advExpanded;
            updateAdvancedVisibility();
        });
        parent.addView(advToggleRow, -1, -2);

        advPanel = new LinearLayout(this);
        advPanel.setOrientation(LinearLayout.VERTICAL);
        advPanel.setPadding(dp(20), dp(4), dp(20), dp(12));
        advPanel.setVisibility(View.GONE);

        // 1. Portrait height slider
        portHBadge = chip("", accentContainer, accent);
        int portSteps = (KsuModuleManager.MAX_PORT_HEIGHT - KsuModuleManager.MIN_PORT_HEIGHT) / KsuModuleManager.STEP;
        portHSlider = addCompactSlider(advPanel, "竖屏状态栏高度", portHBadge, portSteps,
                (progress, user) -> {
                    int val = KsuModuleManager.MIN_PORT_HEIGHT + progress * KsuModuleManager.STEP;
                    if (user) {
                        int maxPad = Math.max(0, Math.max(val, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
                        int curPad = Math.min(maxPad, getSelectedPortPad());
                        save(prefs.edit().putInt("height", val).putInt("portPad", curPad));
                    }
                },
                () -> syncKsuIfNeeded());

        // 2. Landscape height slider
        landHBadge = chip("", accentContainer, accent);
        int landSteps = (KsuModuleManager.MAX_LAND_HEIGHT - KsuModuleManager.MIN_LAND_HEIGHT) / KsuModuleManager.STEP;
        landHSlider = addCompactSlider(advPanel, "横屏状态栏高度", landHBadge, landSteps,
                (progress, user) -> {
                    int val = KsuModuleManager.MIN_LAND_HEIGHT + progress * KsuModuleManager.STEP;
                    if (user) {
                        int maxPad = Math.max(0, Math.max(val, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
                        int curPad = Math.min(maxPad, getSelectedLandPad());
                        save(prefs.edit().putInt("landHeight", val).putInt("landPad", curPad));
                    }
                },
                () -> syncKsuIfNeeded());

        // 3. Portrait icon vertical position slider
        portPadBadge = chip("", pillBg, ink);
        portPadSlider = addCompactSlider(advPanel, "竖屏时间/图标上下位置（越大越靠下）", portPadBadge, 52,
                (progress, user) -> {
                    if (user) save(prefs.edit().putInt("portPad", progress).putInt("paddingDelta", progress - 58));
                }, null);

        // 4. Landscape icon vertical position slider
        landPadBadge = chip("", pillBg, ink);
        landPadSlider = addCompactSlider(advPanel, "横屏时间/图标上下位置（越大越靠下）", landPadBadge, 40,
                (progress, user) -> {
                    if (user) save(prefs.edit().putInt("landPad", progress));
                }, null);

        TextView advTip = text("提示：竖屏与横屏高度差建议控制在 24 px 内，可避免淘宝等缓存高度的应用在旋转后出现文字重叠。", 11.5f, muted, false);
        advTip.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(8);
        advPanel.addView(advTip, tlp);

        parent.addView(advPanel, -1, -2);
    }

    private interface SliderChangeFn { void onChange(int progress, boolean user); }

    private SeekBar addCompactSlider(LinearLayout parent, String label, TextView badge, int max,
                                     SliderChangeFn onChange, Runnable onStop) {
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(10);
        top.addView(text(label, 13.5f, ink, true), new LinearLayout.LayoutParams(0, -2, 1f));
        top.addView(badge, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(top, tlp);

        SeekBar bar = makeStyledSeekBar(label, max);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int progress, boolean user) {
                if (suppressEvents) return;
                onChange.onChange(progress, user);
                updateVisualState();
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {
                if (onStop != null) onStop.run();
            }
        });
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, dp(36));
        blp.topMargin = dp(2);
        parent.addView(bar, blp);
        return bar;
    }

    private SeekBar makeStyledSeekBar(String desc, int max) {
        SeekBar bar = new SeekBar(this);
        bar.setMax(max);
        bar.setContentDescription(desc);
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
        thumb.setSize(dp(20), dp(20));
        bar.setThumb(thumb);
        bar.setThumbOffset(dp(10));
        bar.setSplitTrack(false);
        return bar;
    }

    private void addRotationSegmented(LinearLayout parent) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(dp(20), dp(14), dp(20), dp(16));

        wrap.addView(text("系统旋转建议", 15.5f, ink, true));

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

    private int matchTierIndex(int portH, int landH, int portPad, int landPad) {
        for (int i = 0; i < TIERS.length; i++) {
            Tier t = TIERS[i];
            if (t.portH == portH && t.landH == landH && t.portPad == portPad && t.landPad == landPad) {
                return i;
            }
        }
        return -1;
    }

    private int matchHeightTierIndex(int portH, int landH) {
        for (int i = 0; i < TIERS.length; i++) {
            if (TIERS[i].portH == portH && TIERS[i].landH == landH) return i;
        }
        return -1;
    }

    private String tierDisplayName(int portH, int landH, int portPad, int landPad) {
        int exact = matchTierIndex(portH, landH, portPad, landPad);
        if (exact >= 0) return TIERS[exact].name + "档";
        int byHeight = matchHeightTierIndex(portH, landH);
        if (byHeight >= 0) return TIERS[byHeight].name + "（微调）";
        return "自定义";
    }

    private void selectTier(int index) {
        if (ksuBusy || index < 0 || index >= TIERS.length) return;
        if (!isEditingEnabled()) return;
        int prevPortH = getSelectedPortHeight();
        int prevLandH = getSelectedLandHeight();
        int prevPortPad = getSelectedPortPad();
        int prevLandPad = getSelectedLandPad();
        Tier t = TIERS[index];
        save(prefs.edit()
                .putInt("height", t.portH)
                .putInt("landHeight", t.landH)
                .putInt("portPad", t.portPad)
                .putInt("landPad", t.landPad)
                .putInt("paddingDelta", t.portPad - 58));
        syncControlsFromState();
        refresh();
        if (isKsuDesired() && (t.portH != ksuConfiguredPort || t.landH != ksuConfiguredLand)) {
            applyKsuAsync(true, t.portH, t.landH, false, prevPortH, prevLandH, prevPortPad, prevLandPad);
        }
    }

    private void syncKsuIfNeeded() {
        int p = getSelectedPortHeight();
        int l = getSelectedLandHeight();
        if (isKsuDesired() && (p != ksuConfiguredPort || l != ksuConfiguredLand)) {
            int fbP = ksuConfiguredPort > 0 ? ksuConfiguredPort : (activePortRro > 0 ? activePortRro : TIERS[DEFAULT_TIER_INDEX].portH);
            int fbL = ksuConfiguredLand > 0 ? ksuConfiguredLand : (getEffectiveActiveLandRro() > 0 ? getEffectiveActiveLandRro() : TIERS[DEFAULT_TIER_INDEX].landH);
            applyKsuAsync(true, p, l, false, fbP, fbL, getSelectedPortPad(), getSelectedLandPad());
        }
    }

    private int getSelectedPortHeight() {
        Tier def = TIERS[DEFAULT_TIER_INDEX];
        return KsuModuleManager.snapPortHeight(prefs.getInt("height", def.portH));
    }

    private int getSelectedLandHeight() {
        Tier def = TIERS[DEFAULT_TIER_INDEX];
        return KsuModuleManager.snapLandHeight(prefs.getInt("landHeight", def.landH));
    }

    private int getSelectedPortPad() {
        Tier def = TIERS[DEFAULT_TIER_INDEX];
        int fallback = Math.max(0, Math.min(52, getSelectedPortHeight() - 68));
        return Math.max(0, Math.min(52, prefs.getInt("portPad", fallback)));
    }

    private int getSelectedLandPad() {
        int fallback = Math.max(0, Math.min(40, getSelectedLandHeight() - 52));
        return Math.max(0, Math.min(40, prefs.getInt("landPad", fallback)));
    }

    private int getEffectiveActiveLandRro() {
        return activeLandRro > 0 ? activeLandRro : activePortRro;
    }

    private boolean isKsuDesired() {
        return prefs.getBoolean("ksuEnabled", ksuModuleInstalled || activePortRro > 0);
    }

    private boolean isLayoutLocked() {
        return isKsuDesired() || activePortRro > 0;
    }

    private boolean isEditingEnabled() {
        return (isLayoutLocked() || prefs.getBoolean("experimentalLayout", false))
                && prefs.getBoolean("enabled", true);
    }

    private boolean needsSoftRebootForKsu() {
        if (isKsuDesired()) {
            return activePortRro != getSelectedPortHeight()
                    || getEffectiveActiveLandRro() != getSelectedLandHeight();
        }
        return activePortRro > 0 || activeLandRro > 0;
    }

    private void applyKsuAsync(boolean enable, int targetPort, int targetLand, boolean revertSwitchOnFail) {
        applyKsuAsync(enable, targetPort, targetLand, revertSwitchOnFail,
                getSelectedPortHeight(), getSelectedLandHeight(), getSelectedPortPad(), getSelectedLandPad());
    }

    private void applyKsuAsync(boolean enable, int targetPort, int targetLand, boolean revertSwitchOnFail,
                               int prevPortH, int prevLandH, int prevPortPad, int prevLandPad) {
        if (ksuBusy) return;
        ksuBusy = true;
        refresh();
        new Thread(() -> {
            KsuModuleManager.Result res = KsuModuleManager.apply(this, enable, targetPort, targetLand);
            runOnUiThread(() -> {
                ksuBusy = false;
                if (res.ok) {
                    int sp = KsuModuleManager.snapPortHeight(targetPort);
                    int sl = KsuModuleManager.snapLandHeight(targetLand);
                    ksuModuleInstalled = enable;
                    ksuConfiguredPort = enable ? sp : -1;
                    ksuConfiguredLand = enable ? sl : -1;
                    SharedPreferences.Editor ed = prefs.edit()
                            .putBoolean("ksuEnabled", enable)
                            .putInt("height", sp)
                            .putInt("landHeight", sl);
                    if (enable) {
                        ed.putBoolean("experimentalLayout", true);
                        if (!prefs.contains("portPad")) {
                            int pp = getSelectedPortPad();
                            ed.putInt("portPad", pp).putInt("paddingDelta", pp - 58);
                        }
                        if (!prefs.contains("landPad")) {
                            ed.putInt("landPad", getSelectedLandPad());
                        }
                    }
                    save(ed);
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                } else {
                    if (revertSwitchOnFail && ksuSwitch != null) {
                        suppressEvents = true;
                        ksuSwitch.setChecked(!enable);
                        suppressEvents = false;
                    } else if (!revertSwitchOnFail) {
                        prefs.edit()
                                .putInt("height", KsuModuleManager.snapPortHeight(prevPortH))
                                .putInt("landHeight", KsuModuleManager.snapLandHeight(prevLandH))
                                .putInt("portPad", prevPortPad)
                                .putInt("landPad", prevLandPad)
                                .putInt("paddingDelta", prevPortPad - 58)
                                .apply();
                        syncControlsFromState();
                    }
                    refresh();
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void probeKsuStateAsync() {
        new Thread(() -> {
            KsuModuleManager.State st = KsuModuleManager.queryState();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                activePortRro = KsuModuleManager.getActivePortRroHeight(this);
                activeLandRro = KsuModuleManager.getActiveLandRroHeight(this);
                if (st.rootGranted) {
                    ksuModuleInstalled = st.installed;
                    ksuConfiguredPort = st.configuredPort;
                    ksuConfiguredLand = st.configuredLand > 0 ? st.configuredLand : st.configuredPort;
                    boolean effectiveKsu = st.installed;
                    if (!prefs.contains("ksuEnabled") || prefs.getBoolean("ksuEnabled", false) != effectiveKsu) {
                        SharedPreferences.Editor ed = prefs.edit().putBoolean("ksuEnabled", effectiveKsu);
                        if (effectiveKsu) {
                            ed.putBoolean("experimentalLayout", true);
                            Tier def = TIERS[DEFAULT_TIER_INDEX];
                            int syncP = st.configuredPort > 0
                                    ? KsuModuleManager.snapPortHeight(st.configuredPort)
                                    : (activePortRro > 0 ? KsuModuleManager.snapPortHeight(activePortRro) : def.portH);
                            int syncL = st.configuredLand > 0
                                    ? KsuModuleManager.snapLandHeight(st.configuredLand)
                                    : (activeLandRro > 0 ? KsuModuleManager.snapLandHeight(activeLandRro) : def.landH);
                            ed.putInt("height", syncP).putInt("landHeight", syncL);
                        }
                        ed.apply();
                    }
                }
                syncControlsFromState();
                refresh();
            });
        }).start();
    }

    private void syncControlsFromState() {
        suppressEvents = true;
        if (ksuSwitch != null) ksuSwitch.setChecked(isKsuDesired());
        if (layoutSwitch != null) layoutSwitch.setChecked(isLayoutLocked() || prefs.getBoolean("experimentalLayout", false));
        int p = getSelectedPortHeight();
        int l = getSelectedLandHeight();
        int pp = getSelectedPortPad();
        int lp = getSelectedLandPad();
        if (portHSlider != null) portHSlider.setProgress((p - KsuModuleManager.MIN_PORT_HEIGHT) / KsuModuleManager.STEP);
        if (landHSlider != null) landHSlider.setProgress((l - KsuModuleManager.MIN_LAND_HEIGHT) / KsuModuleManager.STEP);
        if (portPadSlider != null) portPadSlider.setProgress(pp);
        if (landPadSlider != null) landPadSlider.setProgress(lp);
        suppressEvents = false;
    }

    private void updateAdvancedVisibility() {
        if (advPanel != null) advPanel.setVisibility(advExpanded ? View.VISIBLE : View.GONE);
        if (advChevron != null) advChevron.setText(advExpanded ? "收起 ▴" : "展开 ▾");
    }

    private void updateVisualState() {
        int portH = getSelectedPortHeight();
        int landH = getSelectedLandHeight();
        int portPad = getSelectedPortPad();
        int landPad = getSelectedLandPad();
        int matchedTier = matchTierIndex(portH, landH, portPad, landPad);
        boolean editing = isEditingEnabled();
        boolean ksuOn = isKsuDesired();

        for (int i = 0; i < TIERS.length; i++) {
            boolean selected = (i == matchedTier);
            LinearLayout tile = tierCards[i];
            if (tile == null) continue;
            tile.setEnabled(editing && !ksuBusy);
            if (selected) {
                tile.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor),
                        roundRect(accentContainer, 18, accent, 1.5f),
                        roundRect(0xffffffff, 18, 0, 0)));
                tierTitles[i].setTextColor(accent);
                tierMetrics[i].setTextColor(accent);
                tierDescs[i].setTextColor(ink);
            } else {
                tile.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor),
                        roundRect(pillBg, 18, cardStroke, 1f),
                        roundRect(0xffffffff, 18, 0, 0)));
                tierTitles[i].setTextColor(ink);
                tierMetrics[i].setTextColor(secondary);
                tierDescs[i].setTextColor(muted);
            }
            if (tierTags[i] != null && TIERS[i].tag != null) {
                tierTags[i].setBackground(roundRect(selected ? accent : cardBg, 999, 0, 0));
                tierTags[i].setTextColor(selected ? onAccent : accent);
            }
        }

        if (tierSummaryHint != null) {
            if (ksuOn) {
                String name = tierDisplayName(portH, landH, portPad, landPad);
                boolean pending = activePortRro != portH || getEffectiveActiveLandRro() != landH;
                boolean needFrameworkScope = !pending && activePortRro > 0 && activePortRro < 140
                        && lastPortraitCutoutTop > activePortRro;
                if (needFrameworkScope) {
                    tierSummaryHint.setTextColor(amberAccent);
                    tierSummaryHint.setText("提示：检测到竖屏挖孔避让仍为 " + lastPortraitCutoutTop
                            + " px，请在 LSPosed 勾选「系统框架」并软重启，避免酷安等应用竖屏顶栏压字。");
                } else {
                    tierSummaryHint.setTextColor(pending ? amberAccent : secondary);
                    tierSummaryHint.setText("当前选择：" + name + "（竖 " + portH + " / 横 " + landH
                            + " px，顶距 " + portPad + " / " + landPad + " px）· 外屏 126 px 不受影响"
                            + (pending ? " · 待软重启生效" : ""));
                }
            } else {
                tierSummaryHint.setTextColor(muted);
                tierSummaryHint.setText("未开启上方 KernelSU 模块时，档位仅作用于系统界面，无法改动绝大多数应用顶部状态栏区域的实际占用空间。");
            }
        }

        if (advCustomBadge != null) {
            advCustomBadge.setVisibility(matchedTier < 0 ? View.VISIBLE : View.GONE);
        }
        if (portHBadge != null) portHBadge.setText(portH + " px");
        if (landHBadge != null) landHBadge.setText(landH + " px");
        if (portPadBadge != null) {
            int maxP = Math.max(0, Math.max(portH, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
            int effP = Math.min(maxP, portPad);
            portPadBadge.setText(effP + " px");
        }
        if (landPadBadge != null) {
            int maxL = Math.max(0, Math.max(landH, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
            int effL = Math.min(maxL, landPad);
            landPadBadge.setText(effL + " px");
        }

        float alpha = editing ? 1f : 0.42f;
        if (tierSection != null) tierSection.setAlpha(alpha);
        if (advToggleRow != null) {
            advToggleRow.setEnabled(editing);
            advToggleRow.setAlpha(alpha);
        }
        if (advPanel != null) advPanel.setAlpha(alpha);
        if (portHSlider != null) portHSlider.setEnabled(editing && !ksuBusy);
        if (landHSlider != null) landHSlider.setEnabled(editing && !ksuBusy);
        if (portPadSlider != null) portPadSlider.setEnabled(editing);
        if (landPadSlider != null) landPadSlider.setEnabled(editing);
    }

    private void save(SharedPreferences.Editor edit) {
        edit.putInt("revision", prefs.getInt("revision", 0) + 1).apply();
        refresh();
    }

    private void refresh() {
        long loaded = prefs.getLong("loaded", 0);
        boolean enabled = prefs.getBoolean("enabled", true);
        boolean pendingSysUi = prefs.getInt("version", -1) != prefs.getInt("revision", 0);
        boolean pendingSoftReboot = needsSoftRebootForKsu();
        boolean ksuOn = isKsuDesired();
        boolean locked = isLayoutLocked();

        int targetPort = getSelectedPortHeight();
        int targetLand = getSelectedLandHeight();
        int targetPortPad = getSelectedPortPad();
        int targetLandPad = getSelectedLandPad();
        int effActiveLand = getEffectiveActiveLandRro();
        String selectedLabel = tierDisplayName(targetPort, targetLand, targetPortPad, targetLandPad);

        if (chipRro != null) {
            if (activePortRro > 0) {
                chipRro.setText("全局 竖" + activePortRro + "/横" + effActiveLand);
                chipRro.setTextColor(accent);
            } else {
                chipRro.setText("全局原厂 140 px");
                chipRro.setTextColor(secondary);
            }
        }

        if (ksuBusy) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText("正在同步 KernelSU 模块…");
            heroSub.setText("正在写入竖屏 / 横屏双静态 RRO 与模块配置，请稍候");
            heroActionBtn.setVisibility(View.GONE);
        } else if (!enabled) {
            hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
            heroTitle.setTextColor(ink);
            heroTitle.setText("已暂停");
            heroSub.setText("模块总开关已关闭，点击重启系统界面后生效");
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText("重启系统界面生效");
            heroActionBtn.setBackground(roundRect(pillBg, 999, 0, 0));
            heroActionBtn.setTextColor(ink);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else if (pendingSoftReboot) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText("待软重启 · 已切换至" + selectedLabel);
            String curText = activePortRro > 0 ? ("竖" + activePortRro + "/横" + effActiveLand + " px") : "原厂 140 px";
            String tgtText = ksuOn ? ("竖" + targetPort + "/横" + targetLand + " px") : "原厂 140 px";
            heroSub.setText("当前系统生效 " + curText + " → 目标 " + tgtText + "，软重启后全局同步对齐");
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText("立即软重启生效");
            heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            heroActionBtn.setOnClickListener(v -> confirmRestart(true));
        } else if (loaded == 0) {
            hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
            heroTitle.setTextColor(ink);
            heroTitle.setText("等待系统界面读取");
            heroSub.setText("请在 LSPosed 勾选「系统界面」，再点击重启系统界面");
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText("重启系统界面");
            heroActionBtn.setBackground(roundRect(accent, 999, 0, 0));
            heroActionBtn.setTextColor(onAccent);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else if (pendingSysUi) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText("待应用 · 顶距或导航设置已修改");
            heroSub.setText("上次读取 " + new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(loaded))
                    + "，请重启系统界面（避免短时间反复连点触发安全模式）");
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText("重启系统界面生效");
            heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else {
            hero.setBackground(roundRect(accentContainer, 24, accentStroke, 1));
            heroTitle.setTextColor(accent);
            if (activePortRro > 0) {
                heroTitle.setText("已生效 · " + selectedLabel + "（竖 " + activePortRro + " / 横 " + effActiveLand + " px）");
            } else {
                heroTitle.setText("已生效 · 配置已同步");
            }
            heroSub.setText("系统界面上次读取 "
                    + new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date(loaded)));
            heroActionBtn.setVisibility(View.GONE);
        }

        if (ksuSwitch != null) ksuSwitch.setEnabled(!ksuBusy);
        if (ksuDesc != null) {
            if (ksuBusy) {
                ksuDesc.setText("正在通过 Root 部署并同步 KernelSU 双静态 RRO 模块…");
            } else if (ksuOn) {
                ksuDesc.setText("已托管 KernelSU 双静态 RRO（仅覆盖内屏 sw550dp，不动外屏 126 px 与挖孔），已自动锁定下方布局开关。");
            } else {
                ksuDesc.setText("未开启此模块时，仅能调整系统状态栏显示与顶距，无法改动绝大多数应用顶部状态栏区域的实际占用空间（仍保留原厂 140 px）。");
            }
        }

        if (layoutSwitch != null && layoutRow != null && layoutLockBadge != null && layoutDesc != null) {
            suppressEvents = true;
            if (locked) {
                layoutSwitch.setChecked(true);
                layoutSwitch.setEnabled(false);
                layoutSwitch.setAlpha(0.55f);
                layoutRow.setClickable(false);
                layoutLockBadge.setVisibility(View.VISIBLE);
                layoutDesc.setText("静态 RRO 生效期间必须保持开启，用于同步竖/横屏 Insets、控制图标顶距并对齐超级岛。");
            } else {
                layoutSwitch.setEnabled(enabled);
                layoutSwitch.setAlpha(enabled ? 1f : 0.45f);
                layoutRow.setClickable(enabled);
                layoutLockBadge.setVisibility(View.GONE);
                layoutDesc.setText("未开启上方 KernelSU 模块时仅对系统界面生效，无法改变应用顶部状态栏区域的实际占用空间。");
            }
            suppressEvents = false;
        }

        updateVisualState();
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
        int menuWidth = dp(228);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(roundRect(popupBg, 22, popupStroke, 1));
        menu.setClipToOutline(true);
        menu.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        menu.setElevation(dp(18));
        menu.setPadding(0, dp(8), 0, dp(8));

        menu.addView(makePopupItem("重启系统界面", "顶距 / 旋转建议 · 约 2 秒生效", ink, accent, () -> {
            if (powerPopup != null) powerPopup.dismiss();
            confirmRestart(false);
        }), -1, -2);

        View sep = new View(this);
        sep.setBackgroundColor(divider);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.75f)));
        slp.leftMargin = dp(18);
        slp.rightMargin = dp(18);
        menu.addView(sep, slp);

        menu.addView(makePopupItem("软重启 Android", "切换高度档位后全局生效", dangerInk, secondary, () -> {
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
        menu.animate().scaleX(1f).scaleY(1f).alpha(1f)
                .setDuration(150).setInterpolator(new DecelerateInterpolator()).start();
    }

    private void addActionRow(LinearLayout parent, String title, String subtitle, TextView rightBadge, Runnable onClick) {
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
        texts.addView(text(title, 15.5f, ink, true));
        TextView d = text(subtitle, 12.5f, secondary, false);
        d.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(2);
        texts.addView(d, dlp);
        if ("检查更新".equals(title)) updateSub = d;

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.rightMargin = dp(12);
        row.addView(texts, textLp);
        row.addView(rightBadge, new LinearLayout.LayoutParams(-2, -2));
        row.setOnClickListener(v -> onClick.run());
        parent.addView(row, -1, -2);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable ignored) {
            Toast.makeText(this, "无法打开浏览器", Toast.LENGTH_SHORT).show();
        }
    }

    private void triggerUpdateCheck() {
        if (checkingUpdate) return;
        checkingUpdate = true;
        if (updateBadge != null) {
            updateBadge.setText("检测中…");
            updateBadge.setBackground(roundRect(amberContainer, 999, 0, 0));
            updateBadge.setTextColor(amberAccent);
        }
        new Thread(() -> {
            UpdateChecker.CheckResult res = UpdateChecker.check(this);
            runOnUiThread(() -> {
                checkingUpdate = false;
                if (isFinishing() || isDestroyed()) return;
                if (updateBadge != null) {
                    if (res.ok && res.hasUpdate) {
                        updateBadge.setText("有新版本 v" + res.latestVersion);
                        updateBadge.setBackground(roundRect(amberContainer, 999, 0, 0));
                        updateBadge.setTextColor(amberAccent);
                    } else if (res.ok) {
                        updateBadge.setText("已是最新");
                        updateBadge.setBackground(roundRect(accentContainer, 999, 0, 0));
                        updateBadge.setTextColor(accent);
                    } else {
                        updateBadge.setText("重试");
                        updateBadge.setBackground(roundRect(pillBg, 999, 0, 0));
                        updateBadge.setTextColor(ink);
                    }
                }
                if (updateSub != null && res.ok) {
                    updateSub.setText("当前 v" + res.currentVersion + " · 命中线路：" + res.sourceName);
                }
                showUpdateDialog(res);
            });
        }).start();
    }

    private void showUpdateDialog(UpdateChecker.CheckResult res) {
        if (confirmDialog != null && confirmDialog.isShowing()) confirmDialog.dismiss();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(24), dp(22), dp(24), dp(20));

        String title;
        String msg;
        if (!res.ok) {
            title = "检查更新失败";
            msg = "大陆 CDN 与 GitHub 均暂时不可达（" + res.error + "）。你可以直接用浏览器访问项目 Releases 页面。";
        } else if (res.hasUpdate) {
            title = "发现新版本 v" + res.latestVersion;
            msg = "当前版本：v" + res.currentVersion + "\n更新线路：" + res.sourceName
                    + (res.notes.isEmpty() ? "" : ("\n\n更新内容：\n" + res.notes));
        } else {
            title = "已是最新版本";
            msg = "当前版本 v" + res.currentVersion + " 已是最新。\n更新线路：" + res.sourceName;
        }

        box.addView(text(title, 18f, res.ok && res.hasUpdate ? accent : ink, true));
        TextView body = text(msg, 13.5f, secondary, false);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(10);
        box.addView(body, blp);

        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, -2);
        barLp.topMargin = dp(20);

        if (res.ok && res.hasUpdate) {
            TextView ghBtn = text("GitHub 原链", 14f, ink, true);
            ghBtn.setGravity(Gravity.CENTER);
            ghBtn.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(rippleColor),
                    roundRect(pillBg, 999, 0, 0),
                    roundRect(0xffffffff, 999, 0, 0)));
            ghBtn.setClickable(true);
            ghBtn.setFocusable(true);
            ghBtn.setOnClickListener(v -> {
                dialog.dismiss();
                openUrl(res.apkUrl);
            });

            TextView mirrorBtn = text("大陆镜像下载", 14f, onAccent, true);
            mirrorBtn.setGravity(Gravity.CENTER);
            mirrorBtn.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(0x33ffffff),
                    roundRect(accent, 999, 0, 0),
                    roundRect(0xffffffff, 999, 0, 0)));
            mirrorBtn.setClickable(true);
            mirrorBtn.setFocusable(true);
            mirrorBtn.setOnClickListener(v -> {
                dialog.dismiss();
                openUrl(res.mirrorUrl != null && !res.mirrorUrl.isEmpty() ? res.mirrorUrl : res.apkUrl);
            });

            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp1.rightMargin = dp(10);
            btnBar.addView(ghBtn, lp1);
            btnBar.addView(mirrorBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));
        } else {
            TextView repoBtn = text("打开 GitHub", 14f, ink, true);
            repoBtn.setGravity(Gravity.CENTER);
            repoBtn.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(rippleColor),
                    roundRect(pillBg, 999, 0, 0),
                    roundRect(0xffffffff, 999, 0, 0)));
            repoBtn.setClickable(true);
            repoBtn.setFocusable(true);
            repoBtn.setOnClickListener(v -> {
                dialog.dismiss();
                openUrl(res.ok ? UpdateChecker.REPO_URL : UpdateChecker.RELEASES_URL);
            });

            TextView closeBtn = text("知道了", 14f, onAccent, true);
            closeBtn.setGravity(Gravity.CENTER);
            closeBtn.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(0x33ffffff),
                    roundRect(accent, 999, 0, 0),
                    roundRect(0xffffffff, 999, 0, 0)));
            closeBtn.setClickable(true);
            closeBtn.setFocusable(true);
            closeBtn.setOnClickListener(v -> dialog.dismiss());

            LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, dp(44), 1f);
            lp1.rightMargin = dp(10);
            btnBar.addView(repoBtn, lp1);
            btnBar.addView(closeBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));
        }
        box.addView(btnBar, barLp);

        dialog.setContentView(box);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(356), getResources().getDisplayMetrics().widthPixels - dp(40));
            win.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.45f);
        }
        confirmDialog = dialog;
        dialog.show();
    }

    private void confirmRestart(boolean framework) {
        if (confirmDialog != null && confirmDialog.isShowing()) confirmDialog.dismiss();
        String title = framework ? "软重启 Android" : "重启系统界面";
        String msg = framework
                ? "将通过 Root 重启 Android 运行环境（zygote），使全局状态栏高度档位与系统界面同步生效。运行中的应用将被关闭，请先保存工作。"
                : "将通过 Root 重新加载系统界面，状态栏和导航栏会短暂消失约 2 秒。请勿在短时间内连续多次点击，以免触发 LSPosed 安全模式。";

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

    @Override protected void onResume() {
        super.onResume();
        activePortRro = KsuModuleManager.getActivePortRroHeight(this);
        activeLandRro = KsuModuleManager.getActiveLandRroHeight(this);
        refresh();
        probeKsuStateAsync();
    }

    @Override protected void onDestroy() {
        if (powerPopup != null && powerPopup.isShowing()) powerPopup.dismiss();
        if (confirmDialog != null && confirmDialog.isShowing()) confirmDialog.dismiss();
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        initPalette();
        prefs = ConfigProvider.settings(this);
        activePortRro = KsuModuleManager.getActivePortRroHeight(this);
        activeLandRro = KsuModuleManager.getActiveLandRroHeight(this);
        if (activePortRro > 0 && !prefs.contains("ksuEnabled")) {
            Tier def = TIERS[DEFAULT_TIER_INDEX];
            int initPort = KsuModuleManager.snapPortHeight(activePortRro);
            int initLand = activeLandRro > 0 ? KsuModuleManager.snapLandHeight(activeLandRro) : def.landH;
            prefs.edit()
                    .putBoolean("ksuEnabled", true)
                    .putBoolean("experimentalLayout", true)
                    .putInt("height", initPort)
                    .putInt("landHeight", initLand)
                    .apply();
        }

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

        // Top Header Bar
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

        TextView verBadge = chip("v" + UpdateChecker.getCurrentVersionName(this), accentContainer, accent);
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
        heroSub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-1, -2);
        hslp.topMargin = dp(4);
        hero.addView(heroTitle);
        hero.addView(heroSub, hslp);

        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipsRow1 = new LinearLayout(this);
        chipsRow1.setOrientation(LinearLayout.HORIZONTAL);
        chipsRow1.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp1 = new LinearLayout.LayoutParams(-1, -2);
        clp1.topMargin = dp(12);
        chipTop = chip("状态栏 -- px", cardBg, ink);
        chipBottom = chip("底占位 -- px", cardBg, ink);
        chipRro = chip("全局 --", cardBg, accent);
        chipScreen = chip("检测中", cardBg, accent);

        chipsRow1.addView(chipTop, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.leftMargin = dp(6);
        chipsRow1.addView(chipBottom, gap);
        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(-2, -2);
        gap2.leftMargin = dp(6);
        chipsRow1.addView(chipRro, gap2);
        LinearLayout.LayoutParams gap3 = new LinearLayout.LayoutParams(-2, -2);
        gap3.leftMargin = dp(6);
        chipsRow1.addView(chipScreen, gap3);
        chipsScroll.addView(chipsRow1, new LinearLayout.LayoutParams(-2, -2));
        hero.addView(chipsScroll, clp1);

        heroActionBtn = text("", 13.5f, onAccent, true);
        heroActionBtn.setGravity(Gravity.CENTER);
        heroActionBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        heroActionBtn.setClickable(true);
        heroActionBtn.setFocusable(true);
        heroActionBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(-1, -2);
        alp.topMargin = dp(12);
        hero.addView(heroActionBtn, alp);

        // Card 1: Rotation Suggestion & Gesture Navigation (Top)
        LinearLayout navCard = card("旋转建议与手势导航");
        addToggleRow(navCard, "启用 FoldNav", "模块总开关，修改后重启系统界面生效", "enabled", true);
        navCard.addView(makeDivider());
        addRotationSegmented(navCard);
        navCard.addView(makeDivider());
        addToggleRow(navCard, "隐藏手势横条", "保留旋转建议必需：请保持系统自带「隐藏手势提示线」关闭", "hide", true);
        navCard.addView(makeDivider());
        addToggleRow(navCard, "移除底部导航栏占位", "消除底部空白，保留手势触发区与旋转建议链路", "clear", true);

        // Card 2: Inner Screen Status Bar Tiers & Global Height (Below)
        LinearLayout topCard = card("内屏状态栏收窄");
        addKsuModuleRow(topCard);
        topCard.addView(makeDivider());
        addInterlockedLayoutRow(topCard);
        topCard.addView(makeDivider());
        addTierSelectorSection(topCard);
        topCard.addView(makeDivider());
        addAdvancedDrawer(topCard);

        // Card 3: About & Updates
        LinearLayout aboutCard = card("关于与更新");
        updateBadge = chip("立即检查", pillBg, ink);
        addActionRow(aboutCard, "检查更新",
                "当前 v" + UpdateChecker.getCurrentVersionName(this) + " · 优先走大陆直连 CDN（手动检测，零后台耗电）",
                updateBadge, this::triggerUpdateCheck);
        aboutCard.addView(makeDivider());
        addActionRow(aboutCard, "GitHub 项目主页",
                "github.com/Lcmagi/FoldNav · GPL-3.0 开源",
                chip("打开", pillBg, secondary), () -> openUrl(UpdateChecker.REPO_URL));

        TextView footer = text("LSPosed 勾选「系统界面」与「系统框架」· 全局双 RRO 已内置由本应用统一管理", 12, muted, false);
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
            int cutoutTop = insets.getInsets(WindowInsets.Type.displayCutout()).top;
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
            boolean isLand = dm.widthPixels > dm.heightPixels;
            if (isInner && !isLand && cutoutTop > 0 && lastPortraitCutoutTop != cutoutTop) {
                lastPortraitCutoutTop = cutoutTop;
                updateVisualState();
            }
            chipScreen.setText(isInner ? (isLand ? "内屏 横屏" : "内屏 竖屏") : "外屏");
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
        syncControlsFromState();
        refresh();
    }
}
