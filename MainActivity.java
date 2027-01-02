package local.foldnav;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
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
import android.widget.FrameLayout;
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
            new Tier("舒适", "Comfort", null, null, "观感舒展 · 旋转不易重叠", "Airy spacing · Clean rotation", 110, 92, 42, 34),
            new Tier("紧凑", "Compact", "推荐", "Rec", "呼吸感与空间最平衡", "Best space & balance", 96, 76, 28, 24),
            new Tier("超紧凑", "Tight", null, null, "更高屏占比 · 紧贴内容", "More content · Tight fit", 88, 66, 24, 16),
            new Tier("极致", "Extreme", null, null, "极限压缩 · 偶需切向重开", "Maximum space · Minimal gap", 80, 56, 18, 10)
    };
    private static final int DEFAULT_TIER_INDEX = 1; // Compact (96 / 76)
    private static final int[] OUTER_PRESETS = {88, 76, 64};
    // Safe UI slider bounds for Advanced Tuning (still covers all 4 tiers + DPI compensation margin).
    private static final int ADV_MIN_PORT = 76;
    private static final int ADV_MAX_PORT = 120;
    private static final int ADV_MIN_LAND = 54;
    private static final int ADV_MAX_LAND = 100;

    private static final class DpiTier {
        final int dpi;
        final String nameZh, nameEn;
        final String tagZh, tagEn;
        final String metricZh, metricEn;
        final String descZh, descEn;

        DpiTier(int dpi, String nameZh, String nameEn, String tagZh, String tagEn,
                String metricZh, String metricEn, String descZh, String descEn) {
            this.dpi = dpi;
            this.nameZh = nameZh;
            this.nameEn = nameEn;
            this.tagZh = tagZh;
            this.tagEn = tagEn;
            this.metricZh = metricZh;
            this.metricEn = metricEn;
            this.descZh = descZh;
            this.descEn = descEn;
        }
    }

    // Calibrated dual-screen DPI presets for Xiaomi 18 Fold (inner 381.9 ppi, outer 385.3 ppi, stock 440 dpi).
    // All presets stay strictly inside safe breakpoints (inner sw 608-697dp < 720dp; outer sw 425-487dp < 550dp).
    private static final DpiTier[] DPI_TIERS = {
            new DpiTier(440, "原厂", "Stock", null, null, "440 dpi · 2.75×", "440 dpi · 2.75×", "默认原厂比例", "Factory default scale"),
            new DpiTier(416, "微调", "Subtle", null, null, "416 dpi · 2.60×", "416 dpi · 2.60×", "视野 +12% · 轻度精致", "+12% area · Gentle refine"),
            new DpiTier(400, "均衡", "Balanced", "推荐", "Rec", "400 dpi · 2.50×", "400 dpi · 2.50×", "视野 +21% · 锐利平衡", "+21% area · Crisp 2.5×"),
            new DpiTier(384, "原比例", "Native", null, null, "384 dpi · 2.40×", "384 dpi · 2.40×", "视野 +31% · 贴合 382 ppi", "+31% area · 1:1 hardware PPI")
    };

    private boolean dark;
    private boolean enMode;
    private int themeMode;  // 0=system, 1=light, 2=dark
    private int langMode;   // 0=system, 1=zh, 2=en
    private int accentMode; // 0=emerald, 1=azure, 2=violet, 3=amber, 4=rose, 5=slate
    private int canvas, silkEnd, cardBg, cardStroke, pillBg, accent, accentContainer, accentStroke;
    private int amberAccent, amberContainer, amberStroke, dangerInk, popupBg, popupStroke;
    private int ink, onAccent, secondary, muted, divider, rippleColor, switchOffTrack, thumbColor;

    private static final class BackdropBlurView extends View {
        private final View sourceView;
        private final float blurRadiusPx;
        private final float cornerRadiusPx;
        private final boolean progressiveFade;
        private final int tintColor;
        private final int fallbackColor;

        private android.graphics.RenderNode blurNode;
        private final Paint maskPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path clipPath = new android.graphics.Path();
        private final RectF boundsRect = new RectF();
        private final int[] myLoc = new int[2];
        private final int[] srcLoc = new int[2];
        private boolean capturing;

        BackdropBlurView(android.content.Context ctx, View sourceView,
                         float blurRadiusPx, float cornerRadiusPx,
                         boolean progressiveFade, int tintColor, int fallbackColor) {
            super(ctx);
            this.sourceView = sourceView;
            this.blurRadiusPx = blurRadiusPx;
            this.cornerRadiusPx = cornerRadiusPx;
            this.progressiveFade = progressiveFade;
            this.tintColor = tintColor;
            this.fallbackColor = fallbackColor;
            setWillNotDraw(false);
            setClickable(false);
            setFocusable(false);
            maskPaint.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN));
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                blurNode = new android.graphics.RenderNode("BackdropBlur");
                blurNode.setRenderEffect(android.graphics.RenderEffect.createBlurEffect(
                        blurRadiusPx, blurRadiusPx, Shader.TileMode.CLAMP));
            }
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            boundsRect.set(0, 0, w, h);
            clipPath.reset();
            if (cornerRadiusPx > 0f) {
                clipPath.addRoundRect(boundsRect, cornerRadiusPx, cornerRadiusPx, android.graphics.Path.Direction.CW);
            }
            if (progressiveFade && h > 0) {
                maskPaint.setShader(new LinearGradient(
                        0, 0, 0, h,
                        new int[]{0xffffffff, 0xfaffffff, 0xccffffff, 0x44ffffff, 0x00ffffff},
                        new float[]{0f, 0.48f, 0.72f, 0.89f, 1f},
                        Shader.TileMode.CLAMP));
                int tintTop = tintColor;
                int tintMid = (tintColor & 0x00ffffff) | (((Color.alpha(tintColor) * 55) / 100) << 24);
                int tintClear = tintColor & 0x00ffffff;
                tintPaint.setShader(new LinearGradient(
                        0, 0, 0, h,
                        new int[]{tintTop, tintMid, tintClear},
                        new float[]{0f, 0.65f, 1f},
                        Shader.TileMode.CLAMP));
            } else {
                tintPaint.setShader(null);
                tintPaint.setColor(tintColor);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || capturing) return;
            int clipSave = canvas.save();
            if (cornerRadiusPx > 0f) canvas.clipPath(clipPath);
            else canvas.clipRect(0, 0, w, h);

            if (android.os.Build.VERSION.SDK_INT >= 31 && blurNode != null
                    && canvas.isHardwareAccelerated() && sourceView != null) {
                capturing = true;
                try {
                    getLocationInWindow(myLoc);
                    sourceView.getLocationInWindow(srcLoc);
                    float dx = myLoc[0] - srcLoc[0];
                    float dy = myLoc[1] - srcLoc[1];
                    int pad = Math.round(blurRadiusPx);
                    blurNode.setPosition(-pad, -pad, w + pad, h + pad);
                    android.graphics.RecordingCanvas rc = blurNode.beginRecording(w + pad * 2, h + pad * 2);
                    rc.translate(pad - dx, pad - dy);
                    sourceView.draw(rc);
                    blurNode.endRecording();
                    if (progressiveFade) {
                        int layer = canvas.saveLayer(0, 0, w, h, null);
                        canvas.drawRenderNode(blurNode);
                        canvas.drawRect(0, 0, w, h, maskPaint);
                        canvas.restoreToCount(layer);
                    } else {
                        canvas.drawRenderNode(blurNode);
                    }
                    canvas.drawRect(0, 0, w, h, tintPaint);
                } finally {
                    capturing = false;
                }
            } else {
                if (progressiveFade) {
                    canvas.drawRect(0, 0, w, h, tintPaint);
                } else {
                    tintPaint.setShader(null);
                    tintPaint.setColor(fallbackColor);
                    canvas.drawRect(0, 0, w, h, tintPaint);
                }
            }
            canvas.restoreToCount(clipSave);
        }
    }

    private SharedPreferences prefs;
    private FrameLayout rootLayout, backdropSource;
    private BackdropBlurView topProgressiveBlur, bottomCapsuleBlur, innerTopPillBlur, innerSidebarBlur;
    private SwipePager pager;
    private final ScrollView[] scrollPages = new ScrollView[3];
    private final LinearLayout[] pageBodies = new LinearLayout[3];
    private LinearLayout hero, barHero;
    private TextView heroStatusPill, heroTitle, heroSub, heroActionBtn;
    private TextView barHeroPill, barHeroTitle, barHeroSub, barHeroActionBtn;
    private FrameLayout bottomCapsule, innerTopPill, innerSidebar;
    private View bottomActivePill;
    private LinearLayout coverHeader, sidebarRightHeader;
    private TextView sidebarPageTitle, sidebarPageHint;
    private FrameLayout topTabsContainer;
    private View topActivePill;
    private TextView sidebarStatusPill;
    private final TextView[] topTabViews = new TextView[3];
    private final LinearLayout[] sidebarRows = new LinearLayout[3];
    private final ImageView[] sidebarIcons = new ImageView[3];
    private final TextView[] sidebarLabels = new TextView[3];
    private TextView chipRotState, chipBottom, chipPillState, chipScreen;
    private TextView barChipTop, barChipDpi, barChipInner, barChipOuter, barChipScreen;
    private TextView rotationHint, ksuDesc;

    private LinearLayout ksuRow, tierSection, outerSection, outerPresetRow, dpiSection, notifCompRow, advToggleRow, advPanel;
    private LinearLayout rotationSection, rotationScopeTrack, hideRow, clearRow;
    private LinearLayout updateBanner, envBanner;
    private TextView updateBannerText, envBannerText;
    private TextView envValSysUi, envValFw, envValKsu, envValPill, envValScreen;
    private Switch masterSwitch, rotationSwitch, hideSwitch, clearSwitch, ksuSwitch, outerSwitch, notifCompSwitch;
    private TextView tierSummaryHint, outerDesc, advToggleLabel, advCustomBadge, advChevron;

    private final LinearLayout[] tabSlots = new LinearLayout[3];
    private final ImageView[] tabIcons = new ImageView[3];
    private final TextView[] tabLabelsViews = new TextView[3];
    private int currentTab = 0; // 0 = Nav, 1 = Status Bar, 2 = Settings
    private float currentPageOffset = 0f;
    private boolean isWideLayout;
    private boolean sidebarExpanded;
    private float sidebarProgress;
    private ValueAnimator sidebarAnim;
    private boolean capsuleCompact;
    private float compactProgress;
    private ValueAnimator capsuleAnim;
    private int lastSafeTop, lastSafeLeft, lastSafeRight, lastNavBottom;
    private boolean ksuProbed;
    private boolean rootGrantedState;
    private boolean ksuAvailableState;
    private boolean legacyModuleInstalled;
    private boolean legacyMountPathDetected;
    private boolean legacyMountDialogShown;
    private boolean legacyMountUpgradeStaged;
    private UpdateChecker.CheckResult pendingUpdateResult;

    private final LinearLayout[] tierCards = new LinearLayout[TIERS.length];
    private final TextView[] tierTitles = new TextView[TIERS.length];
    private final TextView[] tierTags = new TextView[TIERS.length];
    private final TextView[] tierMetrics = new TextView[TIERS.length];
    private final TextView[] tierDescs = new TextView[TIERS.length];
    private final TextView[] outerPresetViews = new TextView[OUTER_PRESETS.length];
    private final LinearLayout[] dpiCards = new LinearLayout[DPI_TIERS.length];
    private final TextView[] dpiTitles = new TextView[DPI_TIERS.length];
    private final TextView[] dpiTags = new TextView[DPI_TIERS.length];
    private final TextView[] dpiMetrics = new TextView[DPI_TIERS.length];
    private final TextView[] dpiDescs = new TextView[DPI_TIERS.length];
    private TextView dpiSummaryHint;

    private TextView portHBadge, landHBadge, portPadBadge, landPadBadge, advTip;
    private SeekBar portHSlider, landHSlider, portPadSlider, landPadSlider;

    private final TextView[] scopeViews = new TextView[2];
    private final int[] scopeModes = {1, 2};
    private ImageButton powerBtn;
    private PopupWindow powerPopup;
    private Dialog activeDialog;
    private static final int REQ_EXPORT_LOG = 1001;
    private String pendingExportLogContent;
    private boolean collectingLog;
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
                if ("loaded".equals(key) || "version".equals(key) || "appliedFp".equals(key)) {
                    runOnUiThread(() -> {
                        activePortRro = KsuModuleManager.getActivePortRroHeight(this);
                        activeLandRro = KsuModuleManager.getActiveLandRroHeight(this);
                        activeOuterRro = KsuModuleManager.getActiveOuterRroHeight(this);
                        refresh();
                        if (rootLayout != null) rootLayout.requestApplyInsets();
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

        accentMode = prefs.getInt("accentMode", 0);
        if (accentMode < 0 || accentMode > 5) accentMode = 0;

        // 6 Harmonized Fluent 2 palettes: Emerald, Azure, Violet, Amber, Rose, Slate
        int[] lightAccents = {0xff0d8a6a, 0xff0078d4, 0xff5b4cd6, 0xffc45f12, 0xffbe3464, 0xff3b4759};
        int[] lightConts   = {0xffe2f4ed, 0xffe6f3ff, 0xffede9fe, 0xfffef0e1, 0xfffce7f3, 0xffe9edf3};
        int[] lightStrokes = {0xffbde3d4, 0xffbddfff, 0xffd4c8fc, 0xfff9d6b3, 0xfff7c5dc, 0xffd0d7e2};
        int[] lightSilksA  = {0xffecf8f4, 0xffedf4ff, 0xfff2eeff, 0xfffff6ec, 0xfffff0f5, 0xffeff2f6};
        int[] lightSilksB  = {0xfff2f4fb, 0xfff3efff, 0xfff6f0ff, 0xfff6f1f8, 0xfff2f1fc, 0xffeaeef5};

        int[] darkAccents  = {0xff34d399, 0xff60b8ff, 0xffa78bfa, 0xfffcd377, 0xfff4729e, 0xffcbd5e1};
        int[] darkConts    = {0xff112b22, 0xff10263a, 0xff221a3b, 0xff2d2312, 0xff331625, 0xff212733};
        int[] darkStrokes  = {0xff1d4638, 0xff1d4366, 0xff392c63, 0xff4c3a1d, 0xff57243e, 0xff374151};
        int[] darkOnAcc    = {0xff052e20, 0xff061f33, 0xff170c33, 0xff1a1108, 0xff2e0919, 0xff0e1117};

        if (dark) {
            // Fluent 2 Sculpted Obsidian Mica
            canvas = 0xff0a0d12;
            silkEnd = 0xff0d1118;
            cardBg = 0xff181c25;
            cardStroke = 0xff262d3b;
            pillBg = 0xff11151d;
            accent = darkAccents[accentMode];
            accentContainer = darkConts[accentMode];
            accentStroke = darkStrokes[accentMode];
            onAccent = darkOnAcc[accentMode];
            amberAccent = 0xfffbbf24;
            amberContainer = 0xff282012;
            amberStroke = 0xff473618;
            dangerInk = 0xfff87171;
            popupBg = 0xf51c212c;
            popupStroke = 0x26ffffff;
            ink = 0xfff4f6fa;
            secondary = 0xffa9b4c7;
            muted = 0xff76839a;
            divider = 0xff232a36;
            rippleColor = 0x22ffffff;
            switchOffTrack = 0xff2a3241;
            thumbColor = 0xffffffff;
        } else {
            // Fluent 2 Luminous Silk Light
            canvas = lightSilksA[accentMode];
            silkEnd = lightSilksB[accentMode];
            cardBg = 0xffffffff;
            cardStroke = 0x14000000;
            pillBg = 0xfff5f7fa;
            accent = lightAccents[accentMode];
            accentContainer = lightConts[accentMode];
            accentStroke = lightStrokes[accentMode];
            onAccent = 0xffffffff;
            amberAccent = 0xffb45309;
            amberContainer = 0xfffef3c7;
            amberStroke = 0xfffde68a;
            dangerInk = 0xffdc2626;
            popupBg = 0xfaffffff;
            popupStroke = 0xffdde5ec;
            ink = 0xff1a2742;
            secondary = 0xff566887;
            muted = 0xff7f90ad;
            divider = 0xffedf1f5;
            rippleColor = 0x14000000;
            switchOffTrack = 0xffcfd8e3;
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

    private void applyFluentShadow(View view, float cornerRadiusDp, boolean pillShape, boolean floatingChrome) {
        final float radiusPx = dp(cornerRadiusDp);
        view.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, android.graphics.Outline outline) {
                int w = v.getWidth(), h = v.getHeight();
                if (w <= 0 || h <= 0) return;
                float r = pillShape ? (Math.min(w, h) / 2f) : radiusPx;
                outline.setRoundRect(0, 0, w, h, r);
            }
        });
        if (floatingChrome) {
            view.setElevation(dp(dark ? 16 : 13));
            view.setOutlineAmbientShadowColor(dark ? 0x99000000 : 0x331a2742);
            view.setOutlineSpotShadowColor(dark ? 0xd9000000 : 0x521a2742);
        } else {
            view.setElevation(dp(dark ? 10 : 7));
            view.setOutlineAmbientShadowColor(dark ? 0x80000000 : 0x261a2742);
            view.setOutlineSpotShadowColor(dark ? 0xbf000000 : 0x3d1a2742);
        }
    }

    private Drawable fluentCardBg(int fill, float radiusDp) {
        final float r = dp(radiusDp);
        final float strokePx = Math.max(1f, dp(dark ? 0.75f : 0.5f));
        final boolean isDark = dark;
        final int lightStroke = cardStroke;
        return new Drawable() {
            private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF rect = new RectF();
            {
                fillPaint.setColor(fill);
                fillPaint.setStyle(Paint.Style.FILL);
                rimPaint.setStyle(Paint.Style.STROKE);
                rimPaint.setStrokeWidth(strokePx);
            }
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect b = getBounds();
                float half = strokePx / 2f;
                rect.set(b.left + half, b.top + half, b.right - half, b.bottom - half);
                canvas.drawRoundRect(rect, r, r, fillPaint);
                if (isDark) {
                    rimPaint.setShader(new LinearGradient(
                            0, b.top, 0, b.bottom, 0x29ffffff, 0x0dffffff, Shader.TileMode.CLAMP));
                } else {
                    rimPaint.setShader(null);
                    rimPaint.setColor(lightStroke);
                }
                canvas.drawRoundRect(rect, r, r, rimPaint);
            }
            @Override public void getOutline(android.graphics.Outline outline) {
                android.graphics.Rect b = getBounds();
                if (!b.isEmpty()) outline.setRoundRect(b, r);
            }
            @Override public void setAlpha(int alpha) {}
            @Override public void setColorFilter(ColorFilter cf) {}
            @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
        };
    }

    private LinearLayout card(LinearLayout parent, String header) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(fluentCardBg(cardBg, 24));
        applyFluentShadow(box, 24, false, false);
        box.setPadding(0, dp(8), 0, dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(14);
        parent.addView(box, lp);

        if (header != null && !header.isEmpty()) {
            TextView title = text(header, 14f, ink, true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
            tlp.setMargins(dp(20), dp(10), dp(20), dp(6));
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

    private static final String ADB_RESET_DPI_CMD = "adb shell wm density reset -d 1 && adb shell wm density reset -d 0";

    private SpannableStringBuilder richText() {
        return new SpannableStringBuilder();
    }

    private SpannableStringBuilder addNormal(SpannableStringBuilder sb, String s) {
        sb.append(s);
        return sb;
    }

    private SpannableStringBuilder addBold(SpannableStringBuilder sb, String s, int color) {
        int start = sb.length();
        sb.append(s);
        int end = sb.length();
        sb.setSpan(new StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (color != 0) {
            sb.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        return sb;
    }

    private void copyToClipboard(String label, String textVal, String toastMsg) {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText(label, textVal));
                Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable ignored) {
        }
    }

    private void showFeatureConfirmDialog(String title, CharSequence message, String confirmText,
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
        TextView body = new TextView(this);
        body.setText(message);
        body.setTextColor(secondary);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        body.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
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
        TextView d = text(tr("模块总开关 · 关闭时一并停用全部功能与高度模块",
                "Master switch · Disables all features & RRO when off"), 12.5f, secondary, false);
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
                    SpannableStringBuilder mMsg = richText();
                    addNormal(mMsg, tr(
                            "1. 请先在 LSPosed 中勾选「系统界面（com.android.systemui）」与「系统框架（android）」；\n"
                          + "2. 所有子功能默认关闭，请按需逐项开启；\n3. ",
                            "1. Enable SystemUI and System Framework (android) in LSPosed.\n"
                          + "2. All features default to OFF; enable only what you need.\n3. "));
                    addBold(mMsg, tr(
                            "卸载本应用前请先关闭总开关或执行「设置 → 一键还原原厂」",
                            "Turn off the master switch or run Settings → One-Tap Restore before uninstalling"), dangerInk);
                    addNormal(mMsg, tr(
                            "（永久 Root 下的 KernelSU 模块及系统原生 DPI 不会随卸载自动清理）。",
                            " (KernelSU RRO on permanent root and native DPI persist after uninstall)."));
                    showFeatureConfirmDialog(
                            tr("开启 FoldNav", "Enable FoldNav"),
                            mMsg,
                            tr("知道了，开启", "Enable"), false,
                            () -> {
                                save(prefs.edit().putBoolean("hint_master_shown", true).putBoolean("enabled", true));
                                syncControlsFromState();
                                if (rootLayout != null) rootLayout.requestApplyInsets();
                            },
                            () -> {
                                suppressEvents = true;
                                masterSwitch.setChecked(false);
                                suppressEvents = false;
                            });
                } else {
                    save(prefs.edit().putBoolean("enabled", true));
                    syncControlsFromState();
                    if (rootLayout != null) rootLayout.requestApplyInsets();
                }
            } else {
                boolean hasKsu = isKsuDesired() || ksuModuleInstalled
                        || activePortRro > 0 || activeLandRro > 0 || activeOuterRro > 0;
                if (hasKsu) {
                    SpannableStringBuilder offMsg = richText();
                    addNormal(offMsg, tr(
                            "关闭总开关将同时卸载已部署的 KernelSU 全局状态栏高度模块、恢复内外屏原厂 DPI（440），并停用旋转建议、手势导航与状态栏布局调整。\n\n",
                            "Turning off the master switch will uninstall the KernelSU global status bar RRO module, reset dual-screen DPI to stock (440), and disable all hooks.\n\n"));
                    addBold(offMsg, tr(
                            "软重启 Android 后生效（若已暂失 Root 权限，重新获取 Root 后再点「原厂 440」，或用无 Root 方式还原 DPI 即可）。",
                            "Soft reboot Android to apply (if Root is unavailable, re-acquire Root or reset DPI without Root)."), amberAccent);
                    showFeatureConfirmDialog(
                            tr("关闭 FoldNav 全部功能", "Disable All FoldNav Features"),
                            offMsg,
                            tr("确认全部关闭", "Disable All"), true,
                            () -> disableAllAndUninstallKsu(),
                            () -> {
                                suppressEvents = true;
                                masterSwitch.setChecked(true);
                                suppressEvents = false;
                            });
                } else {
                    boolean needDpiReset = getActiveDpi() != 440;
                    SharedPreferences.Editor offEd = prefs.edit().putBoolean("enabled", false);
                    if (needDpiReset) offEd.putInt("dpiPreset", 440).putInt("lastTab", currentTab);
                    save(offEd);
                    syncControlsFromState();
                    if (rootLayout != null) rootLayout.requestApplyInsets();
                    if (needDpiReset) {
                        new Thread(() -> {
                            KsuModuleManager.Result dpiRes = KsuModuleManager.applyNativeDpi(440);
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                if (!dpiRes.ok) {
                                    Toast.makeText(this, tr(
                                            "总开关已关闭，但无 Root 权限无法自动还原 DPI，请在「显示」页复制无 Root 还原命令",
                                            "Master switch disabled, but Root is required to auto-reset DPI; use the root-free ADB command in Display"),
                                            Toast.LENGTH_LONG).show();
                                }
                                refresh();
                            });
                        }).start();
                    }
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
                SpannableStringBuilder kMsg = richText();
                addNormal(kMsg, tr(
                        "1. 将通过 Root 部署内置 KernelSU 静态 RRO 模块，需软重启 Android 后对所有应用生效；\n"
                      + "2. 不修改实体系统分区，临时 Root 设备硬重启后 RRO 会自动恢复原厂；\n3. ",
                        "1. Deploys bundled KernelSU static RROs via Root; soft reboot Android to apply globally.\n"
                      + "2. Never writes system partitions; temporary root devices revert RRO to stock on hard reboot.\n3. "));
                addBold(kMsg, tr(
                        "永久 Root 设备卸载 FoldNav 前务必先关闭本开关或执行一键还原；临时 Root 建议一次选好档位再软重启，避免短时间反复软重启。",
                        "Permanent root users must turn this off or run One-Tap Restore before uninstalling; avoid rapid repeated soft reboots on temp root."), dangerInk);
                showFeatureConfirmDialog(
                        tr("启用全局状态栏高度模块", "Enable Global Status Bar RRO"),
                        kMsg,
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
                SpannableStringBuilder oMsg = richText();
                addNormal(oMsg, tr(
                        "采用借位模式收回外屏应用额头留白（默认 76 px，收回 50 px），同时保持状态栏文字与居中挖孔、超级岛齐平。\n\n",
                        "Uses borrow mode to reclaim cover-screen app forehead space (76 px default, -50 px) while keeping status text & Super Island aligned to the center camera.\n\n"));
                addBold(oMsg, tr(
                        "注意：极少数顶栏极窄的应用可能贴近挖孔下沿，且需软重启 Android 后生效；随时可切回「88 px 稳妥」或关闭并软重启还原。",
                        "Note: A few apps with very slim headers may sit close to the camera cutout; requires soft reboot. Switch to 88 px Safe or disable anytime."), dangerInk);
                showFeatureConfirmDialog(
                        tr("启用外屏借位收窄（实验）", "Enable Cover Borrow Mode (Beta)"),
                        oMsg,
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

    private void addDpiSection(LinearLayout parent) {
        dpiSection = new LinearLayout(this);
        dpiSection.setOrientation(LinearLayout.VERTICAL);
        dpiSection.setPadding(dp(20), dp(14), dp(20), dp(14));

        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.addView(text(tr("双屏显示缩放（DPI）", "Dual-Screen Display Scale (DPI)"), 15.5f, ink, true),
                new LinearLayout.LayoutParams(0, -2, 1f));
        headerRow.addView(chip(tr("系统原生", "Native"), accentContainer, accent),
                new LinearLayout.LayoutParams(-2, -2));
        dpiSection.addView(headerRow, -1, -2);

        TextView sub = text(tr(
                "内外屏 4 档原生缩放（wm density），同步双屏且即时生效",
                "4 calibrated presets via native wm density · Syncs both screens instantly"),
                12f, secondary, false);
        sub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(-1, -2);
        slp.topMargin = dp(4);
        slp.bottomMargin = dp(10);
        dpiSection.addView(sub, slp);

        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            if (r > 0) rlp.topMargin = dp(8);
            for (int c = 0; c < 2; c++) {
                final int idx = r * 2 + c;
                DpiTier dt = DPI_TIERS[idx];
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(dp(14), dp(12), dp(14), dp(12));
                tile.setClickable(true);
                tile.setFocusable(true);
                tile.setOnClickListener(v -> selectDpiTier(idx));

                LinearLayout top = new LinearLayout(this);
                top.setOrientation(LinearLayout.HORIZONTAL);
                top.setGravity(Gravity.CENTER_VERTICAL);
                TextView title = text(enMode ? dt.nameEn : dt.nameZh, 15f, ink, true);
                top.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
                if (dt.tagZh != null) {
                    TextView tag = chip(enMode ? dt.tagEn : dt.tagZh, accentContainer, accent);
                    dpiTags[idx] = tag;
                    top.addView(tag, new LinearLayout.LayoutParams(-2, -2));
                }
                tile.addView(top, -1, -2);

                TextView metric = text(enMode ? dt.metricEn : dt.metricZh, 12.5f, secondary, true);
                LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(-1, -2);
                mlp.topMargin = dp(4);
                tile.addView(metric, mlp);

                TextView desc = text(enMode ? dt.descEn : dt.descZh, 11.5f, muted, false);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(-1, -2);
                dlp.topMargin = dp(2);
                tile.addView(desc, dlp);

                dpiCards[idx] = tile;
                dpiTitles[idx] = title;
                dpiMetrics[idx] = metric;
                dpiDescs[idx] = desc;

                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (c == 0) tlp.rightMargin = dp(8);
                row.addView(tile, tlp);
            }
            dpiSection.addView(row, rlp);
        }

        dpiSummaryHint = text("", 12f, secondary, false);
        dpiSummaryHint.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(10);
        dpiSection.addView(dpiSummaryHint, hlp);

        parent.addView(dpiSection, -1, -2);

        // Calm amber persistence note & recovery box (kept outside dpiSection so it never dims when Master Switch is OFF)
        LinearLayout dpiWarnBox = new LinearLayout(this);
        dpiWarnBox.setOrientation(LinearLayout.VERTICAL);
        dpiWarnBox.setBackground(roundRect(amberContainer, 14, amberStroke, 1f));
        dpiWarnBox.setPadding(dp(12), dp(10), dp(12), dp(10));
        SpannableStringBuilder warnSb = richText();
        addBold(warnSb, tr(
                "提示：DPI 会随系统保存，意外重启或直接卸载不会自动恢复。\n",
                "Note: Native DPI persists across unexpected reboots or uninstall.\n"), amberAccent);
        addNormal(warnSb, tr(
                "随时回本应用点「原厂 440」即可还原（临时 Root 重新获取后同样可用）；免 Root 可在开发者选项「最小宽度」改回外 425 / 内 608，或用下方 ADB 命令清除。",
                "Tap Stock 440 anytime (including after re-acquiring temp Root). Without Root, set Developer Options → Smallest width to 425 / 608, or use ADB below."));
        TextView warnTv = new TextView(this);
        warnTv.setText(warnSb);
        warnTv.setTextColor(secondary);
        warnTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        warnTv.setLineSpacing(dp(2), 1f);
        dpiWarnBox.addView(warnTv, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout warnActRow = new LinearLayout(this);
        warnActRow.setOrientation(LinearLayout.HORIZONTAL);
        warnActRow.setGravity(Gravity.END);
        LinearLayout.LayoutParams walp = new LinearLayout.LayoutParams(-1, -2);
        walp.topMargin = dp(8);
        TextView copyCmdBtn = chip(tr("复制 ADB 还原命令", "Copy ADB Reset"),
                cardBg, amberAccent);
        copyCmdBtn.setClickable(true);
        copyCmdBtn.setFocusable(true);
        copyCmdBtn.setOnClickListener(v -> copyToClipboard(
                "FoldNav DPI Reset", ADB_RESET_DPI_CMD,
                tr("已复制 ADB 还原命令", "Copied ADB reset command")));
        warnActRow.addView(copyCmdBtn, new LinearLayout.LayoutParams(-2, -2));
        dpiWarnBox.addView(warnActRow, walp);

        LinearLayout.LayoutParams wblp = new LinearLayout.LayoutParams(-1, -2);
        wblp.setMargins(dp(20), 0, dp(20), dp(14));
        parent.addView(dpiWarnBox, wblp);
        parent.addView(makeDivider());

        // Dedicated opt-in toggle for Notification Shade width compensation (no Control Center hook)
        notifCompRow = new LinearLayout(this);
        notifCompRow.setOrientation(LinearLayout.HORIZONTAL);
        notifCompRow.setGravity(Gravity.CENTER_VERTICAL);
        notifCompRow.setPadding(dp(20), dp(14), dp(18), dp(14));
        notifCompRow.setClickable(true);
        notifCompRow.setFocusable(true);
        notifCompRow.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 16, 0, 0)));

        LinearLayout ncTexts = new LinearLayout(this);
        ncTexts.setOrientation(LinearLayout.VERTICAL);
        ncTexts.addView(text(tr("通知栏原厂宽度补偿", "Restore Shade Width on Lower DPI"), 15f, ink, true));
        TextView ncSub = text(tr(
                "降 DPI 后将内外屏通知中心补回原厂宽（外屏最明显，不影响控制中心 · 需重启系统界面）",
                "Restores stock shade width on both screens (most noticeable on cover; Control Center untouched · Restart SystemUI)"),
                12f, secondary, false);
        ncSub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams ncsLp = new LinearLayout.LayoutParams(-1, -2);
        ncsLp.topMargin = dp(2);
        ncTexts.addView(ncSub, ncsLp);

        notifCompSwitch = modernSwitch(prefs.getBoolean("notifWidthComp", false));
        notifCompSwitch.setOnCheckedChangeListener((view, checked) -> {
            if (suppressEvents) return;
            if (!isMasterEnabled()) {
                suppressEvents = true;
                notifCompSwitch.setChecked(false);
                suppressEvents = false;
                return;
            }
            if (checked && !prefs.getBoolean("hint_notif_comp_shown", false)) {
                SpannableStringBuilder ncMsg = richText();
                addNormal(ncMsg, tr(
                        "1. 仅在当前 DPI 低于 440 时生效，将内外屏通知中心与锁屏通知宽度补回原厂像素宽（外屏 1093 px 观感改善最明显，内屏同步补偿；控制中心不做修改）；\n"
                      + "2. 属于 SystemUI 内存资源补偿，不写系统文件，关闭开关或硬重启后不残留；\n3. ",
                        "1. Active only when DPI < 440; restores Notification Shade & lockscreen width on both screens to stock pixels (most noticeable on cover; Control Center untouched).\n"
                      + "2. Pure SystemUI hook, no persistent files.\n3. "));
                addBold(ncMsg, tr(
                        "如同时使用其他修改通知栏宽度的模块，建议关闭本项以免宽度叠加冲突；修改后需重启一次系统界面生效。",
                        "Disable if another module already modifies shade width. Restart SystemUI to apply."), dangerInk);
                showFeatureConfirmDialog(
                        tr("开启通知栏原厂宽度补偿", "Enable Shade Width Compensation"),
                        ncMsg,
                        tr("知道了，开启", "Enable"), false,
                        () -> save(prefs.edit().putBoolean("hint_notif_comp_shown", true).putBoolean("notifWidthComp", true)),
                        () -> {
                            suppressEvents = true;
                            notifCompSwitch.setChecked(false);
                            suppressEvents = false;
                        });
                return;
            }
            save(prefs.edit().putBoolean("notifWidthComp", checked));
        });
        notifCompRow.setOnClickListener(v -> {
            if (isMasterEnabled() && notifCompSwitch.isEnabled()) notifCompSwitch.toggle();
        });
        LinearLayout.LayoutParams ncTlp = new LinearLayout.LayoutParams(0, -2, 1f);
        ncTlp.rightMargin = dp(14);
        notifCompRow.addView(ncTexts, ncTlp);
        notifCompRow.addView(notifCompSwitch, new LinearLayout.LayoutParams(-2, -2));
        parent.addView(notifCompRow, -1, -2);
    }

    private int getActiveDpi() {
        int d = getResources().getConfiguration().densityDpi;
        return d > 0 ? d : getResources().getDisplayMetrics().densityDpi;
    }

    private String dpiDisplayName(int dpi) {
        for (DpiTier t : DPI_TIERS) {
            if (t.dpi == dpi) return enMode ? t.nameEn : (t.nameZh + " " + dpi);
        }
        return dpi + " dpi";
    }

    private void selectDpiTier(int index) {
        if (ksuBusy || !isMasterEnabled() || index < 0 || index >= DPI_TIERS.length) return;
        int target = DPI_TIERS[index].dpi;
        if (target == getActiveDpi()) return;
        if (target != 440 && !prefs.getBoolean("hint_dpi_shown", false)) {
            SpannableStringBuilder dMsg = richText();
            addNormal(dMsg, tr(
                    "将调用系统原生 wm density 同步设置内屏与外屏为 " + target + " dpi，即时生效、无需软重启。\n\n",
                    "Uses native Android wm density to sync both displays to " + target + " dpi immediately.\n\n"));
            addBold(dMsg, tr(
                    "温馨提示：原生 DPI 会随系统保存，意外硬重启或未还原就卸载时不会自动切回 440。\n\n",
                    "Note: Native DPI persists across unexpected hard reboots or uninstalling before reset.\n\n"), amberAccent);
            addNormal(dMsg, tr(
                    "· 随时可在应用内点「原厂 440」一键还原（临时 Root 意外重启后重新获取 Root 同样可用）；\n"
                  + "· 免 Root 也可在「开发者选项 → 最小宽度」改回外屏 425 / 内屏 608，或用 ADB 执行：",
                    "· Tap Stock 440 anytime (or after re-acquiring temp Root) to reset.\n"
                  + "· Without Root, set Developer Options → Smallest width to Cover 425 / Inner 608, or run: "));
            addBold(dMsg, ADB_RESET_DPI_CMD, ink);
            addNormal(dMsg, tr(
                    "\n· 降 DPI 后如觉得外屏通知中心偏窄，可按需开启下方「通知栏原厂宽度补偿」。",
                    "\n· Enable 'Restore Shade Width' below if Notification Shade looks narrow."));
            showFeatureConfirmDialog(
                    tr("切换双屏显示缩放（DPI）", "Change Dual-Screen Display Scale"),
                    dMsg,
                    tr("已知晓，切换", "Apply"), false,
                    () -> applyDpiSelection(target, true),
                    null);
            return;
        }
        applyDpiSelection(target, false);
    }

    private void applyDpiSelection(int target, boolean markHint) {
        if (ksuBusy) return;
        ksuBusy = true;
        SharedPreferences.Editor ed = prefs.edit().putInt("dpiPreset", target).putInt("lastTab", currentTab);
        if (markHint) ed.putBoolean("hint_dpi_shown", true);
        ed.apply();
        refresh();
        new Thread(() -> {
            KsuModuleManager.Result res = KsuModuleManager.applyNativeDpi(target);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                ksuBusy = false;
                if (!res.ok) {
                    Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                }
                refresh();
            });
        }).start();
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
        int portSteps = (ADV_MAX_PORT - ADV_MIN_PORT) / KsuModuleManager.STEP;
        portHSlider = addCompactSlider(advPanel, tr("竖屏状态栏高度（76–120 px）", "Portrait Status Bar Height (76–120 px)"), portHBadge, portSteps,
                (progress, user) -> {
                    int val = ADV_MIN_PORT + progress * KsuModuleManager.STEP;
                    if (user) {
                        int maxPad = Math.max(0, Math.max(val, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
                        int curPad = Math.min(maxPad, getSelectedPortPad());
                        if (portPadSlider != null) {
                            suppressEvents = true;
                            portPadSlider.setMax(maxPad);
                            portPadSlider.setProgress(curPad);
                            suppressEvents = false;
                        }
                        save(prefs.edit().putInt("height", val).putInt("portPad", curPad));
                    }
                },
                this::syncKsuIfNeeded);

        landHBadge = chip("", accentContainer, accent);
        int landSteps = (ADV_MAX_LAND - ADV_MIN_LAND) / KsuModuleManager.STEP;
        landHSlider = addCompactSlider(advPanel, tr("横屏状态栏高度（54–100 px）", "Landscape Status Bar Height (54–100 px)"), landHBadge, landSteps,
                (progress, user) -> {
                    int val = ADV_MIN_LAND + progress * KsuModuleManager.STEP;
                    if (user) {
                        int maxPad = Math.max(0, Math.max(val, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
                        int curPad = Math.min(maxPad, getSelectedLandPad());
                        if (landPadSlider != null) {
                            suppressEvents = true;
                            landPadSlider.setMax(maxPad);
                            landPadSlider.setProgress(curPad);
                            suppressEvents = false;
                        }
                        save(prefs.edit().putInt("landHeight", val).putInt("landPad", curPad));
                    }
                },
                this::syncKsuIfNeeded);

        portPadBadge = chip("", pillBg, ink);
        portPadSlider = addCompactSlider(advPanel, tr("竖屏时间/图标上下位置（越大越靠下）", "Portrait Icon Vertical Offset (Higher = Lower)"), portPadBadge,
                Math.max(0, getSelectedPortHeight() - 44),
                (progress, user) -> {
                    if (user) save(prefs.edit().putInt("portPad", progress).putInt("paddingDelta", progress - 58));
                }, null);

        landPadBadge = chip("", pillBg, ink);
        landPadSlider = addCompactSlider(advPanel, tr("横屏时间/图标上下位置（越大越靠下）", "Landscape Icon Vertical Offset (Higher = Lower)"), landPadBadge,
                Math.max(0, getSelectedLandHeight() - 44),
                (progress, user) -> {
                    if (user) save(prefs.edit().putInt("landPad", progress));
                }, null);

        advTip = text("", 11.5f, muted, false);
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
                SpannableStringBuilder rMsg = richText();
                addNormal(rMsg, tr("1. ", "1. "));
                addBold(rMsg, tr(
                        "必须先关闭系统自带的「隐藏手势提示线」（系统设置 → 桌面 → 系统导航方式），否则系统不会触发旋转建议；\n",
                        "You MUST keep system 'Hide full screen indicator' OFF in System Navigation settings, otherwise HyperOS won't show rotation suggestions.\n"), dangerInk);
                addNormal(rMsg, tr(
                        "2. 如需无小白条且无底部留白，请同步开启下方「隐藏手势横条」与「移除底部导航栏占位」；\n"
                      + "3. 首次启用需在 LSPosed 勾选「系统框架（android）」并软重启一次。",
                        "2. Enable 'Hide Gesture Pill' & 'Remove Bottom Nav Inset' below for a clean no-bar look.\n"
                      + "3. Ensure System Framework (android) is checked in LSPosed."));
                showFeatureConfirmDialog(
                        tr("旋转建议前置提醒", "Rotation Suggestion Prerequisite"),
                        rMsg,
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
                        "开启时勿用系统自带「隐藏手势提示线」，否则旋转建议失效",
                        "Keep system 'Hide indicator' OFF or rotation suggestion stops working"));
            } else if (scope == 1) {
                rotationHint.setText(tr(
                        "仅内屏启用 · 请关闭系统「隐藏手势提示线」，改用下方开关隐藏",
                        "Inner only · Keep system 'Hide indicator' OFF; use toggles below"));
            } else {
                rotationHint.setText(tr(
                        "内外屏启用 · 请关闭系统「隐藏手势提示线」，改用下方开关隐藏",
                        "Both screens · Keep system 'Hide indicator' OFF; use toggles below"));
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
        int maxP = Math.max(0, Math.max(getSelectedPortHeight(), KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
        int fallback = Math.max(0, Math.min(maxP, getSelectedPortHeight() - 68));
        return Math.max(0, Math.min(maxP, prefs.getInt("portPad", fallback)));
    }

    private int getSelectedLandPad() {
        int maxL = Math.max(0, Math.max(getSelectedLandHeight(), KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
        int fallback = Math.max(0, Math.min(maxL, getSelectedLandHeight() - 52));
        return Math.max(0, Math.min(maxL, prefs.getInt("landPad", fallback)));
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
        final boolean needDpiReset = getActiveDpi() != 440;
        refresh();
        new Thread(() -> {
            KsuModuleManager.Result res = KsuModuleManager.apply(
                    this, false, getSelectedPortHeight(), getSelectedLandHeight(), false, getSelectedOuterHeight());
            KsuModuleManager.Result dpiRes = null;
            if (res.ok) {
                prefs.edit()
                        .putBoolean("enabled", false)
                        .putBoolean("ksuEnabled", false)
                        .putBoolean("experimentalLayout", false)
                        .putBoolean("outerEnabled", false)
                        .putBoolean("notifWidthComp", false)
                        .putInt("dpiPreset", 440)
                        .putInt("revision", prefs.getInt("revision", 0) + 1)
                        .commit();
                try {
                    sendBroadcast(new Intent("local.foldnav.ACTION_RELOAD_SYSUI"));
                } catch (Throwable ignored) {
                }
                if (needDpiReset) {
                    dpiRes = KsuModuleManager.applyNativeDpi(440);
                }
            }
            final KsuModuleManager.Result finalDpiRes = dpiRes;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                ksuBusy = false;
                if (res.ok) {
                    ksuModuleInstalled = false;
                    ksuConfiguredPort = -1;
                    ksuConfiguredLand = -1;
                    ksuConfiguredOuterEnabled = false;
                    ksuConfiguredOuter = -1;
                    syncControlsFromState();
                    refresh();
                    if (finalDpiRes != null && !finalDpiRes.ok) {
                        Toast.makeText(this, tr(
                                "已关闭功能并卸载 KernelSU 模块，但 DPI 还原失败，请使用无 Root 还原命令",
                                "Disabled features & uninstalled KSU module, but DPI reset failed; use root-free ADB reset"),
                                Toast.LENGTH_LONG).show();
                    } else {
                        Toast.makeText(this, tr("已关闭全部功能、恢复原厂 DPI 并卸载 KernelSU 模块，软重启后生效",
                                "Disabled all features, reset DPI & uninstalled KernelSU module; soft reboot to apply"), Toast.LENGTH_LONG).show();
                    }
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
        if (legacyMountUpgradeStaged) return true;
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
                    if (legacyMountPathDetected) {
                        legacyMountPathDetected = false;
                        if (enable) legacyMountUpgradeStaged = true;
                    }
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
                ksuProbed = true;
                rootGrantedState = st.rootGranted;
                ksuAvailableState = st.ksuAvailable;
                legacyModuleInstalled = st.legacyInstalled;
                legacyMountPathDetected = st.rootGranted && st.installed && st.legacyMountPath && !legacyMountUpgradeStaged;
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
                maybePromptLegacyMountUpgrade();
            });
        }).start();
    }

    private void maybePromptLegacyMountUpgrade() {
        if (!legacyMountPathDetected || legacyMountDialogShown || ksuBusy) return;
        if (isFinishing() || isDestroyed()) return;
        legacyMountDialogShown = true;
        showLegacyMountUpgradeDialog();
    }

    private void showLegacyMountUpgradeDialog() {
        SpannableStringBuilder msg = richText();
        addNormal(msg, tr(
                "本次更新优化了内置状态栏模块的加载方式，可改善部分应用（如大疆系等）在开启状态栏收窄后可能出现闪退的情况。\n\n"
              + "点击下方「一键更新」后，再执行一次软重启即可完成升级，你当前的高度设置会完整保留。",
                "This update improves how the built-in status bar module is loaded, helping prevent crashes in certain apps (such as DJI apps).\n\n"
              + "Tap 'Update Now' below and perform one soft reboot to finish — your current height settings will be kept."));
        showFeatureConfirmDialog(
                tr("状态栏模块有一次常规更新", "Status Bar Module Update"),
                msg,
                tr("一键更新", "Update Now"), false,
                () -> applyKsuAsync(true, getSelectedPortHeight(), getSelectedLandHeight(),
                        getSelectedOuterEnabled(), getSelectedOuterHeight(), false, false),
                null);
    }

    private void syncControlsFromState() {
        suppressEvents = true;
        boolean master = isMasterEnabled();
        if (masterSwitch != null) masterSwitch.setChecked(master);
        if (rotationSwitch != null) rotationSwitch.setChecked(master && isRotationEnabled());
        if (hideSwitch != null) hideSwitch.setChecked(master && prefs.getBoolean("hide", false));
        if (clearSwitch != null) clearSwitch.setChecked(master && prefs.getBoolean("clear", false));
        if (ksuSwitch != null) ksuSwitch.setChecked(isKsuDesired());
        if (outerSwitch != null) outerSwitch.setChecked(isKsuDesired() && getSelectedOuterEnabled());
        if (notifCompSwitch != null) notifCompSwitch.setChecked(master && prefs.getBoolean("notifWidthComp", false));
        int p = getSelectedPortHeight();
        int l = getSelectedLandHeight();
        int maxP = Math.max(0, Math.max(p, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
        int maxL = Math.max(0, Math.max(l, KsuModuleManager.MIN_VISUAL_HEIGHT) - 44);
        int pp = Math.min(maxP, getSelectedPortPad());
        int lp = Math.min(maxL, getSelectedLandPad());
        if (portHSlider != null) {
            int pProg = Math.max(0, Math.min(portHSlider.getMax(), (p - ADV_MIN_PORT) / KsuModuleManager.STEP));
            portHSlider.setProgress(pProg);
        }
        if (landHSlider != null) {
            int lProg = Math.max(0, Math.min(landHSlider.getMax(), (l - ADV_MIN_LAND) / KsuModuleManager.STEP));
            landHSlider.setProgress(lProg);
        }
        if (portPadSlider != null) {
            portPadSlider.setMax(maxP);
            portPadSlider.setProgress(pp);
        }
        if (landPadSlider != null) {
            landPadSlider.setMax(maxL);
            landPadSlider.setProgress(lp);
        }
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
                tierSummaryHint.setTextColor(pending ? amberAccent : secondary);
                tierSummaryHint.setText(enMode
                        ? ("Selected: " + name + " (P " + portH + " / L " + landH + " px)"
                           + (pending ? " · Soft reboot required" : ""))
                        : ("当前：" + name + "（竖 " + portH + " / 横 " + landH + " px）"
                           + (pending ? " · 待软重启生效" : "")));
            } else {
                tierSummaryHint.setTextColor(muted);
                tierSummaryHint.setText(tr(
                        "开启上方 KernelSU 模块后即可切换档位并全局生效",
                        "Enable the KernelSU module above to apply globally"));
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
        if (advTip != null) {
            int diff = Math.abs(portH - landH);
            SpannableStringBuilder tipSb = richText();
            if (diff > 24) {
                addBold(tipSb, tr(
                        "注意：当前竖横高度差 " + diff + " px（建议 ≤ 24 px，差值过大可能导致淘宝等应用旋屏压字）。\n",
                        "Warning: Portrait/landscape diff is " + diff + " px (keep ≤ 24 px to avoid rotation overlap).\n"), dangerInk);
            }
            addNormal(tipSb, tr(
                    "改高度需软重启，改位置需重启系统界面；点上方档位可复位。",
                    "Height needs soft reboot; offset needs SystemUI restart. Tap a preset to reset."));
            advTip.setText(tipSb);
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

        int actDpi = getActiveDpi();
        if (dpiSection != null) dpiSection.setAlpha(master ? 1f : 0.42f);
        if (notifCompRow != null) notifCompRow.setAlpha(master ? 1f : 0.42f);
        if (notifCompSwitch != null) notifCompSwitch.setEnabled(master && !ksuBusy);
        for (int i = 0; i < DPI_TIERS.length; i++) {
            LinearLayout tile = dpiCards[i];
            if (tile == null) continue;
            boolean sel = (DPI_TIERS[i].dpi == actDpi);
            tile.setEnabled(master && !ksuBusy);
            if (sel) {
                tile.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor),
                        roundRect(accentContainer, 18, accent, 1.5f),
                        roundRect(0xffffffff, 18, 0, 0)));
                dpiTitles[i].setTextColor(accent);
                dpiMetrics[i].setTextColor(accent);
                dpiDescs[i].setTextColor(ink);
            } else {
                tile.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor),
                        roundRect(pillBg, 18, cardStroke, 1f),
                        roundRect(0xffffffff, 18, 0, 0)));
                dpiTitles[i].setTextColor(ink);
                dpiMetrics[i].setTextColor(secondary);
                dpiDescs[i].setTextColor(muted);
            }
            if (dpiTags[i] != null && DPI_TIERS[i].tagZh != null) {
                dpiTags[i].setBackground(roundRect(sel ? accent : cardBg, 999, 0, 0));
                dpiTags[i].setTextColor(sel ? onAccent : accent);
            }
        }
        if (dpiSummaryHint != null) {
            if (!master) {
                dpiSummaryHint.setTextColor(muted);
                dpiSummaryHint.setText(tr("请先开启「启用 FoldNav」总开关", "Enable FoldNav master switch first"));
            } else {
                dpiSummaryHint.setTextColor(secondary);
                dpiSummaryHint.setText(enMode
                        ? ("Active: " + dpiDisplayName(actDpi) + " (Inner sw " + Math.round(1672f * 160f / actDpi) + " dp · Cover sw " + Math.round(1168f * 160f / actDpi) + " dp)")
                        : ("当前生效：" + dpiDisplayName(actDpi) + "（内屏 sw " + Math.round(1672f * 160f / actDpi) + " dp · 外屏 sw " + Math.round(1168f * 160f / actDpi) + " dp）"));
            }
        }
    }

    private void save(SharedPreferences.Editor edit) {
        edit.putInt("revision", prefs.getInt("revision", 0) + 1).apply();
        try {
            sendBroadcast(new Intent("local.foldnav.ACTION_RELOAD_SYSUI"));
        } catch (Throwable ignored) {
        }
        refresh();
    }

    private boolean isPendingSysUi(long loaded) {
        if (loaded <= 0) return false;
        String appliedFp = prefs.getString("appliedFp", null);
        if (appliedFp != null) {
            return !ConfigProvider.computeSysUiFingerprint(prefs).equals(appliedFp);
        }
        return prefs.getInt("version", -1) != prefs.getInt("revision", 0);
    }

    private void setHeroPill(String label, int bg, int fg) {
        if (heroStatusPill != null) {
            heroStatusPill.setText(label);
            heroStatusPill.setBackground(roundRect(bg, 999, 0, 0));
            heroStatusPill.setTextColor(fg);
        }
        if (sidebarStatusPill != null) {
            sidebarStatusPill.setText(label);
            sidebarStatusPill.setBackground(roundRect(bg, 999, 0, 0));
            sidebarStatusPill.setTextColor(fg);
        }
    }

    private void refresh() {
        long loaded = prefs.getLong("loaded", 0);
        boolean enabled = isMasterEnabled();
        boolean pendingSysUi = isPendingSysUi(loaded);
        boolean pendingSoftReboot = needsSoftRebootForKsu();
        boolean ksuOn = isKsuDesired();
        boolean locked = isLayoutLocked();

        int targetPort = getSelectedPortHeight();
        int targetLand = getSelectedLandHeight();
        int targetPortPad = getSelectedPortPad();
        int targetLandPad = getSelectedLandPad();
        int effActiveLand = getEffectiveActiveLandRro();
        String selectedLabel = tierDisplayName(targetPort, targetLand, targetPortPad, targetLandPad);

        if (chipRotState != null) {
            boolean rotOn = enabled && isRotationEnabled();
            if (!rotOn) {
                chipRotState.setText(tr("旋转建议 关", "Rotation Off"));
                chipRotState.setTextColor(secondary);
            } else {
                chipRotState.setText(getRotationScope() == 1
                        ? tr("旋转 仅内屏", "Rot Inner")
                        : tr("旋转 全部", "Rot All"));
                chipRotState.setTextColor(accent);
            }
        }
        if (chipPillState != null) {
            boolean hideOn = enabled && prefs.getBoolean("hide", false);
            chipPillState.setText(hideOn ? tr("横条 已隐藏", "Pill Hidden") : tr("横条 显示", "Pill Shown"));
            chipPillState.setTextColor(hideOn ? accent : secondary);
        }
        if (barChipInner != null) {
            if (activePortRro > 0) {
                barChipInner.setText(enMode
                        ? ("Inner P" + activePortRro + "/L" + effActiveLand)
                        : ("内屏 竖" + activePortRro + "/横" + effActiveLand));
                barChipInner.setTextColor(accent);
            } else {
                barChipInner.setText(tr("内屏 原厂140", "Inner Stock 140"));
                barChipInner.setTextColor(secondary);
            }
        }
        if (barChipOuter != null) {
            if (activeOuterRro > 0) {
                barChipOuter.setText(enMode ? ("Cover " + activeOuterRro + " px") : ("外屏 借位" + activeOuterRro));
                barChipOuter.setTextColor(accent);
            } else {
                barChipOuter.setText(tr("外屏 原厂126", "Cover Stock 126"));
                barChipOuter.setTextColor(secondary);
            }
        }
        if (barChipDpi != null) {
            int actDpi = getActiveDpi();
            barChipDpi.setText("DPI " + actDpi);
            barChipDpi.setTextColor(actDpi != 440 ? accent : secondary);
        }

        String timeStr = loaded > 0
                ? new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(loaded))
                : "";

        hero.setBackground(fluentCardBg(cardBg, 24));
        if (ksuBusy) {
            setHeroPill(tr("● 同步中", "● Syncing"), amberContainer, amberAccent);
            heroTitle.setTextColor(ink);
            heroTitle.setText(tr("正在同步 KernelSU 模块…", "Syncing KernelSU module…"));
            heroSub.setText(tr("正在写入静态 RRO 与模块配置，请稍候", "Writing static RROs…"));
            heroActionBtn.setVisibility(View.GONE);
        } else if (!enabled) {
            if (ksuModuleInstalled) {
                setHeroPill(tr("● 待清理", "● Cleanup"), amberContainer, amberAccent);
                heroTitle.setTextColor(ink);
                heroTitle.setText(tr("已关闭 · 仍有残留 KSU 高度模块", "Disabled · KSU Module Still Installed"));
                heroSub.setText(tr("请先卸载残留模块，再软重启恢复原厂",
                        "Uninstall residual RRO module first, then soft reboot."));
                heroActionBtn.setVisibility(View.VISIBLE);
                heroActionBtn.setText(tr("卸载残留高度模块", "Uninstall Residual RRO Module"));
                heroActionBtn.setBackground(roundRect(dangerInk, 999, 0, 0));
                heroActionBtn.setTextColor(0xffffffff);
                heroActionBtn.setOnClickListener(v -> disableAllAndUninstallKsu());
            } else if (pendingSoftReboot) {
                setHeroPill(tr("● 待软重启", "● Soft Reboot"), amberContainer, amberAccent);
                heroTitle.setTextColor(ink);
                heroTitle.setText(tr("已关闭 · 待软重启恢复原厂", "Disabled · Soft Reboot to Restore"));
                heroSub.setText(tr("总开关已关闭且 KSU 模块已卸载，软重启后恢复原厂",
                        "Master switch off & KSU RRO uninstalled; soft reboot to restore stock"));
                heroActionBtn.setVisibility(View.VISIBLE);
                heroActionBtn.setText(tr("立即软重启恢复原厂", "Soft Reboot to Restore"));
                heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
                heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
                heroActionBtn.setOnClickListener(v -> confirmRestart(true));
            } else if (loaded > 0 && pendingSysUi) {
                setHeroPill(tr("● 待应用", "● Pending"), amberContainer, amberAccent);
                heroTitle.setTextColor(ink);
                heroTitle.setText(tr("已关闭 · 待重启系统界面", "Disabled · Restart SystemUI"));
                heroSub.setText(tr("总开关已关闭，重启系统界面后恢复原厂",
                        "Master switch is off; restart SystemUI to apply"));
                heroActionBtn.setVisibility(View.VISIBLE);
                heroActionBtn.setText(tr("重启系统界面生效", "Restart SystemUI"));
                heroActionBtn.setBackground(roundRect(pillBg, 999, 0, 0));
                heroActionBtn.setTextColor(ink);
                heroActionBtn.setOnClickListener(v -> confirmRestart(false));
            } else {
                setHeroPill(tr("○ 未启用", "○ Inactive"), pillBg, secondary);
                heroTitle.setTextColor(ink);
                heroTitle.setText(tr("FoldNav 未启用", "FoldNav Inactive"));
                heroSub.setText(tr("所有功能默认关闭，开启下方「启用 FoldNav」即可按需使用",
                        "All features default to OFF. Turn on 'Enable FoldNav' below."));
                heroActionBtn.setVisibility(View.GONE);
            }
        } else if (pendingSoftReboot) {
            setHeroPill(tr("● 待软重启", "● Soft Reboot"), amberContainer, amberAccent);
            heroTitle.setTextColor(ink);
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
            if (legacyMountUpgradeStaged && curText.equals(tgtText)) {
                heroTitle.setText(tr("状态栏模块已更新", "Status Bar Module Updated"));
                heroSub.setText(tr("已完成兼容升级，执行一次软重启即可生效（原高度设置已保留）",
                        "Compatibility update ready · Soft reboot once to apply (heights preserved)"));
            } else {
                heroTitle.setText(enMode
                        ? ("Switched to " + selectedLabel)
                        : ("已切换至" + selectedLabel));
                heroSub.setText(enMode
                        ? ("Active " + curText + " → Target " + tgtText + " · Soft reboot to apply")
                        : ("当前生效 " + curText + " → 目标 " + tgtText + " · 软重启全局对齐"));
            }
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText(tr("立即软重启生效", "Soft Reboot Now"));
            heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            heroActionBtn.setOnClickListener(v -> confirmRestart(true));
        } else if (loaded == 0) {
            setHeroPill(tr("○ 等待注入", "○ Waiting"), pillBg, secondary);
            heroTitle.setTextColor(ink);
            heroTitle.setText(tr("等待系统界面读取", "Waiting for SystemUI"));
            heroSub.setText(tr("请在 LSPosed 勾选「系统界面」与「系统框架」后重启系统界面",
                    "Enable SystemUI & Framework in LSPosed, then restart SystemUI"));
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText(tr("重启系统界面", "Restart SystemUI"));
            heroActionBtn.setBackground(roundRect(accent, 999, 0, 0));
            heroActionBtn.setTextColor(onAccent);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else if (pendingSysUi) {
            setHeroPill(tr("● 待应用", "● Pending"), amberContainer, amberAccent);
            heroTitle.setTextColor(ink);
            heroTitle.setText(tr("设置已修改 · 重启系统界面生效", "Changes Pending · Restart SystemUI"));
            heroSub.setText(enMode
                    ? ("Last synced " + timeStr + " · Revert toggle to cancel")
                    : ("上次同步 " + timeStr + " · 点回原状态可自动回撤"));
            heroActionBtn.setVisibility(View.VISIBLE);
            heroActionBtn.setText(tr("重启系统界面生效", "Restart SystemUI"));
            heroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            heroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            heroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else {
            setHeroPill(tr("● 已生效", "● Active"), accentContainer, accent);
            heroTitle.setTextColor(ink);
            heroTitle.setText(isRotationEnabled()
                    ? tr("导航与旋转已生效", "Navigation & Rotation Active")
                    : tr("手势导航已生效", "Gesture Navigation Active"));
            heroSub.setText(tr("系统界面上次读取 ", "Last synced ") + timeStr);
            heroActionBtn.setVisibility(View.GONE);
        }

        if (masterSwitch != null) masterSwitch.setEnabled(!ksuBusy);
        float childAlpha = enabled ? 1f : 0.42f;
        if (rotationSection != null) rotationSection.setAlpha(childAlpha);
        if (hideRow != null) hideRow.setAlpha(childAlpha);
        if (clearRow != null) clearRow.setAlpha(childAlpha);
        if (hideSwitch != null) hideSwitch.setEnabled(enabled && !ksuBusy);
        if (clearSwitch != null) clearSwitch.setEnabled(enabled && !ksuBusy);
        if (pageBodies[1] != null) pageBodies[1].setAlpha(childAlpha);
        if (ksuSwitch != null) ksuSwitch.setEnabled(enabled && !ksuBusy);
        updateRotationUI();
        if (ksuDesc != null) {
            if (ksuBusy) {
                ksuDesc.setText(tr("正在部署 KernelSU 静态 RRO 模块…", "Deploying KernelSU static RROs…"));
            } else if (ksuOn) {
                ksuDesc.setText(tr(
                        "已托管内屏与可选外屏静态 RRO · 自动对齐挖孔安全区与超级岛",
                        "Managed static RROs · Auto-syncs cutout safe inset & Super Island"));
            } else {
                ksuDesc.setText(tr(
                        "开启后可全局压缩所有应用顶部状态栏占用（原厂 140 px）",
                        "Enable to shrink top status bar inset globally across all apps"));
            }
        }

        updateBarHeroCard(enabled, pendingSoftReboot, pendingSysUi, loaded, ksuOn, selectedLabel, targetPort, targetLand, effActiveLand);
        updateEnvironmentBanner();
        updateSettingsDiagnostics(loaded, timeStr);
        updateTabUI();
        updateVisualState();
        invalidateBlurOverlays();
    }

    private void updateBarHeroCard(boolean enabled, boolean pendingSoftReboot, boolean pendingSysUi, long loaded, boolean ksuOn,
                                   String selectedLabel, int targetPort, int targetLand, int effActiveLand) {
        if (barHero == null || barHeroPill == null) return;
        barHero.setBackground(fluentCardBg(cardBg, 24));
        if (ksuBusy) {
            barHeroPill.setText(tr("● 同步中", "● Syncing"));
            barHeroPill.setBackground(roundRect(amberContainer, 999, 0, 0));
            barHeroPill.setTextColor(amberAccent);
            barHeroTitle.setText(tr("正在同步 KernelSU 模块…", "Syncing KernelSU…"));
            barHeroSub.setText(tr("正在写入静态 RRO 与模块配置", "Writing static RROs…"));
            barHeroActionBtn.setVisibility(View.GONE);
        } else if (!enabled) {
            barHeroPill.setText(tr("○ 未启用", "○ Off"));
            barHeroPill.setBackground(roundRect(pillBg, 999, 0, 0));
            barHeroPill.setTextColor(secondary);
            barHeroTitle.setText(tr("请先在「导航」开启总开关", "Enable Master Switch First"));
            barHeroSub.setText(activePortRro > 0
                    ? tr("当前系统仍有旧 RRO 生效，请按提示卸载并软重启", "Old RRO still active; uninstall & soft reboot.")
                    : tr("开启总开关后可自定义状态栏高度与双屏显示缩放", "Turn on master switch to customize display settings."));
            barHeroActionBtn.setVisibility(View.GONE);
        } else if (pendingSoftReboot) {
            boolean outerWant = ksuOn && getSelectedOuterEnabled();
            int targetOuter = getSelectedOuterHeight();
            String curOuterSuffix = activeOuterRro > 0
                    ? (enMode ? ("/C" + activeOuterRro) : ("/外" + activeOuterRro))
                    : (outerWant ? (enMode ? "/C126" : "/外126") : "");
            String tgtOuterSuffix = outerWant
                    ? (enMode ? ("/C" + targetOuter) : ("/外" + targetOuter))
                    : (activeOuterRro > 0 ? (enMode ? "/C126" : "/外126") : "");
            String curText = activePortRro > 0
                    ? (enMode ? ("P" + activePortRro + "/L" + effActiveLand + curOuterSuffix)
                              : ("竖" + activePortRro + "/横" + effActiveLand + curOuterSuffix))
                    : tr("原厂 140", "Stock 140");
            String tgtText = ksuOn
                    ? (enMode ? ("P" + targetPort + "/L" + targetLand + tgtOuterSuffix)
                              : ("竖" + targetPort + "/横" + targetLand + tgtOuterSuffix))
                    : tr("原厂 140", "Stock 140");
            barHeroPill.setText(tr("● 待软重启", "● Soft Reboot"));
            barHeroPill.setBackground(roundRect(amberContainer, 999, 0, 0));
            barHeroPill.setTextColor(amberAccent);
            if (legacyMountUpgradeStaged && curText.equals(tgtText)) {
                barHeroTitle.setText(tr("状态栏模块已更新", "Status Bar Module Updated"));
                barHeroSub.setText(tr("已完成兼容升级，软重启一次即可生效", "Compatibility update ready · Soft reboot once to apply"));
            } else {
                barHeroTitle.setText(ksuOn
                        ? (enMode ? ("Target · " + selectedLabel) : ("目标 · " + selectedLabel))
                        : tr("目标 · 恢复原厂高度", "Target · Stock Height"));
                barHeroSub.setText(enMode
                        ? ("Active " + curText + " → " + tgtText + " px · Soft reboot to apply")
                        : ("当前 " + curText + " → 目标 " + tgtText + " px · 软重启全局生效"));
            }
            barHeroActionBtn.setVisibility(View.VISIBLE);
            barHeroActionBtn.setText(tr("立即软重启生效", "Soft Reboot Now"));
            barHeroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            barHeroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            barHeroActionBtn.setOnClickListener(v -> confirmRestart(true));
        } else if (loaded > 0 && pendingSysUi) {
            barHeroPill.setText(tr("● 待应用", "● Pending"));
            barHeroPill.setBackground(roundRect(amberContainer, 999, 0, 0));
            barHeroPill.setTextColor(amberAccent);
            barHeroTitle.setText(tr("设置已修改 · 重启系统界面生效", "Changes Pending · Restart SystemUI"));
            barHeroSub.setText(tr("通知栏宽度补偿或文字位置微调已变更 · 点回原状态可自动回撤",
                    "Shade width or icon offset changed · Revert toggle to cancel"));
            barHeroActionBtn.setVisibility(View.VISIBLE);
            barHeroActionBtn.setText(tr("重启系统界面生效", "Restart SystemUI"));
            barHeroActionBtn.setBackground(roundRect(amberAccent, 999, 0, 0));
            barHeroActionBtn.setTextColor(dark ? 0xff1c1200 : 0xffffffff);
            barHeroActionBtn.setOnClickListener(v -> confirmRestart(false));
        } else if (activePortRro > 0 || getActiveDpi() != 440) {
            int actDpi = getActiveDpi();
            barHeroPill.setText(tr("● 已生效", "● Active"));
            barHeroPill.setBackground(roundRect(accentContainer, 999, 0, 0));
            barHeroPill.setTextColor(accent);
            if (activePortRro > 0) {
                String outerActive = activeOuterRro > 0
                        ? (enMode ? (" · C " + activeOuterRro) : (" · 外 " + activeOuterRro))
                        : "";
                String dpiSuffix = actDpi != 440 ? (" · " + actDpi + " dpi") : "";
                barHeroTitle.setText(enMode
                        ? (selectedLabel + " · P " + activePortRro + "/L " + effActiveLand + outerActive + dpiSuffix)
                        : (selectedLabel + " · 竖 " + activePortRro + "/横 " + effActiveLand + outerActive + dpiSuffix));
                barHeroSub.setText(activeOuterRro > 0
                        ? tr("内屏、外屏借位 RRO 与双屏显示缩放均已生效", "Inner/cover RROs & display scale active")
                        : tr("内屏静态 RRO 已生效 · 外屏状态栏维持原厂 126 px", "Inner RRO active · Cover bar at stock 126 px"));
            } else {
                barHeroTitle.setText(tr("双屏显示缩放 · ", "Dual-Screen Scale · ") + dpiDisplayName(actDpi));
                barHeroSub.setText(tr("系统原生 DPI 已对内外屏生效 · 状态栏维持原厂高度",
                        "Native dual-screen DPI active · Stock bar height"));
            }
            barHeroActionBtn.setVisibility(View.GONE);
        } else {
            barHeroPill.setText(tr("○ 未开启", "○ Stock"));
            barHeroPill.setBackground(roundRect(pillBg, 999, 0, 0));
            barHeroPill.setTextColor(secondary);
            barHeroTitle.setText(tr("原厂显示参数", "Stock Display Settings"));
            barHeroSub.setText(tr("可按需开启状态栏收窄（KernelSU RRO）或双屏 DPI 缩放",
                    "Enable status bar RRO or dual-screen DPI scale below"));
            barHeroActionBtn.setVisibility(View.GONE);
        }
    }

    private void invalidateBlurOverlays() {
        if (topProgressiveBlur != null) topProgressiveBlur.invalidate();
        if (bottomCapsuleBlur != null && bottomCapsule != null && bottomCapsule.getVisibility() == View.VISIBLE) {
            bottomCapsuleBlur.invalidate();
        }
        if (innerTopPillBlur != null && innerTopPill != null && innerTopPill.getVisibility() == View.VISIBLE) {
            innerTopPillBlur.invalidate();
        }
        if (innerSidebarBlur != null && innerSidebar != null && innerSidebar.getVisibility() == View.VISIBLE) {
            innerSidebarBlur.invalidate();
        }
    }

    private void updateSettingsDiagnostics(long loaded, String timeStr) {
        if (envValSysUi == null) return;
        if (loaded > 0) {
            envValSysUi.setText(tr("● 已注入 · ", "● Active · ") + timeStr);
            envValSysUi.setTextColor(accent);
        } else {
            envValSysUi.setText(tr("○ 未注入", "○ Not Loaded"));
            envValSysUi.setTextColor(amberAccent);
        }
        boolean fwMismatch = (activePortRro > 0 && activePortRro < 140 && lastPortraitCutoutTop > activePortRro)
                || (activeOuterRro > 0 && activeOuterRro < 126 && lastOuterCutoutTop > activeOuterRro);
        envValFw.setText(fwMismatch ? tr("! 挖孔未同步", "! Not Synced") : tr("● 正常", "● Ready"));
        envValFw.setTextColor(fwMismatch ? amberAccent : accent);

        if (!ksuProbed) {
            envValKsu.setText(tr("检测中…", "Checking…"));
            envValKsu.setTextColor(secondary);
        } else if (rootGrantedState && ksuAvailableState) {
            envValKsu.setText(legacyModuleInstalled
                    ? tr("● 可用（含旧模块）", "● Ready (Legacy)")
                    : tr("● 可用", "● Available"));
            envValKsu.setTextColor(legacyModuleInstalled ? amberAccent : accent);
        } else {
            envValKsu.setText(!rootGrantedState ? tr("○ 未授权 Root", "○ No Root") : tr("○ 无 ksud", "○ No ksud"));
            envValKsu.setTextColor(secondary);
        }

        boolean pillHidden = isSystemGestureLineHidden();
        envValPill.setText(pillHidden ? tr("! 已开启（影响旋转建议）", "! Hidden (Blocks Rotation)") : tr("● 已关闭（正常）", "● Off (OK)"));
        envValPill.setTextColor(pillHidden ? amberAccent : accent);
    }

    private boolean isSystemGestureLineHidden() {
        try {
            return android.provider.Settings.Global.getInt(getContentResolver(), "hide_gesture_line", 0) == 1;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void updateEnvironmentBanner() {
        if (envBanner == null || envBannerText == null) return;
        boolean master = isMasterEnabled();
        String warn = null;
        boolean warnOpensLegacyUpgrade = false;
        if (legacyMountPathDetected) {
            warn = tr("状态栏模块有兼容性更新：可改善部分应用（如大疆系）闪退，点此即可一键更新（保留原档位，无需输命令）。",
                      "Status bar module update available (improves app compatibility). Tap here to update in one tap.");
            warnOpensLegacyUpgrade = true;
        } else if (master && isRotationEnabled() && isSystemGestureLineHidden()) {
            warn = tr("环境提示：系统「隐藏手势提示线」已开启，旋转建议无法弹出；请前往 系统设置 → 桌面 → 系统导航方式 关闭。",
                      "Warning: System 'Hide full screen indicator' is ON. Turn it OFF in System Navigation for rotation suggestions.");
        } else if (master && ((activePortRro > 0 && activePortRro < 140 && lastPortraitCutoutTop > activePortRro)
                || (activeOuterRro > 0 && activeOuterRro < 126 && lastOuterCutoutTop > activeOuterRro))) {
            warn = tr("环境提示：检测到竖屏挖孔避让未同步，请在 LSPosed 勾选「系统框架（android）」并软重启。",
                      "Warning: Portrait cutout inset not synced. Enable System Framework (android) in LSPosed and soft reboot.");
        } else if (ksuProbed && legacyModuleInstalled) {
            warn = tr("环境提示：检测到旧版独立模块 foldnav_innerbar_110，切换任意档位即可自动升级为统一托管。",
                      "Note: Legacy module foldnav_innerbar_110 detected. Pick any tier to migrate automatically.");
        } else if (ksuProbed && !rootGrantedState && getActiveDpi() != 440) {
            warn = tr("DPI 提醒：当前系统 DPI 为 " + getActiveDpi() + "，但设备未授权 Root；原生 DPI 不会随硬重启自动恢复，可在「显示」页一键复制无 Root 的 ADB 还原命令。",
                      "DPI Notice: Active DPI is " + getActiveDpi() + " without Root. Native DPI persists across reboots; copy the root-free ADB reset command in Display.");
        } else if (ksuProbed && currentTab == 1 && (!rootGrantedState || !ksuAvailableState)) {
            warn = !rootGrantedState
                    ? tr("环境提示：未获取 Root 授权，全局状态栏 RRO 不可用（纯 LSPosed 导航与旋转功能不受影响）。",
                         "Note: Root not granted; global RRO unavailable (LSPosed navigation & rotation still work).")
                    : tr("环境提示：未检测到 KernelSU（/data/adb/ksud），全局状态栏 RRO 不可用。",
                         "Note: KernelSU (/data/adb/ksud) not detected; global RRO unavailable.");
        }
        if (warn != null) {
            envBannerText.setText(warn);
            envBanner.setVisibility(View.VISIBLE);
            envBanner.setClickable(warnOpensLegacyUpgrade);
            envBanner.setFocusable(warnOpensLegacyUpgrade);
            envBanner.setOnClickListener(warnOpensLegacyUpgrade ? (v -> showLegacyMountUpgradeDialog()) : null);
        } else {
            envBanner.setVisibility(View.GONE);
            envBanner.setOnClickListener(null);
        }
    }

    private void selectTab(int index) {
        if (index < 0 || index > 2) return;
        currentTab = index;
        if (pager != null) pager.setCurrentPage(index, true);
        animateCapsuleCompact(false);
        updateTabUI();
        updateEnvironmentBanner();
    }

    private void updateGlidingPills(float offset) {
        currentPageOffset = Math.max(0f, Math.min(2f, offset));
        if (bottomActivePill != null && bottomCapsule != null) {
            int innerW = bottomCapsule.getWidth() - dp(8);
            if (innerW > 0) {
                float slotW = innerW / 3f;
                ViewGroup.LayoutParams lp = bottomActivePill.getLayoutParams();
                int targetW = Math.round(slotW);
                if (lp.width != targetW) {
                    lp.width = targetW;
                    bottomActivePill.setLayoutParams(lp);
                }
                bottomActivePill.setTranslationX(slotW * currentPageOffset);
            }
        }
        if (topActivePill != null && topTabsContainer != null) {
            int innerW = topTabsContainer.getWidth();
            if (innerW > 0) {
                float slotW = innerW / 3f;
                ViewGroup.LayoutParams lp = topActivePill.getLayoutParams();
                int targetW = Math.round(slotW);
                if (lp.width != targetW) {
                    lp.width = targetW;
                    topActivePill.setLayoutParams(lp);
                }
                topActivePill.setTranslationX(slotW * currentPageOffset);
            }
        }
    }

    private void animateCapsuleCompact(boolean compact) {
        if (isWideLayout || bottomCapsule == null) return;
        if (capsuleCompact == compact) return;
        capsuleCompact = compact;
        if (capsuleAnim != null) capsuleAnim.cancel();
        capsuleAnim = ValueAnimator.ofFloat(compactProgress, compact ? 1f : 0f);
        capsuleAnim.setDuration(220);
        capsuleAnim.setInterpolator(new DecelerateInterpolator(1.4f));
        capsuleAnim.addUpdateListener(a -> {
            compactProgress = (float) a.getAnimatedValue();
            applyCapsuleMorph();
        });
        capsuleAnim.start();
    }

    private void applyCapsuleMorph() {
        if (bottomCapsule == null) return;
        float p = compactProgress;
        int w = Math.round(dp(288) + (dp(198) - dp(288)) * p);
        int h = Math.round(dp(54) + (dp(40) - dp(54)) * p);
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bottomCapsule.getLayoutParams();
        if (lp.width != w || lp.height != h) {
            lp.width = w;
            lp.height = h;
            bottomCapsule.setLayoutParams(lp);
        }
        float labelAlpha = Math.max(0f, Math.min(1f, 1f - p * 1.9f));
        int labelH = Math.round(dp(13) * (1f - p));
        for (int i = 0; i < 3; i++) {
            if (tabLabelsViews[i] != null) {
                tabLabelsViews[i].setAlpha(labelAlpha);
                ViewGroup.LayoutParams tlp = tabLabelsViews[i].getLayoutParams();
                tlp.height = labelH;
                tabLabelsViews[i].setLayoutParams(tlp);
            }
        }
        bottomCapsule.post(() -> {
            updateGlidingPills(currentPageOffset);
            invalidateBlurOverlays();
        });
    }

    private void setSidebarExpanded(boolean expand) {
        if (!isWideLayout || sidebarExpanded == expand) return;
        sidebarExpanded = expand;
        if (sidebarAnim != null) sidebarAnim.cancel();
        sidebarAnim = ValueAnimator.ofFloat(sidebarProgress, expand ? 1f : 0f);
        sidebarAnim.setDuration(240);
        sidebarAnim.setInterpolator(new DecelerateInterpolator(1.5f));
        sidebarAnim.addUpdateListener(a -> {
            sidebarProgress = (float) a.getAnimatedValue();
            applySidebarProgress();
        });
        sidebarAnim.start();
    }

    private void applySidebarProgress() {
        if (!isWideLayout) return;
        float p = sidebarProgress;
        int sbW = dp(196);
        int sbGap = dp(14);
        if (innerSidebar != null) {
            innerSidebar.setVisibility(p > 0.01f ? View.VISIBLE : View.INVISIBLE);
            innerSidebar.setTranslationX(-(sbW + sbGap) * (1f - p));
            innerSidebar.setAlpha(Math.min(1f, p * 1.4f));
        }
        if (innerTopPill != null) {
            float pillAlpha = Math.max(0f, Math.min(1f, 1f - p * 1.65f));
            innerTopPill.setAlpha(pillAlpha);
            innerTopPill.setVisibility(pillAlpha > 0.02f ? View.VISIBLE : View.INVISIBLE);
        }
        if (sidebarRightHeader != null) {
            float hdrAlpha = Math.max(0f, Math.min(1f, (p - 0.35f) / 0.65f));
            sidebarRightHeader.setAlpha(hdrAlpha);
            sidebarRightHeader.setTranslationX(dp(12) * (1f - p));
            sidebarRightHeader.setVisibility(hdrAlpha > 0.02f ? View.VISIBLE : View.INVISIBLE);
        }
        if (pager != null) {
            int startMargin = Math.round((sbW + sbGap) * p);
            FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) pager.getLayoutParams();
            if (plp.leftMargin != startMargin) {
                plp.leftMargin = startMargin;
                pager.setLayoutParams(plp);
            }
        }
        invalidateBlurOverlays();
    }

    private void applyAdaptiveChrome(boolean wide) {
        boolean changed = (wide != isWideLayout);
        isWideLayout = wide;
        if (bottomCapsule != null) bottomCapsule.setVisibility(wide ? View.GONE : View.VISIBLE);
        if (coverHeader != null) coverHeader.setVisibility(wide ? View.GONE : View.VISIBLE);
        if (innerTopPill != null) {
            if (wide) {
                applySidebarProgress();
            } else {
                innerTopPill.setVisibility(View.GONE);
            }
        }
        if (innerSidebar != null && !wide) {
            sidebarExpanded = false;
            sidebarProgress = 0f;
            innerSidebar.setVisibility(View.GONE);
            if (sidebarRightHeader != null) sidebarRightHeader.setVisibility(View.GONE);
            if (pager != null) {
                FrameLayout.LayoutParams plp = (FrameLayout.LayoutParams) pager.getLayoutParams();
                if (plp.leftMargin != 0) {
                    plp.leftMargin = 0;
                    pager.setLayoutParams(plp);
                }
            }
        }
        if (changed && !wide) {
            capsuleCompact = false;
            compactProgress = 0f;
            applyCapsuleMorph();
        }
        if (rootLayout != null) {
            rootLayout.post(() -> {
                updateGlidingPills(currentPageOffset);
                invalidateBlurOverlays();
            });
        }
    }

    private void updateTabUI() {
        for (int i = 0; i < 3; i++) {
            boolean sel = (i == currentTab);
            if (tabIcons[i] != null) tabIcons[i].setColorFilter(sel ? accent : secondary);
            if (tabLabelsViews[i] != null) tabLabelsViews[i].setTextColor(sel ? accent : secondary);
            if (topTabViews[i] != null) topTabViews[i].setTextColor(sel ? accent : secondary);
            if (sidebarRows[i] != null) {
                sidebarRows[i].setBackground(sel
                        ? roundRect(accentContainer, 14, 0, 0)
                        : new RippleDrawable(ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 14, 0, 0)));
                sidebarIcons[i].setColorFilter(sel ? accent : secondary);
                sidebarLabels[i].setTextColor(sel ? accent : ink);
            }
        }
        updateSidebarRightHeaderText();
        updateGlidingPills(currentPageOffset);
    }

    private void updateSidebarRightHeaderText() {
        if (sidebarPageTitle == null || sidebarPageHint == null) return;
        if (currentTab == 0) {
            sidebarPageTitle.setText(tr("导航与旋转", "Navigation"));
            sidebarPageHint.setText(tr("旋转建议 · 手势横条 · 底栏占位", "Rotation · Gesture pill · Bottom inset"));
        } else if (currentTab == 1) {
            sidebarPageTitle.setText(tr("显示与状态栏", "Display & Bar"));
            sidebarPageHint.setText(tr("状态栏收窄 · 双屏显示缩放 DPI", "Status bar RRO · Dual-screen DPI"));
        } else {
            sidebarPageTitle.setText(tr("设置与环境", "Settings"));
            sidebarPageHint.setText(tr("外观配色 · 运行自检 · 一键还原", "Appearance · Diagnostics · Restore"));
        }
    }

    private void maybeRunAutoUpdateCheck() {
        if (!prefs.getBoolean("autoUpdateCheck", true)) return;
        long now = System.currentTimeMillis();
        long last = prefs.getLong("lastAutoUpdateCheckMs", 0L);
        if (now - last < 24L * 3600_000L) return;
        prefs.edit().putLong("lastAutoUpdateCheckMs", now).apply();
        final boolean isEn = enMode;
        new Thread(() -> {
            UpdateChecker.CheckResult res = UpdateChecker.check(this, isEn);
            if (res.ok && res.hasUpdate) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    pendingUpdateResult = res;
                    if (updateBanner != null && updateBannerText != null) {
                        updateBannerText.setText(enMode
                                ? ("New version v" + res.latestVersion + " available · Tap for changelog & download")
                                : ("发现新版本 v" + res.latestVersion + " · 点击查看更新内容与大陆镜像下载"));
                        updateBanner.setVisibility(View.VISIBLE);
                    }
                });
            }
        }).start();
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

    private TextView addDiagRow(LinearLayout table, String key) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(14), dp(9), dp(14), dp(9));
        TextView k = text(key, 13f, secondary, false);
        TextView v = text("--", 13f, ink, true);
        v.setGravity(Gravity.END);
        row.addView(k, new LinearLayout.LayoutParams(0, -2, 1f));
        row.addView(v, new LinearLayout.LayoutParams(-2, -2));
        table.addView(row, -1, -2);
        return v;
    }

    private void buildInlineSettingsPage(LinearLayout container) {
        // Card A: Appearance & Language
        LinearLayout appCard = card(container, tr("外观与语言", "Appearance & Language"));
        LinearLayout appBody = new LinearLayout(this);
        appBody.setOrientation(LinearLayout.VERTICAL);
        appBody.setPadding(dp(20), dp(4), dp(20), dp(12));

        appBody.addView(text(tr("主题模式", "Theme"), 13f, secondary, true));
        String[] themeLabels = enMode
                ? new String[]{"System", "Light", "Dark"}
                : new String[]{"跟随系统", "浅色", "深色"};
        LinearLayout.LayoutParams s1 = new LinearLayout.LayoutParams(-1, -2);
        s1.topMargin = dp(8);
        appBody.addView(makeDialogSegmented(themeLabels, themeMode, newMode -> {
            prefs.edit().putInt("themeMode", newMode).putInt("lastTab", 2).apply();
            recreate();
        }), s1);

        TextView colorLabel = text(tr("主题配色", "Accent Palette"), 13f, secondary, true);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(-1, -2);
        clp.topMargin = dp(14);
        appBody.addView(colorLabel, clp);

        String[] paletteNames = enMode
                ? new String[]{"Emerald", "Azure", "Violet", "Amber", "Rose", "Slate"}
                : new String[]{"翡翠青", "晴空蓝", "鸢尾紫", "暖曦橙", "绯樱粉", "石墨灰"};
        int[] swatches = dark
                ? new int[]{0xff34d399, 0xff60b8ff, 0xffa78bfa, 0xfffcd377, 0xfff4729e, 0xffcbd5e1}
                : new int[]{0xff0d8a6a, 0xff0078d4, 0xff5b4cd6, 0xffc45f12, 0xffbe3464, 0xff3b4759};
        LinearLayout paletteGrid = new LinearLayout(this);
        paletteGrid.setOrientation(LinearLayout.VERTICAL);
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            if (r > 0) rlp.topMargin = dp(8);
            for (int c = 0; c < 3; c++) {
                final int idx = r * 3 + c;
                boolean sel = (idx == accentMode);
                LinearLayout pill = new LinearLayout(this);
                pill.setOrientation(LinearLayout.HORIZONTAL);
                pill.setGravity(Gravity.CENTER);
                pill.setPadding(dp(8), dp(10), dp(8), dp(10));
                pill.setBackground(roundRect(sel ? accentContainer : pillBg, 14, sel ? accent : 0, sel ? 1.2f : 0));
                pill.setClickable(true);
                pill.setFocusable(true);
                View dot = new View(this);
                dot.setBackground(roundRect(swatches[idx], 999, 0, 0));
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(dp(10), dp(10));
                dlp.rightMargin = dp(6);
                pill.addView(dot, dlp);
                pill.addView(text(paletteNames[idx], 12.5f, sel ? accent : secondary, true));
                pill.setOnClickListener(v -> {
                    if (idx == accentMode) return;
                    prefs.edit().putInt("accentMode", idx).putInt("lastTab", 2).apply();
                    recreate();
                });
                LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(0, -2, 1f);
                if (c > 0) plp.leftMargin = dp(8);
                row.addView(pill, plp);
            }
            paletteGrid.addView(row, rlp);
        }
        LinearLayout.LayoutParams cslp = new LinearLayout.LayoutParams(-1, -2);
        cslp.topMargin = dp(8);
        appBody.addView(paletteGrid, cslp);

        TextView langLabel = text(tr("显示语言", "Language"), 13f, secondary, true);
        LinearLayout.LayoutParams t2 = new LinearLayout.LayoutParams(-1, -2);
        t2.topMargin = dp(14);
        appBody.addView(langLabel, t2);
        String[] langLabels = new String[]{tr("跟随系统", "System"), "简体中文", "English"};
        LinearLayout.LayoutParams s2 = new LinearLayout.LayoutParams(-1, -2);
        s2.topMargin = dp(8);
        appBody.addView(makeDialogSegmented(langLabels, langMode, newMode -> {
            prefs.edit().putInt("langMode", newMode).putInt("lastTab", 2).apply();
            recreate();
        }), s2);
        appCard.addView(appBody, -1, -2);

        // Card B: Environment Diagnostics (FluentWoL recessed parameter table)
        LinearLayout envCard = card(container, tr("运行环境自检", "Environment Diagnostics"));
        LinearLayout table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        table.setBackground(roundRect(pillBg, 16, 0, 0));
        table.setPadding(0, dp(4), 0, dp(4));
        envValSysUi = addDiagRow(table, tr("LSPosed 系统界面", "LSPosed SystemUI"));
        envValFw = addDiagRow(table, tr("LSPosed 系统框架", "LSPosed Framework"));
        envValKsu = addDiagRow(table, "KernelSU / Root");
        envValPill = addDiagRow(table, tr("系统手势提示线", "System Gesture Pill"));
        envValScreen = addDiagRow(table, tr("当前屏幕", "Current Display"));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-1, -2);
        tlp.setMargins(dp(16), dp(2), dp(16), dp(8));
        envCard.addView(table, tlp);

        // Card C: Updates & Maintenance
        LinearLayout maintCard = card(container, tr("更新与维护", "Updates & Maintenance"));
        LinearLayout maintBody = new LinearLayout(this);
        maintBody.setOrientation(LinearLayout.VERTICAL);
        maintBody.setPadding(dp(16), 0, dp(16), dp(6));

        LinearLayout autoUpdRow = new LinearLayout(this);
        autoUpdRow.setOrientation(LinearLayout.HORIZONTAL);
        autoUpdRow.setGravity(Gravity.CENTER_VERTICAL);
        autoUpdRow.setPadding(dp(4), dp(10), dp(2), dp(10));
        LinearLayout autoUpdTexts = new LinearLayout(this);
        autoUpdTexts.setOrientation(LinearLayout.VERTICAL);
        autoUpdTexts.addView(text(tr("打开应用时自动检查更新", "Auto-Check Updates on Launch"), 15f, ink, true));
        TextView autoSub = text(tr("仅打开应用时检测（每 24 小时最多一次）", "Checked on app launch only (at most once every 24h)"), 12f, secondary, false);
        LinearLayout.LayoutParams aslp = new LinearLayout.LayoutParams(-1, -2);
        aslp.topMargin = dp(2);
        autoUpdTexts.addView(autoSub, aslp);
        Switch autoSw = modernSwitch(prefs.getBoolean("autoUpdateCheck", true));
        autoSw.setOnCheckedChangeListener((v, ch) -> prefs.edit().putBoolean("autoUpdateCheck", ch).apply());
        LinearLayout.LayoutParams atlp = new LinearLayout.LayoutParams(0, -2, 1f);
        atlp.rightMargin = dp(10);
        autoUpdRow.addView(autoUpdTexts, atlp);
        autoUpdRow.addView(autoSw, new LinearLayout.LayoutParams(-2, -2));
        autoUpdRow.setOnClickListener(v -> autoSw.toggle());
        maintBody.addView(autoUpdRow, -1, -2);

        settingsUpdateBadge = chip(checkingUpdate ? tr("检测中…", "Checking…") : tr("检查", "Check"),
                checkingUpdate ? amberContainer : accentContainer,
                checkingUpdate ? amberAccent : accent);
        maintBody.addView(makeSettingsActionRow(
                tr("立即检查更新", "Check for Updates Now"),
                tr("大陆直连 CDN 优先 · 自动回退 GitHub", "China CDN first · GitHub fallback"),
                settingsUpdateBadge, true, this::triggerUpdateCheck), -1, -2);

        maintBody.addView(makeSettingsActionRow(
                tr("诊断日志与导出", "Diagnostic Logs & Export"),
                tr("仅点击时按需抓取模块状态与 LSPosed 日志（无后台监听）",
                   "On-demand status & LSPosed logs (no background polling)"),
                chip(tr("查看", "View"), pillBg, ink), false, this::openDiagnosticLogViewer), -1, -2);

        maintBody.addView(makeSettingsActionRow(
                tr("GitHub 项目主页", "GitHub Repository"),
                "github.com/Lcmagi/FoldNav · GPL-3.0",
                chip(tr("打开", "Open"), pillBg, secondary), false, () -> openUrl(UpdateChecker.REPO_URL)), -1, -2);

        maintBody.addView(makeSettingsActionRow(
                tr("一键还原原厂", "One-Tap Factory Restore"),
                tr("卸载前推荐：清理 KSU 模块、恢复原厂 DPI 与旋转建议键值",
                   "Before uninstalling: removes KSU RRO, resets DPI & rotation DB key"),
                chip(tr("还原", "Reset"), dark ? 0xff3b1818 : 0xfffee2e2, dangerInk), false, this::confirmFactoryRestore), -1, -2);

        maintCard.addView(maintBody, -1, -2);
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
        SpannableStringBuilder frMsg = richText();
        addNormal(frMsg, tr(
                "将自动执行以下 4 项清理（无需手动输指令）：\n"
              + "1. 卸载 KernelSU 全局状态栏高度模块并清理 @idmap 缓存；\n"
              + "2. 通过系统原生 wm density reset 恢复内外屏原厂 DPI（440）；\n"
              + "3. 清除系统库中残留的 show_rotation_suggestions 键值；\n"
              + "4. 关闭 FoldNav 全部功能开关。\n\n",
                "This will automatically:\n"
              + "1. Uninstall the KernelSU status bar RRO module & clear @idmap caches;\n"
              + "2. Reset both inner & cover display density to stock (440 dpi);\n"
              + "3. Delete any residual show_rotation_suggestions secure setting;\n"
              + "4. Turn off all FoldNav toggles.\n\n"));
        addBold(frMsg, tr(
                "提示：本操作需 Root 权限；若临时 Root 已失效，重新获取 Root 再点或用无 Root 方式还原 DPI 即可（" + ADB_RESET_DPI_CMD + "）。\n\n",
                "Note: Requires Root. If temp Root is inactive, re-acquire Root or reset DPI without Root (" + ADB_RESET_DPI_CMD + ").\n\n"), amberAccent);
        addNormal(frMsg, tr(
                "完成后软重启（或卸载本应用后重启手机）即可恢复系统原厂状态。",
                "Soft reboot (or uninstall & reboot) afterwards to restore stock."));
        showFeatureConfirmDialog(
                tr("一键还原原厂", "One-Tap Factory Restore"),
                frMsg,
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
                                        .putBoolean("outerEnabled", false)
                                        .putBoolean("notifWidthComp", false)
                                        .putInt("dpiPreset", 440));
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

    private void openDiagnosticLogViewer() {
        if (collectingLog) return;
        collectingLog = true;
        Toast.makeText(this, tr("正在按需抓取诊断日志…", "Collecting diagnostic logs…"), Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            String report = LogExporter.collect(this, prefs);
            runOnUiThread(() -> {
                collectingLog = false;
                if (isFinishing() || isDestroyed()) return;
                showDiagnosticLogDialog(report);
            });
        }).start();
    }

    private void showDiagnosticLogDialog(String report) {
        if (activeDialog != null && activeDialog.isShowing()) activeDialog.dismiss();
        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(20), dp(20), dp(20), dp(18));

        box.addView(text(tr("诊断日志", "Diagnostic Log"), 18f, ink, true));
        TextView hint = text(tr("仅在打开本窗口时读取一次，无后台耗电；导出前可先检查全部内容。",
                "Collected once on demand (no background polling). Review before exporting."), 12f, secondary, false);
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(4);
        box.addView(hint, hlp);

        ScrollView sv = new ScrollView(this);
        sv.setBackground(roundRect(pillBg, 14, cardStroke, 0.75f));
        sv.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView logTv = new TextView(this);
        logTv.setText(report);
        logTv.setTextColor(ink);
        logTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        logTv.setTypeface(Typeface.MONOSPACE);
        logTv.setTextIsSelectable(true);
        logTv.setLineSpacing(dp(2), 1f);
        sv.addView(logTv, new ViewGroup.LayoutParams(-1, -2));

        int maxLogH = Math.min(dp(360), (int) (getResources().getDisplayMetrics().heightPixels * 0.45f));
        LinearLayout.LayoutParams svlp = new LinearLayout.LayoutParams(-1, maxLogH);
        svlp.topMargin = dp(12);
        box.addView(sv, svlp);

        LinearLayout btnBar = new LinearLayout(this);
        btnBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(-1, -2);
        barLp.topMargin = dp(14);

        TextView closeBtn = text(tr("关闭", "Close"), 13.5f, ink, true);
        closeBtn.setGravity(Gravity.CENTER);
        closeBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(pillBg, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        closeBtn.setClickable(true);
        closeBtn.setFocusable(true);
        closeBtn.setOnClickListener(v -> dialog.dismiss());

        TextView copyBtn = text(tr("复制", "Copy"), 13.5f, accent, true);
        copyBtn.setGravity(Gravity.CENTER);
        copyBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(accentContainer, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        copyBtn.setClickable(true);
        copyBtn.setFocusable(true);
        copyBtn.setOnClickListener(v -> copyToClipboard(
                "FoldNav Diagnostic Log", report,
                tr("已复制完整诊断日志", "Copied diagnostic log")));

        TextView exportBtn = text(tr("导出文件", "Export"), 13.5f, onAccent, true);
        exportBtn.setGravity(Gravity.CENTER);
        exportBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x33ffffff),
                roundRect(accent, 999, 0, 0),
                roundRect(0xffffffff, 999, 0, 0)));
        exportBtn.setClickable(true);
        exportBtn.setFocusable(true);
        exportBtn.setOnClickListener(v -> {
            dialog.dismiss();
            startLogExport(report);
        });

        LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, dp(42), 1f);
        b1.rightMargin = dp(8);
        LinearLayout.LayoutParams b2 = new LinearLayout.LayoutParams(0, dp(42), 1f);
        b2.rightMargin = dp(8);
        btnBar.addView(closeBtn, b1);
        btnBar.addView(copyBtn, b2);
        btnBar.addView(exportBtn, new LinearLayout.LayoutParams(0, dp(42), 1.15f));
        box.addView(btnBar, barLp);

        dialog.setContentView(box);
        Window win = dialog.getWindow();
        if (win != null) {
            win.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(dp(420), getResources().getDisplayMetrics().widthPixels - dp(32));
            win.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            win.setDimAmount(0.45f);
        }
        activeDialog = dialog;
        dialog.show();
    }

    private void startLogExport(String report) {
        pendingExportLogContent = report;
        String fileName = LogExporter.defaultFileName();
        try {
            Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("text/plain");
            intent.putExtra(Intent.EXTRA_TITLE, fileName);
            startActivityForResult(intent, REQ_EXPORT_LOG);
        } catch (Throwable ignored) {
            saveLogFallbackFile(fileName, report);
        }
    }

    private void saveLogFallbackFile(String fileName, String report) {
        try {
            java.io.File dir = getExternalFilesDir(null);
            if (dir == null) dir = getCacheDir();
            java.io.File out = new java.io.File(dir, fileName);
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(out)) {
                fos.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            Toast.makeText(this, tr("日志已导出至：", "Saved to: ") + out.getAbsolutePath(), Toast.LENGTH_LONG).show();
        } catch (Throwable t) {
            Toast.makeText(this, tr("导出失败：", "Export failed: ") + t.getMessage(), Toast.LENGTH_LONG).show();
        } finally {
            pendingExportLogContent = null;
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_EXPORT_LOG) {
            String content = pendingExportLogContent;
            pendingExportLogContent = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null && content != null) {
                Uri uri = data.getData();
                new Thread(() -> {
                    boolean ok = false;
                    String err = "";
                    try (java.io.OutputStream os = getContentResolver().openOutputStream(uri)) {
                        if (os != null) {
                            os.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                            os.flush();
                            ok = true;
                        }
                    } catch (Throwable t) {
                        err = t.getMessage() != null ? t.getMessage() : t.getClass().getSimpleName();
                    }
                    final boolean saved = ok;
                    final String errMsg = err;
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(this, saved
                                ? tr("诊断日志已成功导出", "Diagnostic log exported")
                                : (tr("导出失败：", "Export failed: ") + errMsg), Toast.LENGTH_LONG).show();
                    });
                }).start();
            }
        }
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
        SpannableStringBuilder msg = richText();
        if (framework) {
            addNormal(msg, tr(
                    "将通过 Root 重启 Android 运行环境（zygote），使全局状态栏高度档位与系统界面同步生效。\n\n",
                    "Restarts Android runtime (zygote) via Root so global RRO heights take effect.\n\n"));
            addBold(msg, tr(
                    "运行中的应用将被关闭，请先保存工作；临时 Root 设备请避免短时间内频繁软重启。",
                    "Running apps will close — save work first. Avoid rapid repeated soft reboots on temporary root."), dangerInk);
        } else {
            addNormal(msg, tr(
                    "将通过 Root 重新加载系统界面，状态栏和导航栏会短暂消失约 2 秒。\n\n",
                    "Reloads SystemUI via Root (~2s).\n\n"));
            addBold(msg, tr(
                    "请勿在短时间内连续多次点击，以免触发 LSPosed 安全模式。",
                    "Avoid rapid repeated clicks to prevent triggering LSPosed safe mode."), dangerInk);
        }

        Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(roundRect(cardBg, 26, cardStroke, 1));
        box.setPadding(dp(24), dp(22), dp(24), dp(20));

        box.addView(text(title, 18f, framework ? dangerInk : ink, true));
        TextView body = new TextView(this);
        body.setText(msg);
        body.setTextColor(secondary);
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        body.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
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
                        ? KsuModuleManager.buildSoftRebootCommand()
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
                if (succeeded && !framework && rootLayout != null) {
                    rootLayout.postDelayed(this::refresh, 3500);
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

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (rootLayout != null) rootLayout.requestApplyInsets();
    }

    @Override public void onBackPressed() {
        if (isWideLayout && sidebarExpanded) {
            setSidebarExpanded(false);
            return;
        }
        if (currentTab != 0) {
            selectTab(0);
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        if (sidebarAnim != null) sidebarAnim.cancel();
        if (capsuleAnim != null) capsuleAnim.cancel();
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

        currentTab = Math.max(0, Math.min(2, prefs.getInt("lastTab", 0)));
        prefs.edit().remove("lastTab").apply();

        rootLayout = new FrameLayout(this);
        rootLayout.setClipChildren(false);

        // ===== Strict Sibling Backdrop Source (silk gradient + SwipePager) =====
        backdropSource = new FrameLayout(this);
        backdropSource.setClipChildren(false);
        GradientDrawable silkBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, new int[]{canvas, silkEnd});
        backdropSource.setBackground(silkBg);

        pager = new SwipePager(this);
        pager.setClipChildren(false);
        for (int i = 0; i < 3; i++) {
            ScrollView sv = new ScrollView(this);
            sv.setBackgroundColor(Color.TRANSPARENT);
            sv.setFillViewport(true);
            sv.setClipToPadding(false);
            sv.setClipChildren(false);
            sv.setForceDarkAllowed(false);
            sv.setVerticalScrollBarEnabled(false);
            sv.setOnScrollChangeListener((v, sx, sy, osx, osy) -> {
                int dy = sy - osy;
                if (dy > 6 && sy > dp(20)) animateCapsuleCompact(true);
                else if (dy < -6 || sy <= dp(4)) animateCapsuleCompact(false);
                invalidateBlurOverlays();
            });
            LinearLayout body = new LinearLayout(this);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setClipToPadding(false);
            body.setClipChildren(false);
            sv.addView(body, -1, -2);
            scrollPages[i] = sv;
            pageBodies[i] = body;
            pager.addView(sv, -1, -1);
        }
        pager.setListener(new SwipePager.Listener() {
            @Override public void onPageScrolled(float pageOffset) {
                updateGlidingPills(pageOffset);
                invalidateBlurOverlays();
            }
            @Override public void onPageSelected(int pageIdx) {
                currentTab = pageIdx;
                animateCapsuleCompact(false);
                updateTabUI();
                updateEnvironmentBanner();
                invalidateBlurOverlays();
            }
        });
        backdropSource.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        rootLayout.addView(backdropSource, new FrameLayout.LayoutParams(-1, -1));

        // ===== Miuix Progressive Immersive Status-Bar + Top-Bar Blur Overlay =====
        int topTint = (canvas & 0x00ffffff) | ((dark ? 0x8f : 0x7a) << 24);
        int topFallback = (canvas & 0x00ffffff) | ((dark ? 0xe0 : 0xd6) << 24);
        topProgressiveBlur = new BackdropBlurView(
                this, backdropSource, dp(22), 0f, true, topTint, topFallback);
        rootLayout.addView(topProgressiveBlur, new FrameLayout.LayoutParams(-1, dp(104), Gravity.TOP));

        // ===== PAGE 0: Navigation & Rotation =====
        LinearLayout navPage = pageBodies[0];

        // Auto-Update Banner & Environment Warning Banner (at top of Page 0)
        updateBanner = new LinearLayout(this);
        updateBanner.setOrientation(LinearLayout.HORIZONTAL);
        updateBanner.setGravity(Gravity.CENTER_VERTICAL);
        updateBanner.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(accentContainer, 18, accentStroke, 1),
                roundRect(0xffffffff, 18, 0, 0)));
        updateBanner.setPadding(dp(16), dp(12), dp(14), dp(12));
        updateBanner.setClickable(true);
        updateBanner.setFocusable(true);
        updateBanner.setVisibility(View.GONE);
        updateBannerText = text("", 13f, accent, true);
        updateBanner.addView(updateBannerText, new LinearLayout.LayoutParams(0, -2, 1f));
        updateBanner.addView(chip(tr("查看", "View"), accent, onAccent), new LinearLayout.LayoutParams(-2, -2));
        updateBanner.setOnClickListener(v -> {
            if (pendingUpdateResult != null) showUpdateDialog(pendingUpdateResult);
        });
        LinearLayout.LayoutParams ublp = new LinearLayout.LayoutParams(-1, -2);
        ublp.topMargin = dp(8);
        navPage.addView(updateBanner, ublp);

        envBanner = new LinearLayout(this);
        envBanner.setOrientation(LinearLayout.HORIZONTAL);
        envBanner.setGravity(Gravity.CENTER_VERTICAL);
        envBanner.setBackground(roundRect(amberContainer, 18, amberStroke, 1));
        envBanner.setPadding(dp(16), dp(11), dp(16), dp(11));
        envBanner.setVisibility(View.GONE);
        envBannerText = text("", 12.5f, amberAccent, false);
        envBannerText.setLineSpacing(dp(2), 1f);
        envBanner.addView(envBannerText, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams eblp = new LinearLayout.LayoutParams(-1, -2);
        eblp.topMargin = dp(8);
        navPage.addView(envBanner, eblp);

        hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setBackground(fluentCardBg(cardBg, 24));
        applyFluentShadow(hero, 24, false, false);
        hero.setPadding(dp(20), dp(16), dp(20), dp(16));
        LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(-1, -2);
        hlp.topMargin = dp(8);
        navPage.addView(hero, hlp);

        LinearLayout heroTopLine = new LinearLayout(this);
        heroTopLine.setOrientation(LinearLayout.HORIZONTAL);
        heroTopLine.setGravity(Gravity.CENTER_VERTICAL);
        heroTitle = text("", 16f, ink, true);
        heroStatusPill = chip(tr("○ 检测中", "○ Checking"), pillBg, secondary);
        heroTopLine.addView(heroTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(-2, -2);
        splp.leftMargin = dp(8);
        heroTopLine.addView(heroStatusPill, splp);
        hero.addView(heroTopLine, -1, -2);

        heroSub = text("", 12.5f, secondary, false);
        heroSub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams hslp = new LinearLayout.LayoutParams(-1, -2);
        hslp.topMargin = dp(5);
        hero.addView(heroSub, hslp);

        HorizontalScrollView chipsScroll = new HorizontalScrollView(this);
        chipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipsRow1 = new LinearLayout(this);
        chipsRow1.setOrientation(LinearLayout.HORIZONTAL);
        chipsRow1.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams clp1 = new LinearLayout.LayoutParams(-1, -2);
        clp1.topMargin = dp(12);
        chipRotState = chip(tr("旋转 --", "Rot --"), pillBg, accent);
        chipBottom = chip(tr("底占位 -- px", "Nav -- px"), pillBg, ink);
        chipPillState = chip(tr("横条 --", "Pill --"), pillBg, secondary);
        chipScreen = chip(tr("检测中", "Detecting"), pillBg, secondary);

        chipsRow1.addView(chipRotState, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams gap = new LinearLayout.LayoutParams(-2, -2);
        gap.leftMargin = dp(6);
        chipsRow1.addView(chipBottom, gap);
        LinearLayout.LayoutParams gap2 = new LinearLayout.LayoutParams(-2, -2);
        gap2.leftMargin = dp(6);
        chipsRow1.addView(chipPillState, gap2);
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

        LinearLayout navCard = card(navPage, null);
        addMasterToggleRow(navCard);
        addRotationSection(navCard);
        hideRow = addChildToggleRow(navCard, tr("隐藏手势横条", "Hide Gesture Pill"),
                tr("替代系统隐藏小白条（系统隐藏会使旋转建议失效）· 即时生效",
                   "Replaces system hide (which breaks rotation suggestion) · Instant"), "hide", true);
        clearRow = addChildToggleRow(navCard, tr("移除底部导航栏占位", "Remove Bottom Nav Inset"),
                tr("配合上方开关收回底部 66 px 留白，保留手势与旋转建议",
                   "Pairs with above to reclaim 66 px bottom space & keep gestures"), "clear", false);

        // ===== PAGE 1: Status Bar Compact =====
        LinearLayout barPage = pageBodies[1];

        barHero = new LinearLayout(this);
        barHero.setOrientation(LinearLayout.VERTICAL);
        barHero.setBackground(fluentCardBg(cardBg, 24));
        applyFluentShadow(barHero, 24, false, false);
        barHero.setPadding(dp(20), dp(16), dp(20), dp(16));
        LinearLayout.LayoutParams bhlp = new LinearLayout.LayoutParams(-1, -2);
        bhlp.topMargin = dp(8);
        barPage.addView(barHero, bhlp);

        LinearLayout barHeroTop = new LinearLayout(this);
        barHeroTop.setOrientation(LinearLayout.HORIZONTAL);
        barHeroTop.setGravity(Gravity.CENTER_VERTICAL);
        barHeroTitle = text("", 16f, ink, true);
        barHeroPill = chip(tr("○ 检测中", "○ Checking"), pillBg, secondary);
        barHeroTop.addView(barHeroTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        LinearLayout.LayoutParams bhplp = new LinearLayout.LayoutParams(-2, -2);
        bhplp.leftMargin = dp(8);
        barHeroTop.addView(barHeroPill, bhplp);
        barHero.addView(barHeroTop, -1, -2);

        barHeroSub = text("", 12.5f, secondary, false);
        barHeroSub.setLineSpacing(dp(2), 1f);
        LinearLayout.LayoutParams bhslp = new LinearLayout.LayoutParams(-1, -2);
        bhslp.topMargin = dp(5);
        barHero.addView(barHeroSub, bhslp);

        HorizontalScrollView barChipsScroll = new HorizontalScrollView(this);
        barChipsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout barChipsRow = new LinearLayout(this);
        barChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        barChipsRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bclp = new LinearLayout.LayoutParams(-1, -2);
        bclp.topMargin = dp(12);
        barChipTop = chip(tr("状态栏 -- px", "Bar -- px"), pillBg, ink);
        barChipDpi = chip("DPI --", pillBg, secondary);
        barChipInner = chip(tr("内屏 --", "Inner --"), pillBg, accent);
        barChipOuter = chip(tr("外屏 --", "Cover --"), pillBg, secondary);
        barChipScreen = chip(tr("检测中", "Detecting"), pillBg, secondary);
        barChipsRow.addView(barChipTop, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout.LayoutParams bg0 = new LinearLayout.LayoutParams(-2, -2);
        bg0.leftMargin = dp(6);
        barChipsRow.addView(barChipDpi, bg0);
        LinearLayout.LayoutParams bg1 = new LinearLayout.LayoutParams(-2, -2);
        bg1.leftMargin = dp(6);
        barChipsRow.addView(barChipInner, bg1);
        LinearLayout.LayoutParams bg2 = new LinearLayout.LayoutParams(-2, -2);
        bg2.leftMargin = dp(6);
        barChipsRow.addView(barChipOuter, bg2);
        LinearLayout.LayoutParams bg3 = new LinearLayout.LayoutParams(-2, -2);
        bg3.leftMargin = dp(6);
        barChipsRow.addView(barChipScreen, bg3);
        barChipsScroll.addView(barChipsRow, new LinearLayout.LayoutParams(-2, -2));
        barHero.addView(barChipsScroll, bclp);

        barHeroActionBtn = text("", 13.5f, onAccent, true);
        barHeroActionBtn.setGravity(Gravity.CENTER);
        barHeroActionBtn.setPadding(dp(16), dp(10), dp(16), dp(10));
        barHeroActionBtn.setClickable(true);
        barHeroActionBtn.setFocusable(true);
        barHeroActionBtn.setVisibility(View.GONE);
        LinearLayout.LayoutParams bhalp = new LinearLayout.LayoutParams(-1, -2);
        bhalp.topMargin = dp(12);
        barHero.addView(barHeroActionBtn, bhalp);

        LinearLayout ksuCard = card(barPage, null);
        addKsuModuleRow(ksuCard);
        addTierSelectorSection(ksuCard);
        addAdvancedDrawer(ksuCard);

        LinearLayout outerCard = card(barPage, null);
        addOuterScreenSection(outerCard);

        LinearLayout dpiCard = card(barPage, null);
        addDpiSection(dpiCard);

        // ===== PAGE 2: Settings =====
        buildInlineSettingsPage(pageBodies[2]);

        // ===== FLOATING CHROME 1: Compact Cover Top Brand (hidden on wide inner screen) =====
        coverHeader = new LinearLayout(this);
        coverHeader.setOrientation(LinearLayout.HORIZONTAL);
        coverHeader.setGravity(Gravity.CENTER_VERTICAL);
        TextView coverBrand = text("FoldNav", 24, ink, true);
        coverBrand.setLetterSpacing(-0.02f);
        coverHeader.addView(coverBrand);
        TextView verBadge = chip("v" + UpdateChecker.getCurrentVersionName(this), accentContainer, accent);
        LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(-2, -2);
        vlp.leftMargin = dp(8);
        coverHeader.addView(verBadge, vlp);
        FrameLayout.LayoutParams chLp = new FrameLayout.LayoutParams(-2, dp(44), Gravity.TOP | Gravity.START);
        rootLayout.addView(coverHeader, chLp);

        // ===== FLOATING CHROME 2: Inner Wide Screen Top-Left Frosted Floating Nav Pill =====
        int glassFill = dark ? 0xeb151922 : 0xf5ffffff;
        int glassTint = dark ? 0xb8151922 : 0xc8ffffff;
        int glassRimCol = dark ? 0x26ffffff : cardStroke;

        innerTopPill = new FrameLayout(this);
        applyFluentShadow(innerTopPill, 22, true, true);
        innerTopPillBlur = new BackdropBlurView(
                this, backdropSource, dp(20), dp(22), false, glassTint, glassFill);
        innerTopPill.addView(innerTopPillBlur, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout innerTopContent = new LinearLayout(this);
        innerTopContent.setOrientation(LinearLayout.HORIZONTAL);
        innerTopContent.setGravity(Gravity.CENTER_VERTICAL);
        innerTopContent.setBackground(roundRect(Color.TRANSPARENT, 999, glassRimCol, 0.75f));
        innerTopContent.setPadding(dp(6), dp(4), dp(6), dp(4));

        ImageButton sbOpenBtn = new ImageButton(this);
        sbOpenBtn.setImageResource(R.drawable.ic_sidebar);
        sbOpenBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sbOpenBtn.setColorFilter(ink);
        sbOpenBtn.setPadding(dp(8), dp(8), dp(8), dp(8));
        sbOpenBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), null, roundRect(0xffffffff, 999, 0, 0)));
        sbOpenBtn.setOnClickListener(v -> setSidebarExpanded(true));
        innerTopContent.addView(sbOpenBtn, new LinearLayout.LayoutParams(dp(36), dp(36)));

        TextView pillBrand = text("FoldNav", 14.5f, ink, true);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(-2, -2);
        pblp.leftMargin = dp(4);
        pblp.rightMargin = dp(10);
        innerTopContent.addView(pillBrand, pblp);

        topTabsContainer = new FrameLayout(this);
        topActivePill = new View(this);
        topActivePill.setBackground(roundRect(accentContainer, 999, 0, 0));
        topTabsContainer.addView(topActivePill, new FrameLayout.LayoutParams(dp(72), dp(36)));

        LinearLayout topTabsRow = new LinearLayout(this);
        topTabsRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] tabNames = enMode
                ? new String[]{"Nav", "Display", "Settings"}
                : new String[]{"导航", "显示", "设置"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView tv = text(tabNames[i], 13f, secondary, true);
            tv.setGravity(Gravity.CENTER);
            tv.setSingleLine(true);
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setOnClickListener(v -> selectTab(idx));
            topTabViews[i] = tv;
            topTabsRow.addView(tv, new LinearLayout.LayoutParams(0, dp(36), 1f));
        }
        topTabsContainer.addView(topTabsRow, new FrameLayout.LayoutParams(-1, dp(36)));
        innerTopContent.addView(topTabsContainer, new LinearLayout.LayoutParams(dp(216), dp(36)));
        innerTopPill.addView(innerTopContent, new FrameLayout.LayoutParams(-1, dp(44)));
        innerTopPill.setVisibility(View.GONE);
        rootLayout.addView(innerTopPill, new FrameLayout.LayoutParams(dp(346), dp(44), Gravity.TOP | Gravity.START));

        // ===== FLOATING CHROME 2B: Right-Pane Title & Hint (Visible When Sidebar Is Expanded) =====
        sidebarRightHeader = new LinearLayout(this);
        sidebarRightHeader.setOrientation(LinearLayout.HORIZONTAL);
        sidebarRightHeader.setGravity(Gravity.CENTER_VERTICAL);
        sidebarPageTitle = text("", 21f, ink, true);
        sidebarPageTitle.setLetterSpacing(-0.02f);
        sidebarPageTitle.setSingleLine(true);
        sidebarRightHeader.addView(sidebarPageTitle, new LinearLayout.LayoutParams(-2, -2));

        sidebarPageHint = text("", 12.5f, secondary, false);
        sidebarPageHint.setSingleLine(true);
        sidebarPageHint.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams srhLp = new LinearLayout.LayoutParams(0, -2, 1f);
        srhLp.leftMargin = dp(12);
        sidebarRightHeader.addView(sidebarPageHint, srhLp);
        sidebarRightHeader.setVisibility(View.GONE);
        rootLayout.addView(sidebarRightHeader, new FrameLayout.LayoutParams(-1, dp(44), Gravity.TOP | Gravity.START));

        // ===== FLOATING CHROME 3: Top-Right Locked Power Action Button =====
        powerBtn = headerIconButton(R.drawable.ic_power, tr("重启选项", "Restart options"), this::showPowerMenu);
        powerBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor),
                roundRect(glassFill, 999, glassRimCol, 0.75f),
                roundRect(0xffffffff, 999, 0, 0)));
        applyFluentShadow(powerBtn, 22, true, true);
        rootLayout.addView(powerBtn, new FrameLayout.LayoutParams(dp(44), dp(44), Gravity.TOP | Gravity.END));

        // ===== FLOATING CHROME 4: Inner Wide Screen Collapsible Frosted Left Sidebar =====
        innerSidebar = new FrameLayout(this);
        applyFluentShadow(innerSidebar, 26, false, true);
        innerSidebar.setVisibility(View.GONE);
        innerSidebarBlur = new BackdropBlurView(
                this, backdropSource, dp(22), dp(26), false, glassTint, glassFill);
        innerSidebar.addView(innerSidebarBlur, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout sidebarContent = new LinearLayout(this);
        sidebarContent.setOrientation(LinearLayout.VERTICAL);
        sidebarContent.setBackground(roundRect(Color.TRANSPARENT, 26, glassRimCol, 0.75f));
        sidebarContent.setPadding(dp(12), dp(14), dp(12), dp(14));

        LinearLayout sbTop = new LinearLayout(this);
        sbTop.setOrientation(LinearLayout.HORIZONTAL);
        sbTop.setGravity(Gravity.CENTER_VERTICAL);
        sbTop.setPadding(dp(4), 0, dp(4), dp(12));
        ImageButton sbCloseBtn = new ImageButton(this);
        sbCloseBtn.setImageResource(R.drawable.ic_sidebar);
        sbCloseBtn.setScaleType(ImageView.ScaleType.FIT_CENTER);
        sbCloseBtn.setColorFilter(accent);
        sbCloseBtn.setPadding(dp(7), dp(7), dp(7), dp(7));
        sbCloseBtn.setBackground(new RippleDrawable(
                ColorStateList.valueOf(rippleColor), roundRect(accentContainer, 999, 0, 0), roundRect(0xffffffff, 999, 0, 0)));
        sbCloseBtn.setOnClickListener(v -> setSidebarExpanded(false));
        sbTop.addView(sbCloseBtn, new LinearLayout.LayoutParams(dp(34), dp(34)));
        TextView sbBrand = text("FoldNav", 17f, ink, true);
        LinearLayout.LayoutParams sblp = new LinearLayout.LayoutParams(0, -2, 1f);
        sblp.leftMargin = dp(10);
        sbTop.addView(sbBrand, sblp);
        sidebarContent.addView(sbTop, -1, -2);

        int[] tabIconRes = {R.drawable.ic_nav, R.drawable.ic_statusbar, R.drawable.ic_settings};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(12), dp(11), dp(12), dp(11));
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(v -> selectTab(idx));
            ImageView iv = new ImageView(this);
            iv.setImageResource(tabIconRes[i]);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            row.addView(iv, new LinearLayout.LayoutParams(dp(19), dp(19)));
            TextView tv = text(tabNames[i], 14f, ink, true);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, -2, 1f);
            tlp.leftMargin = dp(10);
            row.addView(tv, tlp);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
            rlp.topMargin = dp(4);
            sidebarContent.addView(row, rlp);
            sidebarRows[i] = row;
            sidebarIcons[i] = iv;
            sidebarLabels[i] = tv;
        }
        View sbSpacer = new View(this);
        sidebarContent.addView(sbSpacer, new LinearLayout.LayoutParams(-1, 0, 1f));
        sidebarStatusPill = chip(tr("○ 检测中", "○ Checking"), pillBg, secondary);
        sidebarStatusPill.setGravity(Gravity.CENTER);
        sidebarContent.addView(sidebarStatusPill, new LinearLayout.LayoutParams(-1, -2));
        innerSidebar.addView(sidebarContent, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout.LayoutParams sbLp = new FrameLayout.LayoutParams(dp(196), -1, Gravity.START);
        rootLayout.addView(innerSidebar, sbLp);

        // ===== FLOATING CHROME 5: Outer Cover Screen Frosted Scroll-Morphing Bottom Capsule =====
        bottomCapsule = new FrameLayout(this);
        applyFluentShadow(bottomCapsule, 27, true, true);
        bottomCapsuleBlur = new BackdropBlurView(
                this, backdropSource, dp(20), dp(27), false, glassTint, glassFill);
        bottomCapsule.addView(bottomCapsuleBlur, new FrameLayout.LayoutParams(-1, -1));

        FrameLayout bottomInner = new FrameLayout(this);
        bottomInner.setBackground(roundRect(Color.TRANSPARENT, 999, glassRimCol, 0.75f));
        bottomInner.setPadding(dp(4), dp(4), dp(4), dp(4));

        bottomActivePill = new View(this);
        bottomActivePill.setBackground(roundRect(accentContainer, 999, 0, 0));
        bottomInner.addView(bottomActivePill, new FrameLayout.LayoutParams(dp(92), -1));

        LinearLayout bottomRow = new LinearLayout(this);
        bottomRow.setOrientation(LinearLayout.HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < 3; i++) {
            final int tabIdx = i;
            LinearLayout slot = new LinearLayout(this);
            slot.setOrientation(LinearLayout.VERTICAL);
            slot.setGravity(Gravity.CENTER);
            slot.setClickable(true);
            slot.setFocusable(true);
            slot.setOnClickListener(v -> selectTab(tabIdx));

            ImageView iv = new ImageView(this);
            iv.setImageResource(tabIconRes[i]);
            iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
            slot.addView(iv, new LinearLayout.LayoutParams(dp(19), dp(19)));

            TextView tv = text(tabNames[i], 10f, secondary, true);
            tv.setSingleLine(true);
            tv.setIncludeFontPadding(false);
            tv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams tvlp = new LinearLayout.LayoutParams(-2, dp(13));
            tvlp.topMargin = dp(2);
            slot.addView(tv, tvlp);

            tabSlots[i] = slot;
            tabIcons[i] = iv;
            tabLabelsViews[i] = tv;
            bottomRow.addView(slot, new LinearLayout.LayoutParams(0, -1, 1f));
        }
        bottomInner.addView(bottomRow, new FrameLayout.LayoutParams(-1, -1));
        bottomCapsule.addView(bottomInner, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout.LayoutParams capLp = new FrameLayout.LayoutParams(dp(288), dp(54), Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        capLp.bottomMargin = dp(18);
        rootLayout.addView(bottomCapsule, capLp);

        rootLayout.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets safe = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            DisplayMetrics dm = v.getResources().getDisplayMetrics();
            lastSafeTop = safe.top;
            lastSafeLeft = safe.left;
            lastSafeRight = safe.right;
            lastNavBottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;

            Display d = getDisplay();
            Display.Mode m = d != null ? d.getMode() : null;
            boolean isInner;
            if (m != null) {
                int pw = m.getPhysicalWidth(), ph = m.getPhysicalHeight();
                isInner = Math.min(pw, ph) == 1672 && Math.max(pw, ph) == 2364;
            } else {
                isInner = getResources().getConfiguration().smallestScreenWidthDp >= 560;
            }
            applyAdaptiveChrome(isInner);

            int topChromeMargin = safe.top + dp(10);
            if (topProgressiveBlur != null) {
                FrameLayout.LayoutParams tblp = (FrameLayout.LayoutParams) topProgressiveBlur.getLayoutParams();
                int blurH = topChromeMargin + dp(62);
                if (tblp.height != blurH) {
                    tblp.height = blurH;
                    topProgressiveBlur.setLayoutParams(tblp);
                }
            }
            int sideEdge = dp(16);
            FrameLayout.LayoutParams chp = (FrameLayout.LayoutParams) coverHeader.getLayoutParams();
            chp.topMargin = topChromeMargin;
            chp.leftMargin = safe.left + sideEdge;
            coverHeader.setLayoutParams(chp);

            FrameLayout.LayoutParams itp = (FrameLayout.LayoutParams) innerTopPill.getLayoutParams();
            itp.topMargin = topChromeMargin;
            itp.leftMargin = safe.left + sideEdge;
            innerTopPill.setLayoutParams(itp);

            if (sidebarRightHeader != null) {
                FrameLayout.LayoutParams srhp = (FrameLayout.LayoutParams) sidebarRightHeader.getLayoutParams();
                srhp.topMargin = topChromeMargin;
                srhp.leftMargin = safe.left + dp(196 + 14 + 20);
                srhp.rightMargin = safe.right + sideEdge + dp(44 + 12);
                sidebarRightHeader.setLayoutParams(srhp);
            }

            FrameLayout.LayoutParams pwp = (FrameLayout.LayoutParams) powerBtn.getLayoutParams();
            pwp.topMargin = topChromeMargin;
            pwp.rightMargin = safe.right + sideEdge;
            powerBtn.setLayoutParams(pwp);

            FrameLayout.LayoutParams sbp = (FrameLayout.LayoutParams) innerSidebar.getLayoutParams();
            sbp.topMargin = topChromeMargin;
            sbp.bottomMargin = Math.max(dp(16), lastNavBottom + dp(12));
            sbp.leftMargin = safe.left + dp(14);
            innerSidebar.setLayoutParams(sbp);

            int capsuleMargin = lastNavBottom >= dp(12) ? (lastNavBottom + dp(8)) : (lastNavBottom + dp(16));
            FrameLayout.LayoutParams clp = (FrameLayout.LayoutParams) bottomCapsule.getLayoutParams();
            if (clp.bottomMargin != capsuleMargin) {
                clp.bottomMargin = capsuleMargin;
                bottomCapsule.setLayoutParams(clp);
            }

            int sidePad = isInner ? dp(20) : Math.max(dp(16), (dm.widthPixels - dp(560)) / 2);
            int topContentPad = topChromeMargin + dp(52);
            int bottomContentPad = isInner ? (lastNavBottom + dp(24)) : (capsuleMargin + dp(76));
            for (int i = 0; i < 3; i++) {
                pageBodies[i].setPadding(sidePad + safe.left, topContentPad, sidePad + safe.right, bottomContentPad);
            }

            int statusTop = insets.getInsets(WindowInsets.Type.statusBars()).top;
            int cutoutTop = insets.getInsets(WindowInsets.Type.displayCutout()).top;
            if (barChipTop != null) barChipTop.setText(tr("当前状态栏 ", "Bar ") + statusTop + " px");
            chipBottom.setText(tr("底占位 ", "Nav ") + lastNavBottom + " px");
            boolean isLand = dm.widthPixels > dm.heightPixels;
            if (isInner && !isLand && cutoutTop > 0 && lastPortraitCutoutTop != cutoutTop) {
                lastPortraitCutoutTop = cutoutTop;
                updateVisualState();
            } else if (!isInner && !isLand && cutoutTop > 0 && lastOuterCutoutTop != cutoutTop) {
                lastOuterCutoutTop = cutoutTop;
                updateVisualState();
            }
            String screenStr = isInner
                    ? (isLand ? tr("内屏 横屏", "Inner Land") : tr("内屏 竖屏", "Inner Port"))
                    : tr("外屏", "Cover");
            chipScreen.setText(screenStr);
            if (barChipScreen != null) barChipScreen.setText(screenStr);
            if (envValScreen != null) {
                envValScreen.setText(screenStr + " · " + statusTop + " px");
                envValScreen.setTextColor(ink);
            }
            return insets;
        });

        setContentView(rootLayout);
        rootLayout.post(() -> {
            WindowInsetsController controller = rootLayout.getWindowInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(dark ? 0 : mask, mask);
            }
            pager.setCurrentPage(currentTab, false);
            updateGlidingPills(currentTab);
            invalidateBlurOverlays();
        });
        syncControlsFromState();
        refresh();
        maybeRunAutoUpdateCheck();
    }
}
