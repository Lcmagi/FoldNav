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
        final String nameZh, nameEn;
        final String tagZh, tagEn;
        final String descZh, descEn;
        final int portH, landH, portPad, landPad;

        Tier(String nameZh, String nameEn, String tagZh, String tagEn,
             String descZh, String descEn, int portH, int landH, int portPad, int landPad) {
            this.nameZh = nameZh;
            this.nameEn = nameEn;
            this.tagZh = tagZh;
            this.tagEn = tagEn;
            this.descZh = descZh;
            this.descEn = descEn;
            this.portH = portH;
            this.landH = landH;
            this.portPad = portPad;
            this.landPad = landPad;
        }
    }

    // Calibrated linked portrait/landscape tiers for Xiaomi 18 Fold (41px icon strip, r=142px corners).
    private static final Tier[] TIERS = {
            new Tier("舒适", "Comfort", null, null, "观感舒展 · 跨向零重叠", "Airy spacing · Zero overlap", 110, 92, 42, 34),
            new Tier("紧凑", "Compact", "推荐", "Rec", "呼吸感与空间最平衡", "Best space & balance", 96, 76, 28, 24),
            new Tier("超紧凑", "Tight", null, null, "更高屏占比 · 紧贴内容", "More content · Tight fit", 88, 66, 24, 16),
            new Tier("极致", "Extreme", null, null, "极限压缩 · 偶需切向重开", "Maximum space · Minimal gap", 80, 56, 18, 10)
    };
    private static final int DEFAULT_TIER_INDEX = 1; // Compact (96 / 76)
    private static final int[] OUTER_PRESETS = {88, 76, 64};

    private boolean dark;
    private boolean enMode;
    private int themeMode; // 0=system, 1=light, 2=dark
    private int langMode;  // 0=system, 1=zh, 2=en
    private int canvas, cardBg, cardStroke, pillBg, accent, accentContainer, accentStroke;
    private int amberAccent, amberContainer, amberStroke, dangerInk, popupBg, popupStroke;
    private int ink, onAccent, secondary, muted, divider, rippleColor, switchOffTrack, thumbColor;

    private SharedPreferences prefs;
    private ScrollView scroll;
    private LinearLayout page, hero;
    private TextView heroTitle, heroSub, heroActionBtn;
    private TextView chipTop, chipBottom, chipRro, chipScreen;
    private TextView rotationHint, ksuDesc, layoutDesc, layoutLockBadge;

    private LinearLayout ksuRow, layoutRow, tierSection, outerSection, outerPresetRow, advToggleRow, advPanel;
    private LinearLayout rotationSection, rotationScopeTrack, hideRow, clearRow, topCardBox;
    private Switch masterSwitch, rotationSwitch, hideSwitch, clearSwitch, ksuSwitch, layoutSwitch, outerSwitch;
    private TextView tierSummaryHint, outerDesc, advToggleLabel, advCustomBadge, advChevron;

    private final LinearLayout[] tierCards = new LinearLayout[TIERS.length];
    private final TextView[] tierTitles = new TextView[TIERS.length];
    private final TextView[] tierTags = new TextView[TIERS.length];
    private final TextView[] tierMetrics = new TextView[TIERS.length];
    private final TextView[] tierDescs = new TextView[TIERS.length];
    private final TextView[] outerPresetViews = new TextView[OUTER_PRESETS.length];

    private TextView portHBadge, landHBadge, portPadBadge, landPadBadge;
    private SeekBar portHSlider, landHSlider, portPadSlider, landPadSlider;

    private final TextView[] scopeViews = new TextView[2];
    private final int[] scopeModes = {1, 2};
    private ImageButton settingsBtn, powerBtn;
    private PopupWindow powerPopup;
    private Dialog activeDialog;
    private TextView settingsUpdateBadge, settingsUpdateSub;
    private boolean checkingUpdate;

    private int activePortRro = -1;
    private int activeLandRro = -1;
    private int activeOuterRro = -1;
    private int lastPortraitCutoutTop = -1;
    private int lastOuterCutoutTop = -1;
    private int ksuConfiguredPort = -1;
    private int ksuConfiguredLand = -1;
    private boolean ksuConfiguredOuterEnabled;
    private int ksuConfiguredOuter = -1;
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
                        activeOuterRro = KsuModuleManager.getActiveOuterRroHeight(this);
                        refresh();
                        if (scroll != null) scroll.requestApplyInsets();
                    });
                }
            };

    private String tr(String zh, String en) {
        return enMode ? en : zh;
    }

    private void initAppearanceAndPalette() {
        themeMode = prefs.getInt("themeMode", 0);
        if (themeMode == 1) {
            dark = false;
        } else if (themeMode == 2) {
            dark = true;
        } else {
            dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
        }

        langMode = prefs.getInt("langMode", 0);
        if (langMode == 1) {
            enMode = false;
        } else if (langMode == 2) {
            enMode = true;
        } else {
            enMode = !Locale.getDefault().getLanguage().startsWith("zh");
        }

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

    private ImageButton headerIconButton(int drawableRes, String desc, View.OnClickListener onClick) {
        ImageButton btn = new ImageButton(this);
        btn.setImageResource(drawableRes);
        btn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        btn.setColorFilter(ink);
        btn.setContentDescription(desc);
        btn.setPadding(dp(11), dp(11), dp(11), dp(11));
        btn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(cardBg, 999, cardStroke, 1),
                roundRect(0xffffffff, 999, 0, 0)));
        btn.setOnClickListener(onClick);
        return btn;
    }

    private void showFeatureConfirmDialog(String title, String message, String confirmText,
                                          boolean danger, Runnable onConfirm, Runnable onCancel) {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setCancelable(true);
        final boolean[] handled = {false};

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(24), dp(22), dp(24), dp(20));

        box.addView(text(title, 18f, danger ? dangerInk : ink, true));
        TextView body = text(message, 13.5f, secondary, false);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-1, -2);
        blp.topMargin = dp(10);
        box.addView(body, blp);

        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, -2);
        barLp.topMargin = dp(20);

        TextView cancelBtn = text(tr("取消", "Cancel"), 14.5f, ink, true);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(pillBg, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        cancelBtn.setClickable(true);
        cancelBtn.setFocusable(true);
        cancelBtn.setOnClickListener(v -> {
            handled[0] = true;
            dialog.dismiss();
            if (onCancel != null) onCancel.run();
        });

        TextView okBtn = text(confirmText, 14.5f, danger ? 0xffffffff : onAccent, true);
        okBtn.setGravity(Gravity.CENTER);
        okBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x33ffffff),
                roundRect(danger ? dangerInk : accent, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        okBtn.setClickable(true);
        okBtn.setFocusable(true);
        okBtn.setOnClickListener(v -> {
            handled[0] = true;
            dialog.dismiss();
            if (onConfirm != null) onConfirm.run();
        });

        LinearLayout.LayoutParams cancelLp = new LinearLayout.LayoutParams(0, dp(44), 1f);
        cancelLp.rightMargin = dp(10);
        btnBar.addView(cancelBtn, cancelLp);
        btnBar.addView(okBtn, new LinearLayout.LayoutParams(0, dp(44), 1f));
        box.addView(btnBar, barLp);

        dialog.setOnCancelListener(d -> {
            if (!handled[0] && onCancel != null) onCancel.run();
        });
        dialog.setContentView(box);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(356), getResources().getDisplayMetrics().widthPixels - dp(40));
            win.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.45f);
        }
        activeDialog = dialog;
        dialog.show();
    }

    private void addMasterToggleRow(LinearLayout parent) {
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
        TextView t = text(tr("启用 FoldNav", "Enable FoldNav"), 15.5f, ink, true);
        TextView d = text(tr("模块总开关，关闭将一并停用全部功能（含 KernelSU 高度模块）",
                "Master switch; turning off disables all features including KernelSU RRO"), 12.5f, secondary, false);
        d.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(2);
        texts.addView(t);
        texts.addView(d, dlp);

        masterSwitch = modernSwitch(isMasterEnabled());
        masterSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (checked) {
                if (!prefs.getBoolean("hint_master_shown", false)) {
                    showFeatureConfirmDialog(
                            tr("开启 FoldNav", "Enable FoldNav"),
                            tr("1. 请先在 LSPosed 中勾选「系统界面（com.android.systemui）」与「系统框架（android）」；\n"
                               + "2. 所有子功能默认关闭，请按需逐项开启；\n"
                               + "3. 以后关闭此总开关会自动停用全部功能并卸载 KernelSU 全局高度模块，卸载本应用前建议先关闭总开关。",
                               "1. Enable SystemUI and System Framework (android) in LSPosed.\n"
                               + "2. All features default to OFF; enable only what you need.\n"
                               + "3. Turning off this master switch also uninstalls the KernelSU RRO module cleanly."),
                            tr("知道了，开启", "Enable"), false,
                            () -> {
                                save(prefs.edit().putBoolean("hint_master_shown", true).putBoolean("enabled", true));
                                syncControlsFromState();
                                scroll.requestApplyInsets();
                            },
                            () -> {
                                suppressEvents = true;
                                masterSwitch.setChecked(false);
                                suppressEvents = false;
                            });
                } else {
                    save(prefs.edit().putBoolean("enabled", true));
                    syncControlsFromState();
                    scroll.requestApplyInsets();
                }
            } else {
                boolean hasKsu = isKsuDesired() || ksuModuleInstalled
                        || activePortRro > 0 || activeLandRro > 0 || activeOuterRro > 0;
                if (hasKsu) {
                    showFeatureConfirmDialog(
                            tr("关闭 FoldNav 全部功能", "Disable All FoldNav Features"),
                            tr("关闭总开关将同时卸载已部署的 KernelSU 全局状态栏高度模块，并停用旋转建议、手势导航与状态栏布局调整。\n\n软重启 Android 后将完全恢复系统原厂状态。",
                               "Turning off the master switch will also uninstall the KernelSU global status bar RRO module and disable all hooks.\n\nSoft reboot Android to fully restore stock."),
                            tr("确认全部关闭", "Disable All"), true,
                            () -> disableAllAndUninstallKsu(),
                            () -> {
                                suppressEvents = true;
                                masterSwitch.setChecked(true);
                                suppressEvents = false;
                            });
                } else {
                    save(prefs.edit().putBoolean("enabled", false));
                    syncControlsFromState();
                    scroll.requestApplyInsets();
                }
            }
        });
        row.setOnClickListener(v -> {
            if (!ksuBusy) masterSwitch.toggle();
        });

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.rightMargin = dp(14);
        row.addView(texts, textLp);
        row.addView(masterSwitch, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(row, -1, -2);
    }

    private LinearLayout addChildToggleRow(LinearLayout parent, String title, String desc, String key, boolean isHide) {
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

        Switch toggle = modernSwitch(prefs.getBoolean(key, false));
        toggle.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (!isMasterEnabled()) {
                suppressEvents = true;
                toggle.setChecked(false);
                suppressEvents = false;
                return;
            }
            save(prefs.edit().putBoolean(key, checked));
        });
        row.setOnClickListener(v -> {
            if (isMasterEnabled() && toggle.isEnabled()) toggle.toggle();
        });
        if (isHide) hideSwitch = toggle; else clearSwitch = toggle;

        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(0, -2, 1f);
        textLp.rightMargin = dp(14);
        row.addView(texts, textLp);
        row.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(row, -1, -2);
        return row;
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
        TextView t = text(tr("全局状态栏高度模块（KernelSU RRO）", "Global Status Bar Module (KernelSU RRO)"), 15.5f, ink, true);
        ksuDesc = text("", 12.5f, secondary, false);
        ksuDesc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(3);
        texts.addView(t);
        texts.addView(ksuDesc, dlp);

        boolean initialKsu = isKsuDesired();
        ksuSwitch = modernSwitch(initialKsu);
        ksuSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (!isMasterEnabled()) {
                suppressEvents = true;
                ksuSwitch.setChecked(false);
                suppressEvents = false;
                return;
            }
            if (checked && !prefs.getBoolean("hint_ksu_shown", false)) {
                showFeatureConfirmDialog(
                        tr("启用全局状态栏高度模块", "Enable Global Status Bar RRO"),
                        tr("1. 将通过 Root 部署内置 KernelSU 静态 RRO 模块，需软重启 Android 后对所有应用生效；\n"
                           + "2. 不修改实体系统分区，临时 Root 硬重启后自动无残留恢复原厂；\n"
                           + "3. 卸载 FoldNav 前请先关闭总开关或本开关以清理模块。",
                           "1. Deploys bundled KernelSU static RROs via Root; soft reboot Android to apply globally.\n"
                           + "2. Never writes system partitions; temporary root hard reboot cleanly restores stock.\n"
                           + "3. Turn off the master switch or this toggle before uninstalling FoldNav."),
                        tr("知道了，部署", "Deploy"), false,
                        () -> {
                            prefs.edit().putBoolean("hint_ksu_shown", true).apply();
                            applyKsuAsync(true, getSelectedPortHeight(), getSelectedLandHeight(),
                                    getSelectedOuterEnabled(), getSelectedOuterHeight(), true, false);
                        },
                        () -> {
                            suppressEvents = true;
                            ksuSwitch.setChecked(false);
                            suppressEvents = false;
                        });
                return;
            }
            applyKsuAsync(checked, getSelectedPortHeight(), getSelectedLandHeight(),
                    getSelectedOuterEnabled(), getSelectedOuterHeight(), true, false);
        });
        ksuRow.setOnClickListener(v -> {
            if (!ksuBusy && isMasterEnabled() && ksuSwitch.isEnabled()) ksuSwitch.toggle();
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
        TextView t = text(tr("调整内屏四向布局", "Adjust Inner 4-Way Layout"), 15.5f, ink, true);
        layoutLockBadge = chip(tr("已由 KSU 模块锁定", "Locked by KSU"), accentContainer, accent);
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

        TextView heading = text(tr("横竖屏联动档位", "Linked Portrait & Landscape Presets"), 15f, ink, true);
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
                TextView nameView = text(tr(tier.nameZh, tier.nameEn), 15.5f, ink, true);
                topRow.addView(nameView, new LinearLayout.LayoutParams(0, -2, 1f));

                String tagStr = tier.tagZh != null ? tr(tier.tagZh, tier.tagEn) : "";
                TextView tagView = chip(tagStr, accentContainer, accent);
                tagView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                tagView.setPadding(dp(7), dp(2.5f), dp(7), dp(2.5f));
                tagView.setVisibility(tier.tagZh != null ? View.VISIBLE : View.GONE);
                topRow.addView(tagView, new LinearLayout.LayoutParams(-2, -2));

                String metric = enMode
                        ? ("P " + tier.portH + " · L " + tier.landH + " px")
                        : ("竖 " + tier.portH + " · 横 " + tier.landH + " px");
                TextView metricView = text(metric, 12.5f, accent, true);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
                mlp.topMargin = dp(5);

                TextView descView = text(tr(tier.descZh, tier.descEn), 11.5f, secondary, false);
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

    private void addOuterScreenSection(LinearLayout parent) {
        outerSection = new LinearLayout(this);
        outerSection.setOrientation(LinearLayout.VERTICAL);
        outerSection.setPadding(dp(20), dp(14), dp(18), dp(14));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setClickable(true);
        topRow.setFocusable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout titleLine = new LinearLayout(this);
        titleLine.setOrientation(LinearLayout.HORIZONTAL);
        titleLine.setGravity(Gravity.CENTER_VERTICAL);
        titleLine.addView(text(tr("外屏状态栏收窄", "Cover Screen Compact"), 15f, ink, true));
        TextView expBadge = chip(tr("实验", "Beta"), accentContainer, accent);
        expBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        expBadge.setPadding(dp(7), dp(2), dp(7), dp(2));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(-2, -2);
        elp.leftMargin = dp(8);
        titleLine.addView(expBadge, elp);

        outerDesc = text("", 12.5f, secondary, false);
        outerDesc.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(3);
        texts.addView(titleLine);
        texts.addView(outerDesc, dlp);

        outerSwitch = modernSwitch(getSelectedOuterEnabled());
        outerSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (!isMasterEnabled() || !isKsuDesired()) {
                suppressEvents = true;
                outerSwitch.setChecked(false);
                suppressEvents = false;
                return;
            }
            if (checked && !prefs.getBoolean("hint_outer_shown", false)) {
                showFeatureConfirmDialog(
                        tr("启用外屏借位收窄（实验）", "Enable Cover Borrow Mode (Beta)"),
                        tr("采用借位模式收回外屏应用额头留白（默认 76 px，收回 50 px），同时保持状态栏文字与居中挖孔、超级岛齐平。\n\n极少数顶栏极窄的应用可能贴近挖孔下沿，随时可切回「88 px 稳妥」或关闭并软重启还原。",
                           "Uses borrow mode to reclaim cover-screen app forehead space (76 px default, -50 px) while keeping status text & Super Island aligned to the center camera.\n\nYou can switch to 88 px Safe or disable anytime."),
                        tr("知道了，开启", "Enable"), false,
                        () -> {
                            int outerH = getSelectedOuterHeight();
                            save(prefs.edit().putBoolean("hint_outer_shown", true).putBoolean("outerEnabled", true));
                            applyKsuAsync(true, getSelectedPortHeight(), getSelectedLandHeight(),
                                    true, outerH, false, true,
                                    getSelectedPortHeight(), getSelectedLandHeight(),
                                    getSelectedPortPad(), getSelectedLandPad(), false, outerH);
                        },
                        () -> {
                            suppressEvents = true;
                            outerSwitch.setChecked(false);
                            suppressEvents = false;
                        });
                return;
            }
            boolean prevOuterEn = !checked;
            int outerH = getSelectedOuterHeight();
            save(prefs.edit().putBoolean("outerEnabled", checked));
            applyKsuAsync(true, getSelectedPortHeight(), getSelectedLandHeight(),
                    checked, outerH, false, true,
                    getSelectedPortHeight(), getSelectedLandHeight(),
                    getSelectedPortPad(), getSelectedLandPad(), prevOuterEn, outerH);
        });
        topRow.setOnClickListener(v -> {
            if (!ksuBusy && outerSwitch.isEnabled()) outerSwitch.toggle();
        });

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.rightMargin = dp(14);
        topRow.addView(texts, tlp);
        topRow.addView(outerSwitch, new LinearLayout.LayoutParams(-2, -2));
        outerSection.addView(topRow, -1, -2);

        outerPresetRow = new LinearLayout(this);
        outerPresetRow.setOrientation(LinearLayout.HORIZONTAL);
        outerPresetRow.setBackground(roundRect(pillBg, 14, 0, 0));
        outerPresetRow.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-1, -2);
        plp.topMargin = dp(10);
        plp.rightMargin = dp(2);

        String[] outerLabels = enMode
                ? new String[]{"88 px Safe", "76 px Rec", "64 px Max"}
                : new String[]{"88 px 稳妥", "76 px 推荐", "64 px 极致"};
        for (int i = 0; i < OUTER_PRESETS.length; i++) {
            final int h = OUTER_PRESETS[i];
            TextView seg = text(outerLabels[i], 13f, secondary, true);
            seg.setGravity(Gravity.CENTER);
            seg.setMinHeight(dp(34));
            seg.setClickable(true);
            seg.setFocusable(true);
            seg.setOnClickListener(v -> selectOuterHeight(h));
            outerPresetViews[i] = seg;
            outerPresetRow.addView(seg, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        outerSection.addView(outerPresetRow, plp);
        parent.addView(outerSection, -1, -2);
    }

    private void selectOuterHeight(int targetOuter) {
        if (ksuBusy || !isKsuDesired() || !getSelectedOuterEnabled()) return;
        int prevOuter = getSelectedOuterHeight();
        if (prevOuter == targetOuter && ksuConfiguredOuterEnabled && ksuConfiguredOuter == targetOuter) return;
        save(prefs.edit().putInt("outerHeight", targetOuter));
        applyKsuAsync(true, getSelectedPortHeight(), getSelectedLandHeight(),
                true, targetOuter, false, false,
                getSelectedPortHeight(), getSelectedLandHeight(),
                getSelectedPortPad(), getSelectedLandPad(), true, prevOuter);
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

        advToggleLabel = text(tr("高级微调（自定义高度与文字位置）", "Advanced Tuning (Custom Height & Position)"), 14f, secondary, true);
        advCustomBadge = chip(tr("自定义", "Custom"), amberContainer, amberAccent);
        advCustomBadge.setVisibility(View.GONE);
        advChevron = text(tr("展开 ▾", "Expand ▾"), 12.5f, muted, true);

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

        portHBadge = chip("", accentContainer, accent);
        int portSteps = (KsuModuleManager.MAX_PORT_HEIGHT - KsuModuleManager.MIN_PORT_HEIGHT) / KsuModuleManager.STEP;
        portHSlider = addCompactSlider(advPanel, tr("竖屏状态栏高度", "Portrait Status Bar Height"), portHBadge, portSteps,
                (progress, user) -> {
                    int val = KsuModuleManager.MIN_PORT_HEIGHT + progress * KsuModuleManager.STEP;
                    if (user) {
                        int maxPad = Math.max(0, Math.max(val, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
                        int curPad = Math.min(maxPad, getSelectedPortPad());
                        save(prefs.edit().putInt("height", val).putInt("portPad", curPad));
                    }
                },
                this::syncKsuIfNeeded);

        landHBadge = chip("", accentContainer, accent);
        int landSteps = (KsuModuleManager.MAX_LAND_HEIGHT - KsuModuleManager.MIN_LAND_HEIGHT) / KsuModuleManager.STEP;
        landHSlider = addCompactSlider(advPanel, tr("横屏状态栏高度", "Landscape Status Bar Height"), landHBadge, landSteps,
                (progress, user) -> {
                    int val = KsuModuleManager.MIN_LAND_HEIGHT + progress * KsuModuleManager.STEP;
                    if (user) {
                        int maxPad = Math.max(0, Math.max(val, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
                        int curPad = Math.min(maxPad, getSelectedLandPad());
                        save(prefs.edit().putInt("landHeight", val).putInt("landPad", curPad));
                    }
                },
                this::syncKsuIfNeeded);

        portPadBadge = chip("", pillBg, ink);
        portPadSlider = addCompactSlider(advPanel, tr("竖屏时间/图标上下位置（越大越靠下）", "Portrait Icon Vertical Offset (Higher = Lower)"), portPadBadge, 52,
                (progress, user) -> {
                    if (user) save(prefs.edit().putInt("portPad", progress).putInt("paddingDelta", progress - 58));
                }, null);

        landPadBadge = chip("", pillBg, ink);
        landPadSlider = addCompactSlider(advPanel, tr("横屏时间/图标上下位置（越大越靠下）", "Landscape Icon Vertical Offset (Higher = Lower)"), landPadBadge, 40,
                (progress, user) -> {
                    if (user) save(prefs.edit().putInt("landPad", progress));
                }, null);

        TextView advTip = text(tr(
                "提示：竖屏与横屏高度差建议控制在 24 px 内，可避免淘宝等缓存高度的应用在旋转后出现文字重叠。",
                "Tip: Keep portrait and landscape height difference within 24 px to prevent text overlap in apps that cache height across rotation."),
                11.5f, muted, false);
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

    private boolean isMasterEnabled() {
        return prefs.getBoolean("enabled", false);
    }

    private boolean isRotationEnabled() {
        if (prefs.contains("rotationEnabled")) return prefs.getBoolean("rotationEnabled", false);
        return prefs.contains("rotationMode") && prefs.getInt("rotationMode", 0) != 0;
    }

    private int getRotationScope() {
        if (prefs.contains("rotationScope")) return prefs.getInt("rotationScope", 1);
        return prefs.getInt("rotationMode", 1) == 2 ? 2 : 1;
    }

    private void addRotationSection(LinearLayout parent) {
        rotationSection = new LinearLayout(this);
        rotationSection.setOrientation(LinearLayout.VERTICAL);
        rotationSection.setPadding(dp(20), dp(14), dp(18), dp(14));

        LinearLayout topRow = new LinearLayout(this);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setClickable(true);
        topRow.setFocusable(true);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(tr("系统旋转建议", "Rotation Suggestion"), 15.5f, ink, true));
        rotationHint = text("", 12.5f, secondary, false);
        rotationHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(2);
        texts.addView(rotationHint, hlp);

        rotationSwitch = modernSwitch(isRotationEnabled());
        rotationSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (!isMasterEnabled()) {
                suppressEvents = true;
                rotationSwitch.setChecked(false);
                suppressEvents = false;
                return;
            }
            if (checked && !prefs.getBoolean("hint_rotation_shown", false)) {
                showFeatureConfirmDialog(
                        tr("旋转建议前置提醒", "Rotation Suggestion Prerequisite"),
                        tr("1. 请前往「系统设置 → 桌面 → 系统导航方式」，关闭系统自带的「隐藏手势提示线」（保持系统侧小白条开启，否则系统不会触发旋转建议）；\n"
                           + "2. 如需无小白条且无底部留白，请同步开启下方「隐藏手势横条」与「移除底部导航栏占位」；\n"
                           + "3. 首次启用需在 LSPosed 勾选「系统框架」并软重启一次。",
                           "1. Keep system 'Hide full screen indicator' OFF in System Navigation settings so HyperOS triggers rotation suggestions.\n"
                           + "2. Enable 'Hide Gesture Pill' & 'Remove Bottom Nav Inset' below for a clean no-bar look.\n"
                           + "3. Ensure System Framework (android) is checked in LSPosed."),
                        tr("知道了，开启", "Enable"), false,
                        () -> {
                            int scope = getRotationScope();
                            save(prefs.edit()
                                    .putBoolean("hint_rotation_shown", true)
                                    .putBoolean("rotationEnabled", true)
                                    .putInt("rotationScope", scope)
                                    .putInt("rotationMode", scope)
                                    .putBoolean("rotation", true));
                        },
                        () -> {
                            suppressEvents = true;
                            rotationSwitch.setChecked(false);
                            suppressEvents = false;
                        });
                return;
            }
            int scope = getRotationScope();
            save(prefs.edit()
                    .putBoolean("rotationEnabled", checked)
                    .putInt("rotationScope", scope)
                    .putInt("rotationMode", checked ? scope : 0)
                    .putBoolean("rotation", checked));
        });
        topRow.setOnClickListener(v -> {
            if (isMasterEnabled() && rotationSwitch.isEnabled()) rotationSwitch.toggle();
        });

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.rightMargin = dp(14);
        topRow.addView(texts, tlp);
        topRow.addView(rotationSwitch, new LinearLayout.LayoutParams(-2, -2));
        rotationSection.addView(topRow, -1, -2);

        rotationScopeTrack = new LinearLayout(this);
        rotationScopeTrack.setOrientation(LinearLayout.HORIZONTAL);
        rotationScopeTrack.setBackground(roundRect(pillBg, 14, 0, 0));
        rotationScopeTrack.setPadding(dp(4), dp(4), dp(4), dp(4));
        LinearLayout.LayoutParams stlp = new LinearLayout.LayoutParams(-1, -2);
        stlp.topMargin = dp(10);
        stlp.rightMargin = dp(2);

        String[] labels = enMode
                ? new String[]{"Inner Only (Rec)", "Inner + Cover"}
                : new String[]{"仅内屏（推荐）", "内外屏全部"};
        for (int i = 0; i < 2; i++) {
            final int mode = scopeModes[i];
            TextView seg = text(labels[i], 13f, secondary, true);
            seg.setGravity(Gravity.CENTER);
            seg.setMinHeight(dp(34));
            seg.setClickable(true);
            seg.setFocusable(true);
            seg.setOnClickListener(v -> {
                if (!isMasterEnabled() || !isRotationEnabled() || getRotationScope() == mode) return;
                save(prefs.edit()
                        .putInt("rotationScope", mode)
                        .putInt("rotationMode", mode)
                        .putBoolean("rotation", true));
            });
            scopeViews[i] = seg;
            rotationScopeTrack.addView(seg, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        rotationSection.addView(rotationScopeTrack, stlp);
        parent.addView(rotationSection, -1, -2);
    }

    private void updateRotationUI() {
        boolean master = isMasterEnabled();
        boolean rotOn = master && isRotationEnabled();
        int scope = getRotationScope();
        if (rotationSwitch != null) rotationSwitch.setEnabled(master && !ksuBusy);
        if (rotationScopeTrack != null) rotationScopeTrack.setVisibility(rotOn ? View.VISIBLE : View.GONE);
        for (int i = 0; i < 2; i++) {
            TextView seg = scopeViews[i];
            if (seg == null) continue;
            boolean selected = scopeModes[i] == scope;
            seg.setEnabled(rotOn);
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
            if (!rotOn) {
                rotationHint.setText(tr(
                        "独立控制折叠屏旋转建议开关（零数据库残留），需保持系统小白条逻辑开启",
                        "Standalone rotation suggestion toggle (zero DB residue); keep system pill indicator enabled"));
            } else if (scope == 1) {
                rotationHint.setText(tr(
                        "仅内屏启用，合盖瞬间同步销毁按钮，避免拖慢切外屏",
                        "Inner screen only; instantly hides button on fold to avoid cover-screen delay"));
            } else {
                rotationHint.setText(tr(
                        "内外屏均允许弹出系统旋转建议按钮",
                        "Enabled on both inner and cover displays"));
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
        if (exact >= 0) return enMode ? TIERS[exact].nameEn : (TIERS[exact].nameZh + "档");
        int byHeight = matchHeightTierIndex(portH, landH);
        if (byHeight >= 0) return enMode ? (TIERS[byHeight].nameEn + " (Tuned)") : (TIERS[byHeight].nameZh + "（微调）");
        return tr("自定义", "Custom");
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
            applyKsuAsync(true, t.portH, t.landH, getSelectedOuterEnabled(), getSelectedOuterHeight(),
                    false, false, prevPortH, prevLandH, prevPortPad, prevLandPad,
                    getSelectedOuterEnabled(), getSelectedOuterHeight());
        }
    }

    private void syncKsuIfNeeded() {
        int p = getSelectedPortHeight();
        int l = getSelectedLandHeight();
        boolean oe = getSelectedOuterEnabled();
        int o = getSelectedOuterHeight();
        if (isKsuDesired() && (p != ksuConfiguredPort || l != ksuConfiguredLand
                || oe != ksuConfiguredOuterEnabled || (oe && o != ksuConfiguredOuter))) {
            int fbP = ksuConfiguredPort > 0 ? ksuConfiguredPort : (activePortRro > 0 ? activePortRro : TIERS[DEFAULT_TIER_INDEX].portH);
            int fbL = ksuConfiguredLand > 0 ? ksuConfiguredLand : (getEffectiveActiveLandRro() > 0 ? getEffectiveActiveLandRro() : TIERS[DEFAULT_TIER_INDEX].landH);
            int fbO = ksuConfiguredOuter > 0 ? ksuConfiguredOuter : (activeOuterRro > 0 ? activeOuterRro : KsuModuleManager.DEFAULT_OUTER_HEIGHT);
            applyKsuAsync(true, p, l, oe, o, false, false, fbP, fbL,
                    getSelectedPortPad(), getSelectedLandPad(), ksuConfiguredOuterEnabled, fbO);
        }
    }

    private boolean getSelectedOuterEnabled() {
        return prefs.getBoolean("outerEnabled", activeOuterRro > 0);
    }

    private int getSelectedOuterHeight() {
        return KsuModuleManager.snapOuterHeight(prefs.getInt("outerHeight", KsuModuleManager.DEFAULT_OUTER_HEIGHT));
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
        return isMasterEnabled() && prefs.getBoolean("ksuEnabled", false);
    }

    private boolean isLayoutLocked() {
        return isMasterEnabled() && (isKsuDesired() || activePortRro > 0);
    }

    private boolean isEditingEnabled() {
        return isMasterEnabled() && (isLayoutLocked() || prefs.getBoolean("experimentalLayout", false));
    }

    private void disableAllAndUninstallKsu() {
        if (ksuBusy) return;
        ksuBusy = true;
        refresh();
        new Thread(() -> {
            KsuModuleManager.Result res = KsuModuleManager.apply(
                    this, false, getSelectedPortHeight(), getSelectedLandHeight(), false, getSelectedOuterHeight());
            runOnUiThread(() -> {
                ksuBusy = false;
                if (res.ok) {
                    ksuModuleInstalled = false;
                    ksuConfiguredPort = -1;
                    ksuConfiguredLand = -1;
                    ksuConfiguredOuterEnabled = false;
                    ksuConfiguredOuter = -1;
                    save(prefs.edit()
                            .putBoolean("enabled", false)
                            .putBoolean("ksuEnabled", false)
                            .putBoolean("experimentalLayout", false)
                            .putBoolean("outerEnabled", false));
                    syncControlsFromState();
                    Toast.makeText(this, tr("已关闭全部功能并卸载 KernelSU 模块，请软重启彻底恢复原厂",
                            "Disabled all features & uninstalled KernelSU module; soft reboot to restore stock"), Toast.LENGTH_LONG).show();
                } else {
                    suppressEvents = true;
                    if (masterSwitch != null) masterSwitch.setChecked(true);
                    suppressEvents = false;
                    refresh();
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private boolean needsSoftRebootForKsu() {
        if (isKsuDesired()) {
            boolean innerDiff = activePortRro != getSelectedPortHeight()
                    || getEffectiveActiveLandRro() != getSelectedLandHeight();
            boolean outerWant = getSelectedOuterEnabled();
            boolean outerDiff = outerWant
                    ? (activeOuterRro != getSelectedOuterHeight())
                    : (activeOuterRro > 0);
            return innerDiff || outerDiff;
        }
        return activePortRro > 0 || activeLandRro > 0 || activeOuterRro > 0;
    }

    private void applyKsuAsync(boolean enable, int targetPort, int targetLand,
                               boolean outerEnable, int targetOuter,
                               boolean revertSwitchOnFail, boolean revertOuterSwitchOnFail) {
        applyKsuAsync(enable, targetPort, targetLand, outerEnable, targetOuter,
                revertSwitchOnFail, revertOuterSwitchOnFail,
                getSelectedPortHeight(), getSelectedLandHeight(), getSelectedPortPad(), getSelectedLandPad(),
                getSelectedOuterEnabled(), getSelectedOuterHeight());
    }

    private void applyKsuAsync(boolean enable, int targetPort, int targetLand,
                               boolean outerEnable, int targetOuter,
                               boolean revertSwitchOnFail, boolean revertOuterSwitchOnFail,
                               int prevPortH, int prevLandH, int prevPortPad, int prevLandPad,
                               boolean prevOuterEn, int prevOuterH) {
        if (ksuBusy) return;
        ksuBusy = true;
        refresh();
        new Thread(() -> {
            KsuModuleManager.Result res = KsuModuleManager.apply(
                    this, enable, targetPort, targetLand, outerEnable, targetOuter);
            runOnUiThread(() -> {
                ksuBusy = false;
                if (res.ok) {
                    int sp = KsuModuleManager.snapPortHeight(targetPort);
                    int sl = KsuModuleManager.snapLandHeight(targetLand);
                    int so = KsuModuleManager.snapOuterHeight(targetOuter);
                    ksuModuleInstalled = enable;
                    ksuConfiguredPort = enable ? sp : -1;
                    ksuConfiguredLand = enable ? sl : -1;
                    ksuConfiguredOuterEnabled = enable && outerEnable;
                    ksuConfiguredOuter = (enable && outerEnable) ? so : -1;
                    SharedPreferences.Editor ed = prefs.edit()
                            .putBoolean("ksuEnabled", enable)
                            .putInt("height", sp)
                            .putInt("landHeight", sl)
                            .putBoolean("outerEnabled", outerEnable)
                            .putInt("outerHeight", so);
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
                    } else if (revertOuterSwitchOnFail && outerSwitch != null) {
                        prefs.edit().putBoolean("outerEnabled", prevOuterEn).apply();
                        suppressEvents = true;
                        outerSwitch.setChecked(prevOuterEn);
                        suppressEvents = false;
                    } else if (!revertSwitchOnFail) {
                        prefs.edit()
                                .putInt("height", KsuModuleManager.snapPortHeight(prevPortH))
                                .putInt("landHeight", KsuModuleManager.snapLandHeight(prevLandH))
                                .putInt("portPad", prevPortPad)
                                .putInt("landPad", prevLandPad)
                                .putInt("paddingDelta", prevPortPad - 58)
                                .putBoolean("outerEnabled", prevOuterEn)
                                .putInt("outerHeight", KsuModuleManager.snapOuterHeight(prevOuterH))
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
                activeOuterRro = KsuModuleManager.getActiveOuterRroHeight(this);
                if (st.rootGranted) {
                    ksuModuleInstalled = st.installed;
                    ksuConfiguredPort = st.configuredPort;
                    ksuConfiguredLand = st.configuredLand > 0 ? st.configuredLand : st.configuredPort;
                    ksuConfiguredOuterEnabled = st.installed && st.configuredOuterEnabled;
                    ksuConfiguredOuter = st.configuredOuter;
                    boolean effectiveKsu = st.installed;
                    SharedPreferences.Editor ed = prefs.edit();
                    boolean dirty = false;
                    if (effectiveKsu && !prefs.contains("enabled")) {
                        ed.putBoolean("enabled", true);
                        dirty = true;
                    }
                    if (!prefs.contains("ksuEnabled") || (isMasterEnabled() && prefs.getBoolean("ksuEnabled", false) != effectiveKsu)) {
                        ed.putBoolean("ksuEnabled", effectiveKsu);
                        dirty = true;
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
                    }
                    if (!prefs.contains("outerEnabled") || (effectiveKsu && isMasterEnabled() && prefs.getBoolean("outerEnabled", false) != st.configuredOuterEnabled)) {
                        ed.putBoolean("outerEnabled", effectiveKsu && st.configuredOuterEnabled);
                        dirty = true;
                    }
                    if (st.configuredOuter > 0 && (!prefs.contains("outerHeight") || prefs.getInt("outerHeight", -1) != KsuModuleManager.snapOuterHeight(st.configuredOuter))) {
                        ed.putInt("outerHeight", KsuModuleManager.snapOuterHeight(st.configuredOuter));
                        dirty = true;
                    }
                    if (dirty) ed.apply();
                }
                syncControlsFromState();
                refresh();
            });
        }).start();
    }

    private void syncControlsFromState() {
        suppressEvents = true;
        boolean master = isMasterEnabled();
        if (masterSwitch != null) masterSwitch.setChecked(master);
        if (rotationSwitch != null) rotationSwitch.setChecked(master && isRotationEnabled());
        if (hideSwitch != null) hideSwitch.setChecked(master && prefs.getBoolean("hide", false));
        if (clearSwitch != null) clearSwitch.setChecked(master && prefs.getBoolean("clear", false));
        if (ksuSwitch != null) ksuSwitch.setChecked(isKsuDesired());
        if (layoutSwitch != null) layoutSwitch.setChecked(master && (isLayoutLocked() || prefs.getBoolean("experimentalLayout", false)));
        if (outerSwitch != null) outerSwitch.setChecked(isKsuDesired() && getSelectedOuterEnabled());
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
        if (advChevron != null) advChevron.setText(advExpanded ? tr("收起 ▴", "Collapse ▴") : tr("展开 ▾", "Expand ▾"));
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
            if (tierTags[i] != null && TIERS[i].tagZh != null) {
                tierTags[i].setBackground(roundRect(selected ? accent : cardBg, 999, 0, 0));
                tierTags[i].setTextColor(selected ? onAccent : accent);
            }
        }

        if (tierSummaryHint != null) {
            if (ksuOn) {
                String name = tierDisplayName(portH, landH, portPad, landPad);
                boolean pending = activePortRro != portH || getEffectiveActiveLandRro() != landH;
                boolean needFrameworkScope = (!pending && activePortRro > 0 && activePortRro < 140
                        && lastPortraitCutoutTop > activePortRro)
                        || (activeOuterRro > 0 && activeOuterRro < 126 && lastOuterCutoutTop > activeOuterRro);
                if (needFrameworkScope) {
                    int mismatch = lastOuterCutoutTop > activeOuterRro && activeOuterRro > 0
                            ? lastOuterCutoutTop : lastPortraitCutoutTop;
                    tierSummaryHint.setTextColor(amberAccent);
                    tierSummaryHint.setText(enMode
                            ? ("Note: Portrait cutout inset is still " + mismatch
                               + " px. Enable System Framework (android) in LSPosed and soft-reboot to prevent toolbar overlap.")
                            : ("提示：检测到竖屏挖孔避让仍为 " + mismatch
                               + " px，请在 LSPosed 勾选「系统框架」并软重启，避免应用竖屏顶栏压字。"));
                } else {
                    tierSummaryHint.setTextColor(pending ? amberAccent : secondary);
                    tierSummaryHint.setText(enMode
                            ? ("Inner: " + name + " (P " + portH + " / L " + landH
                               + " px, offset " + portPad + " / " + landPad + " px)"
                               + (pending ? " · Soft reboot required" : ""))
                            : ("内屏当前：" + name + "（竖 " + portH + " / 横 " + landH
                               + " px，顶距 " + portPad + " / " + landPad + " px）"
                               + (pending ? " · 待软重启生效" : "")));
                }
            } else {
                tierSummaryHint.setTextColor(muted);
                tierSummaryHint.setText(tr(
                        "未开启上方 KernelSU 模块时，档位仅作用于系统界面，无法改动绝大多数应用顶部状态栏区域的实际占用空间。",
                        "Without the KernelSU module above, presets only apply to SystemUI and cannot change most apps' actual top status bar inset."));
            }
        }

        boolean outerOn = ksuOn && getSelectedOuterEnabled();
        int outerH = getSelectedOuterHeight();
        boolean master = isMasterEnabled();
        if (outerSection != null) outerSection.setAlpha(ksuOn && master ? 1f : 0.42f);
        if (outerSwitch != null) outerSwitch.setEnabled(ksuOn && master && !ksuBusy);
        if (outerDesc != null) {
            if (!ksuOn) {
                outerDesc.setTextColor(muted);
                outerDesc.setText(tr(
                        "需先开启上方 KernelSU 全局模块；当前外屏保持原厂 126 px。",
                        "Requires the KernelSU global module above; cover stays at stock 126 px."));
            } else if (outerOn) {
                boolean outerPending = activeOuterRro != outerH;
                outerDesc.setTextColor(outerPending ? amberAccent : secondary);
                outerDesc.setText(enMode
                        ? ("Cover borrow mode: 126 → " + outerH + " px (reclaims " + (126 - outerH)
                           + " px, clock & Super Island stay lens-aligned)" + (outerPending ? " · Soft reboot required" : ""))
                        : ("外屏借位模式：原厂 126 → 上报 " + outerH + " px（收回 " + (126 - outerH)
                           + " px，时间与超级岛维持挖孔居中）" + (outerPending ? " · 待软重启生效" : "")));
            } else {
                boolean outerPendingOff = activeOuterRro > 0;
                outerDesc.setTextColor(outerPendingOff ? amberAccent : secondary);
                outerDesc.setText(outerPendingOff
                        ? tr("已关闭外屏收窄，软重启后恢复原厂 126 px。", "Cover compact disabled; soft reboot to restore 126 px.")
                        : tr("借位模式（原厂 126 → 推荐上报 76 px）· 保持状态栏文字与挖孔对齐，大幅收缩应用额头留白。",
                             "Borrow mode (Stock 126 → Rec 76 px) · Keeps status text lens-aligned while reclaiming app forehead space."));
            }
        }
        if (outerPresetRow != null) {
            outerPresetRow.setVisibility(outerOn ? View.VISIBLE : View.GONE);
            for (int i = 0; i < OUTER_PRESETS.length; i++) {
                TextView seg = outerPresetViews[i];
                if (seg == null) continue;
                boolean sel = (OUTER_PRESETS[i] == outerH);
                seg.setEnabled(outerOn && !ksuBusy);
                if (sel) {
                    seg.setBackground(roundRect(accent, 11, 0, 0));
                    seg.setTextColor(onAccent);
                } else {
                    seg.setBackground(new RippleDrawable(
                            ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 11, 0, 0)));
                    seg.setTextColor(secondary);
                }
            }
        }

        if (advCustomBadge != null) advCustomBadge.setVisibility(matchedTier < 0 ? View.VISIBLE : View.GONE);
        if (portHBadge != null) portHBadge.setText(portH + " px");
        if (landHBadge != null) landHBadge.setText(landH + " px");
        if (portPadBadge != null) {
            int maxP = Math.max(0, Math.max(portH, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
            portPadBadge.setText(Math.min(maxP, portPad) + " px");
        }
        if (landPadBadge != null) {
            int maxL = Math.max(0, Math.max(landH, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
            landPadBadge.setText(Math.min(maxL, landPad) + " px");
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
        boolean enabled = isMasterEnabled();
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
                String outerChip = activeOuterRro > 0
                        ? (enMode ? ("/C" + activeOuterRro) : ("/外" + activeOuterRro))
                        : "";
                chipRro.setText(enMode
                        ? ("Global P" + activePortRro + "/L" + effActiveLand + outerChip)
                        : ("全局 竖" + activePortRro + "/横" + effActiveLand + outerChip));
                chipRro.setTextColor(accent);
            } else {
                chipRro.setText(tr("全局原厂 140 px", "Global Stock 140 px"));
                chipRro.setTextColor(secondary);
            }
        }

        String timeStr = loaded > 0
                ? new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(loaded))
                : "";

        if (ksuBusy) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText(tr("正在同步 KernelSU 模块…", "Syncing KernelSU module…"));
            heroSub.setText(tr("正在写入竖屏 / 横屏双静态 RRO 与模块配置，请稍候", "Writing portrait & landscape static RROs…"));
            heroActionBtn.setVisibility(View.GONE);
        } else if (!enabled) {
            if (ksuModuleInstalled) {
                hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
                heroTitle.setTextColor(amberAccent);
                heroTitle.setText(tr("已关闭 · 仍有残留 KSU 高度模块", "Disabled · KSU Module Still Installed"));
                heroSub.setText(tr("检测到全局状态栏高度模块尚未卸载，请先点击下方按钮卸载模块，再软重启恢复原厂",
                        "Global status bar RRO module is still installed. Uninstall it first, then soft reboot to restore stock."));
                heroActionBtn.setVisibility(View.VISIBLE);
                heroActionBtn.setText(tr("卸载残留高度模块", "Uninstall Residual RRO Module"));
                heroActionBtn.setBackground(roundRect(dangerInk, 999, 0, 0));
                heroActionBtn.setTextColor(0xffffffff);
                heroActionBtn.setOnClickListener(v -> disableAllAndUninstallKsu());
            } else if (pendingSoftReboot) {
                hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
                heroTitle.setTextColor(amberAccent);
                heroTitle.setText(tr("已关闭 · 待软重启完全恢复原厂", "Disabled · Soft Reboot to Restore Stock"));
                heroSub.setText(tr("总开关与 KernelSU 全局模块已卸载，请软重启 Android 彻底恢复原厂状态栏与系统行为",
                        "Master switch & KernelSU RRO uninstalled; soft reboot Android to fully restore stock"));
                heroActionBtn.setVisibility(View.VISIBLE);
                heroActionBtn.setText(tr("立即软重启恢复原厂", "Soft Reboot to Restore"));
                heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
                heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
                heroActionBtn.setOnClickListener(v -> confirmRestart(true));
            } else if (loaded > 0 && pendingSysUi) {
                hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
                heroTitle.setTextColor(ink);
                heroTitle.setText(tr("已关闭 · 待重启系统界面", "Disabled · Restart SystemUI"));
                heroSub.setText(tr("模块总开关已关闭，点击重启系统界面后完全恢复原厂",
                        "Master switch is off; restart SystemUI to apply"));
                heroActionBtn.setVisibility(View.VISIBLE);
                heroActionBtn.setText(tr("重启系统界面生效", "Restart SystemUI"));
                heroActionBtn.setBackground(roundRect(pillBg, 999, 0, 0));
                heroActionBtn.setTextColor(ink);
                heroActionBtn.setOnClickListener(v -> confirmRestart(false));
            } else {
                hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
                heroTitle.setTextColor(ink);
                heroTitle.setText(tr("未启用", "Inactive"));
                heroSub.setText(tr("所有功能默认关闭，请开启下方「启用 FoldNav」总开关后按需启用各项功能",
                        "All features are off by default. Turn on 'Enable FoldNav' below to begin."));
                heroActionBtn.setVisibility(View.GONE);
            }
        } else if (pendingSoftReboot) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText(enMode
                    ? ("Soft Reboot Required · " + selectedLabel)
                    : ("待软重启 · 已切换至" + selectedLabel));
            boolean outerWant = ksuOn && getSelectedOuterEnabled();
            int targetOuter = getSelectedOuterHeight();
            String curOuterSuffix = activeOuterRro > 0
                    ? (enMode ? ("/C" + activeOuterRro) : ("/外" + activeOuterRro))
                    : (outerWant ? (enMode ? "/C126" : "/外126") : "");
            String tgtOuterSuffix = outerWant
                    ? (enMode ? ("/C" + targetOuter) : ("/外" + targetOuter))
                    : (activeOuterRro > 0 ? (enMode ? "/C126" : "/外126") : "");
            String curText = activePortRro > 0
                    ? (enMode ? ("P" + activePortRro + "/L" + effActiveLand + curOuterSuffix + " px")
                              : ("竖" + activePortRro + "/横" + effActiveLand + curOuterSuffix + " px"))
                    : tr("原厂 140 px", "Stock 140 px");
            String tgtText = ksuOn
                    ? (enMode ? ("P" + targetPort + "/L" + targetLand + tgtOuterSuffix + " px")
                              : ("竖" + targetPort + "/横" + targetLand + tgtOuterSuffix + " px"))
                    : tr("原厂 140 px", "Stock 140 px");
            heroSub.setText(enMode
                    ? ("Active " + curText + " → Target " + tgtText + ", soft reboot to apply globally")
                    : ("当前系统生效 " + curText + " → 目标 " + tgtText + "，软重启后全局同步对齐"));
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText(tr("立即软重启生效", "Soft Reboot Now"));
            heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            heroActionBtn.setOnClickListener(v -> confirmRestart(true));
        } else if (loaded == 0) {
            hero.setBackground(roundRect(cardBg, 24, cardStroke, 1));
            heroTitle.setTextColor(ink);
            heroTitle.setText(tr("等待系统界面读取", "Waiting for SystemUI"));
            heroSub.setText(tr("请在 LSPosed 勾选「系统界面」与「系统框架」，再点击重启系统界面",
                    "Enable SystemUI & System Framework in LSPosed, then restart SystemUI"));
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText(tr("重启系统界面", "Restart SystemUI"));
            heroActionBtn.setBackground(roundRect(accent, 999, 0, 0));
            heroActionBtn.setTextColor(onAccent);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else if (pendingSysUi) {
            hero.setBackground(roundRect(amberContainer, 24, amberStroke, 1));
            heroTitle.setTextColor(amberAccent);
            heroTitle.setText(tr("待应用 · 位置或导航设置已修改", "Pending · Restart SystemUI to Apply"));
            heroSub.setText(enMode
                    ? ("Last synced " + timeStr + ". Restart SystemUI (avoid repeated rapid restarts).")
                    : ("上次读取 " + timeStr + "，请重启系统界面（避免短时间反复连点触发安全模式）"));
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText(tr("重启系统界面生效", "Restart SystemUI"));
            heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else {
            hero.setBackground(roundRect(accentContainer, 24, accentStroke, 1));
            heroTitle.setTextColor(accent);
            if (activePortRro > 0) {
                String outerActive = activeOuterRro > 0
                        ? (enMode ? (" · C " + activeOuterRro) : (" · 外 " + activeOuterRro))
                        : "";
                heroTitle.setText(enMode
                        ? ("Active · " + selectedLabel + " (P " + activePortRro + " / L " + effActiveLand + outerActive + " px)")
                        : ("已生效 · " + selectedLabel + "（竖 " + activePortRro + " / 横 " + effActiveLand + outerActive + " px）"));
            } else {
                heroTitle.setText(tr("已生效 · 配置已同步", "Active · Synced"));
            }
            heroSub.setText(tr("系统界面上次读取 ", "Last synced with SystemUI at ") + timeStr);
            heroActionBtn.setVisibility(View.GONE);
        }

        if (masterSwitch != null) masterSwitch.setEnabled(!ksuBusy);
        float childAlpha = enabled ? 1f : 0.42f;
        if (rotationSection != null) rotationSection.setAlpha(childAlpha);
        if (hideRow != null) hideRow.setAlpha(childAlpha);
        if (clearRow != null) clearRow.setAlpha(childAlpha);
        if (hideSwitch != null) hideSwitch.setEnabled(enabled && !ksuBusy);
        if (clearSwitch != null) clearSwitch.setEnabled(enabled && !ksuBusy);
        if (topCardBox != null) topCardBox.setAlpha(childAlpha);
        if (ksuSwitch != null) ksuSwitch.setEnabled(enabled && !ksuBusy);
        updateRotationUI();
        if (ksuDesc != null) {
            if (ksuBusy) {
                ksuDesc.setText(tr("正在通过 Root 部署并同步 KernelSU 双静态 RRO 模块…",
                        "Deploying dual KernelSU static RROs via Root…"));
            } else if (ksuOn) {
                ksuDesc.setText(tr(
                        "已托管 KernelSU 静态 RRO（内屏 sw550dp + 可选外屏，不动硬件挖孔），已自动锁定下方布局开关。",
                        "Managed static RROs (inner sw550dp + optional cover; hardware cutouts untouched). Layout switch locked below."));
            } else {
                ksuDesc.setText(tr(
                        "未开启此模块时，仅能调整系统状态栏显示与顶距，无法改动绝大多数应用顶部状态栏区域的实际占用空间（仍保留原厂 140 px）。",
                        "When off, most apps still reserve the stock 140 px top status bar height."));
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
                layoutDesc.setText(tr(
                        "静态 RRO 生效期间必须保持开启，用于同步竖/横屏 Insets、控制图标顶距并对齐超级岛。",
                        "Required while static RRO is active to sync portrait/landscape insets, icon offsets, and Super Island."));
            } else {
                layoutSwitch.setEnabled(enabled);
                layoutSwitch.setAlpha(enabled ? 1f : 0.45f);
                layoutRow.setClickable(enabled);
                layoutLockBadge.setVisibility(View.GONE);
                layoutDesc.setText(tr(
                        "未开启上方 KernelSU 模块时仅对系统界面生效，无法改变应用顶部状态栏区域的实际占用空间。",
                        "Only affects SystemUI unless the KernelSU module above is enabled."));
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
        int menuWidth = dp(236);
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(roundRect(popupBg, 22, popupStroke, 1));
        menu.setClipToOutline(true);
        menu.setOutlineProvider(ViewOutlineProvider.BACKGROUND);
        menu.setElevation(dp(18));
        menu.setPadding(0, dp(8), 0, dp(8));

        menu.addView(makePopupItem(
                tr("重启系统界面", "Restart SystemUI"),
                tr("位置 / 旋转建议 · 约 2 秒生效", "Offsets / rotation · ~2s"),
                ink, accent, () -> {
                    if (powerPopup != null) powerPopup.dismiss();
                    confirmRestart(false);
                }), -1, -2);

        View sep = new View(this);
        sep.setBackgroundColor(divider);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.75f)));
        slp.leftMargin = dp(18);
        slp.rightMargin = dp(18);
        menu.addView(sep, slp);

        menu.addView(makePopupItem(
                tr("软重启 Android", "Soft Reboot Android"),
                tr("切换高度档位后全局生效", "Applies global RRO height"),
                dangerInk, secondary, () -> {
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

    private interface IntConsumer { void accept(int value); }

    private LinearLayout makeDialogSegmented(String[] labels, int selectedIndex, IntConsumer onSelect) {
        LinearLayout track = new LinearLayout(this);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setBackground(roundRect(pillBg, 14, 0, 0));
        track.setPadding(dp(4), dp(4), dp(4), dp(4));
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            boolean sel = (i == selectedIndex);
            TextView seg = text(labels[i], 13f, sel ? onAccent : secondary, true);
            seg.setGravity(Gravity.CENTER);
            seg.setMinHeight(dp(34));
            seg.setClickable(true);
            seg.setFocusable(true);
            if (sel) {
                seg.setBackground(roundRect(accent, 11, 0, 0));
            } else {
                seg.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 11, 0, 0)));
            }
            seg.setOnClickListener(v -> {
                if (idx != selectedIndex) onSelect.accept(idx);
            });
            track.addView(seg, new LinearLayout.LayoutParams(0, -2, 1f));
        }
        return track;
    }

    private void showSettingsDialog() {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(22), dp(20), dp(22), dp(18));

        LinearLayout topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.addView(text(tr("设置", "Settings"), 19f, ink, true), new LinearLayout.LayoutParams(0, -2, 1f));
        topBar.addView(chip("v" + UpdateChecker.getCurrentVersionName(this), accentContainer, accent));
        box.addView(topBar, -1, -2);

        // Theme Setting
        TextView themeLabel = text(tr("主题设置", "Theme"), 13.5f, secondary, true);
        LinearLayout.LayoutParams t1 = new LinearLayout.LayoutParams(-1, -2);
        t1.topMargin = dp(16);
        box.addView(themeLabel, t1);

        String[] themeLabels = enMode
                ? new String[]{"System", "Light", "Dark"}
                : new String[]{"跟随系统", "浅色", "深色"};
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(-1, -2);
        s1.topMargin = dp(8);
        box.addView(makeDialogSegmented(themeLabels, themeMode, newMode -> {
            prefs.edit().putInt("themeMode", newMode).apply();
            dialog.dismiss();
            recreate();
        }), s1);

        // Language Setting
        TextView langLabel = text(tr("语言设置", "Language"), 13.5f, secondary, true);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(-1, -2);
        t2.topMargin = dp(16);
        box.addView(langLabel, t2);

        String[] langLabels = new String[]{tr("跟随系统", "System"), "简体中文", "English"};
        LinearLayout.LayoutParams s2 = new LinearLayout.LayoutParams(-1, -2);
        s2.topMargin = dp(8);
        box.addView(makeDialogSegmented(langLabels, langMode, newMode -> {
            prefs.edit().putInt("langMode", newMode).apply();
            dialog.dismiss();
            recreate();
        }), s2);

        // Divider
        View sep = new View(this);
        sep.setBackgroundColor(divider);
        LinearLayout.LayoutParams sepLp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(0.75f)));
        sepLp.topMargin = dp(18);
        sepLp.bottomMargin = dp(6);
        box.addView(sep, sepLp);

        // Check for Updates row
        settingsUpdateBadge = chip(checkingUpdate ? tr("检测中…", "Checking…") : tr("检查", "Check"),
                checkingUpdate ? amberContainer : accentContainer,
                checkingUpdate ? amberAccent : accent);
        LinearLayout updRow = makeSettingsActionRow(
                tr("检查更新", "Check for Updates"),
                tr("大陆直连 CDN 优先 · 手动触发零耗电", "China CDN first · Manual only, zero battery"),
                settingsUpdateBadge, true, this::triggerUpdateCheck);
        box.addView(updRow, -1, -2);

        // GitHub Repository row
        LinearLayout ghRow = makeSettingsActionRow(
                tr("GitHub 项目主页", "GitHub Repository"),
                "github.com/Lcmagi/FoldNav · GPL-3.0",
                chip(tr("打开", "Open"), pillBg, secondary), false, () -> {
                    dialog.dismiss();
                    openUrl(UpdateChecker.REPO_URL);
                });
        box.addView(ghRow, -1, -2);

        // One-tap Factory Restore row (uninstall KSU RRO + clean show_rotation_suggestions + reset switches)
        LinearLayout restoreRow = makeSettingsActionRow(
                tr("一键彻底还原原厂", "One-Tap Factory Restore"),
                tr("卸载前推荐：清理 KSU 高度模块与旋转建议键值，免输命令",
                   "Before uninstalling: removes KSU RRO & rotation DB key"),
                chip(tr("还原", "Reset"), dark ? 0xff3b1818 : 0xfffee2e2, dangerInk), false, () -> {
                    dialog.dismiss();
                    confirmFactoryRestore();
                });
        box.addView(restoreRow, -1, -2);

        // Close button
        TextView doneBtn = text(tr("完成", "Done"), 14.5f, ink, true);
        doneBtn.setGravity(Gravity.CENTER);
        doneBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(pillBg, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        doneBtn.setClickable(true);
        doneBtn.setFocusable(true);
        doneBtn.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, dp(42));
        dlp.topMargin = dp(12);
        box.addView(doneBtn, dlp);

        dialog.setContentView(box);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(364), getResources().getDisplayMetrics().widthPixels - dp(36));
            win.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.45f);
        }
        activeDialog = dialog;
        dialog.show();
    }

    private LinearLayout makeSettingsActionRow(String title, String subtitle, TextView rightBadge,
                                               boolean bindUpdateSub, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(4), dp(12), dp(2), dp(12));
        row.setClickable(true);
        row.setFocusable(true);
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 14, 0, 0)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(title, 15f, ink, true));
        TextView sub = text(subtitle, 12f, secondary, false);
        sub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(2);
        texts.addView(sub, slp);
        if (bindUpdateSub) settingsUpdateSub = sub;

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
        tlp.rightMargin = dp(10);
        row.addView(texts, tlp);
        row.addView(rightBadge, new LinearLayout.LayoutParams(-2, -2));
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private void confirmFactoryRestore() {
        showFeatureConfirmDialog(
                tr("一键彻底还原原厂", "One-Tap Factory Restore"),
                tr("将自动执行以下 3 项清理（全程免输指令）：\n"
                   + "1. 卸载 KernelSU 全局状态栏高度模块并清理 @idmap 缓存；\n"
                   + "2. 清除系统库中残留的 show_rotation_suggestions 键值，恢复折叠屏原厂状态；\n"
                   + "3. 关闭 FoldNav 全部功能开关。\n\n"
                   + "完成后软重启（或卸载本应用后重启手机）即可 100% 恢复原厂无残留。",
                   "This will automatically:\n"
                   + "1. Uninstall the KernelSU status bar RRO module & clear @idmap caches;\n"
                   + "2. Delete any residual show_rotation_suggestions secure setting;\n"
                   + "3. Turn off all FoldNav toggles.\n\n"
                   + "Soft reboot (or uninstall & reboot) afterwards to restore 100% stock."),
                tr("立即还原", "Restore Stock"), true,
                () -> {
                    if (ksuBusy) return;
                    ksuBusy = true;
                    refresh();
                    new Thread(() -> {
                        KsuModuleManager.Result res = KsuModuleManager.factoryRestore();
                        runOnUiThread(() -> {
                            ksuBusy = false;
                            if (res.ok) {
                                ksuModuleInstalled = false;
                                ksuConfiguredPort = -1;
                                ksuConfiguredLand = -1;
                                ksuConfiguredOuterEnabled = false;
                                ksuConfiguredOuter = -1;
                                save(prefs.edit()
                                        .putBoolean("enabled", false)
                                        .putBoolean("rotationEnabled", false)
                                        .putInt("rotationMode", 0)
                                        .putBoolean("rotation", false)
                                        .putBoolean("hide", false)
                                        .putBoolean("clear", false)
                                        .putBoolean("ksuEnabled", false)
                                        .putBoolean("experimentalLayout", false)
                                        .putBoolean("outerEnabled", false));
                                syncControlsFromState();
                                Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                            } else {
                                refresh();
                                Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                            }
                        });
                    }).start();
                }, null);
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable ignored) {
            Toast.makeText(this, tr("无法打开浏览器", "Unable to open browser"), Toast.LENGTH_SHORT).show();
        }
    }

    private void triggerUpdateCheck() {
        if (checkingUpdate) return;
        checkingUpdate = true;
        if (settingsUpdateBadge != null) {
            settingsUpdateBadge.setText(tr("检测中…", "Checking…"));
            settingsUpdateBadge.setBackground(roundRect(amberContainer, 999, 0, 0));
            settingsUpdateBadge.setTextColor(amberAccent);
        }
        final boolean isEn = enMode;
        new Thread(() -> {
            UpdateChecker.CheckResult res = UpdateChecker.check(this, isEn);
            runOnUiThread(() -> {
                checkingUpdate = false;
                if (isFinishing() || isDestroyed()) return;
                if (settingsUpdateBadge != null) {
                    if (res.ok && res.hasUpdate) {
                        settingsUpdateBadge.setText("v" + res.latestVersion);
                        settingsUpdateBadge.setBackground(roundRect(amberContainer, 999, 0, 0));
                        settingsUpdateBadge.setTextColor(amberAccent);
                    } else if (res.ok) {
                        settingsUpdateBadge.setText(tr("最新", "Latest"));
                        settingsUpdateBadge.setBackground(roundRect(accentContainer, 999, 0, 0));
                        settingsUpdateBadge.setTextColor(accent);
                    } else {
                        settingsUpdateBadge.setText(tr("重试", "Retry"));
                        settingsUpdateBadge.setBackground(roundRect(pillBg, 999, 0, 0));
                        settingsUpdateBadge.setTextColor(ink);
                    }
                }
                if (settingsUpdateSub != null && res.ok) {
                    settingsUpdateSub.setText(tr("命中线路：", "Source: ") + res.sourceName);
                }
                showUpdateDialog(res);
            });
        }).start();
    }

    private void showUpdateDialog(UpdateChecker.CheckResult res) {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(24), dp(22), dp(24), dp(20));

        String title;
        String msg;
        if (!res.ok) {
            title = tr("检查更新失败", "Update Check Failed");
            msg = tr("大陆 CDN 与 GitHub 均暂时不可达（" + res.error + "）。你可以直接用浏览器访问项目 Releases 页面。",
                    "All update sources failed (" + res.error + "). You can open the GitHub Releases page directly.");
        } else if (res.hasUpdate) {
            title = tr("发现新版本 v", "New Version v") + res.latestVersion;
            msg = tr("当前版本：v" + res.currentVersion + "\n更新线路：" + res.sourceName
                     + (res.notes.isEmpty() ? "" : ("\n\n更新内容：\n" + res.notes)),
                    "Current: v" + res.currentVersion + "\nSource: " + res.sourceName
                     + (res.notes.isEmpty() ? "" : ("\n\nRelease Notes:\n" + res.notes)));
        } else {
            title = tr("已是最新版本", "Up to Date");
            msg = tr("当前版本 v" + res.currentVersion + " 已是最新。\n更新线路：" + res.sourceName,
                    "FoldNav v" + res.currentVersion + " is the latest version.\nSource: " + res.sourceName);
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
            TextView ghBtn = text(tr("GitHub 原链", "GitHub Direct"), 14f, ink, true);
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

            TextView mirrorBtn = text(tr("大陆镜像下载", "China Mirror"), 14f, onAccent, true);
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
            TextView repoBtn = text(tr("打开 GitHub", "Open GitHub"), 14f, ink, true);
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

            TextView closeBtn = text(tr("知道了", "OK"), 14f, onAccent, true);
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
        activeDialog = dialog;
        dialog.show();
    }

    private void confirmRestart(boolean framework) {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        String title = framework ? tr("软重启 Android", "Soft Reboot Android") : tr("重启系统界面", "Restart SystemUI");
        String msg = framework
                ? tr("将通过 Root 重启 Android 运行环境（zygote），使全局状态栏高度档位与系统界面同步生效。运行中的应用将被关闭，请先保存工作。",
                     "Restarts Android runtime (zygote) via Root so global RRO heights take effect. Running apps will close.")
                : tr("将通过 Root 重新加载系统界面，状态栏和导航栏会短暂消失约 2 秒。请勿在短时间内连续多次点击，以免触发 LSPosed 安全模式。",
                     "Reloads SystemUI via Root (~2s). Avoid rapid repeated clicks to prevent triggering LSPosed safe mode.");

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

        TextView cancelBtn = text(tr("取消", "Cancel"), 14.5f, ink, true);
        cancelBtn.setGravity(Gravity.CENTER);
        cancelBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(pillBg, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        cancelBtn.setClickable(true);
        cancelBtn.setFocusable(true);
        cancelBtn.setOnClickListener(v -> dialog.dismiss());

        TextView okBtn = text(tr("确认执行", "Confirm"), 14.5f, framework ? 0xffffffff : onAccent, true);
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
        activeDialog = dialog;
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
            String message = succeeded
                    ? tr("已请求重启", "Restart requested")
                    : tr("重启失败，请检查 Root 授权", "Restart failed, check Root permission");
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
        activeOuterRro = KsuModuleManager.getActiveOuterRroHeight(this);
        refresh();
        probeKsuStateAsync();
    }

    @Override protected void onDestroy() {
        if (powerPopup != null && powerPopup.isShowing()) powerPopup.dismiss();
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        super.onDestroy();
    }

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = ConfigProvider.settings(this);
        initAppearanceAndPalette();
        activePortRro = KsuModuleManager.getActivePortRroHeight(this);
        activeLandRro = KsuModuleManager.getActiveLandRroHeight(this);
        activeOuterRro = KsuModuleManager.getActiveOuterRroHeight(this);
        if (activePortRro > 0 && !prefs.contains("ksuEnabled")) {
            Tier def = TIERS[DEFAULT_TIER_INDEX];
            int initPort = KsuModuleManager.snapPortHeight(activePortRro);
            int initLand = activeLandRro > 0 ? KsuModuleManager.snapLandHeight(activeLandRro) : def.landH;
            SharedPreferences.Editor initEd = prefs.edit()
                    .putBoolean("enabled", true)
                    .putBoolean("ksuEnabled", true)
                    .putBoolean("experimentalLayout", true)
                    .putInt("height", initPort)
                    .putInt("landHeight", initLand);
            if (activeOuterRro > 0) {
                initEd.putBoolean("outerEnabled", true)
                      .putInt("outerHeight", KsuModuleManager.snapOuterHeight(activeOuterRro));
            }
            initEd.apply();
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

        settingsBtn = headerIconButton(R.drawable.ic_settings, tr("设置", "Settings"), v -> showSettingsDialog());
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(dp(44), dp(44));
        sblp.rightMargin = dp(10);
        header.addView(settingsBtn, sblp);

        powerBtn = headerIconButton(R.drawable.ic_power, tr("重启选项", "Restart options"), this::showPowerMenu);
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
        chipTop = chip(tr("状态栏 -- px", "Bar -- px"), cardBg, ink);
        chipBottom = chip(tr("底占位 -- px", "Nav -- px"), cardBg, ink);
        chipRro = chip(tr("全局 --", "Global --"), cardBg, accent);
        chipScreen = chip(tr("检测中", "Detecting"), cardBg, accent);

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
        LinearLayout navCard = card(tr("旋转建议与手势导航", "Rotation & Gesture Navigation"));
        addMasterToggleRow(navCard);
        navCard.addView(makeDivider());
        addRotationSection(navCard);
        navCard.addView(makeDivider());
        hideRow = addChildToggleRow(navCard, tr("隐藏手势横条", "Hide Gesture Pill"),
                tr("保留旋转建议必需：请保持系统自带「隐藏手势提示线」关闭",
                   "Required for rotation button: keep system 'Hide full screen indicator' OFF"), "hide", true);
        navCard.addView(makeDivider());
        clearRow = addChildToggleRow(navCard, tr("移除底部导航栏占位", "Remove Bottom Nav Inset"),
                tr("消除底部空白，保留手势触发区与旋转建议链路",
                   "Removes bottom space while preserving gestures and rotation button"), "clear", false);

        // Card 2: Status Bar Compact (Inner & Optional Cover)
        topCardBox = card(tr("状态栏收窄", "Status Bar Compact"));
        addKsuModuleRow(topCardBox);
        topCardBox.addView(makeDivider());
        addInterlockedLayoutRow(topCardBox);
        topCardBox.addView(makeDivider());
        addTierSelectorSection(topCardBox);
        topCardBox.addView(makeDivider());
        addOuterScreenSection(topCardBox);
        topCardBox.addView(makeDivider());
        addAdvancedDrawer(topCardBox);

        TextView footer = text(tr(
                "LSPosed 勾选「系统界面」与「系统框架」· 右上角齿轮可切换主题/语言与检查更新",
                "Enable SystemUI & System Framework in LSPosed · Tap gear icon for theme, language & updates"),
                12, muted, false);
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
            chipTop.setText(tr("状态栏 ", "Bar ") + statusTop + " px");
            chipBottom.setText(tr("底占位 ", "Nav ") + navBottom + " px");
            boolean isLand = dm.widthPixels > dm.heightPixels;
            if (isInner && !isLand && cutoutTop > 0 && lastPortraitCutoutTop != cutoutTop) {
                lastPortraitCutoutTop = cutoutTop;
                updateVisualState();
            } else if (!isInner && !isLand && cutoutTop > 0 && lastOuterCutoutTop != cutoutTop) {
                lastOuterCutoutTop = cutoutTop;
                updateVisualState();
            }
            chipScreen.setText(isInner
                    ? (isLand ? tr("内屏 横屏", "Inner Land") : tr("内屏 竖屏", "Inner Port"))
                    : tr("外屏", "Cover"));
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
