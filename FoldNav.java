package local.foldnav;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.*;
import de.robv.android.xposed.*;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public final class FoldNav implements IXposedHookLoadPackage {
    private static final String UI = "com.android.systemui";
    private static final String ANDROID = "android";
    private static final int STATUS = 2000, NAVIGATION = 2019;
    private static final int ROTATION_OFF = 0, ROTATION_INNER_ONLY = 1, ROTATION_ALL = 2;
    // Minimum visual height for the StatusBar window so 41px clock/network/battery icons never clip in borrow mode.
    private static final int MIN_VISUAL_H = 54;

    private boolean compact, outerCompact, clear, notifWidthComp, reportedTop, reportedOuterTop, reportedBottom, reportedFailure, reportedIsland, reportedFoldHide;
    private boolean reportedNotifComp;
    private int portHeight, landHeight, portVisualH, landVisualH, portPadding, landPadding;
    private int outerHeight, outerVisualH, outerPadTop, outerPadBottom;
    private volatile boolean hidePill;
    private volatile int rotationMode = ROTATION_INNER_ONLY;
    private volatile boolean folded, innerScreen, gestureMode;
    private volatile Boolean lastFoldState;
    private Class<?> islandBase;
    private android.os.Handler mainHandler;
    private final java.util.Set<Object> rotationControllers =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));
    private final java.util.Set<View> navHandleViews =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    // system_server (android) portrait cutout safeInsetTop sync state (separate caches for inner & outer).
    private volatile int sysPortRroCache = -2;
    private volatile int sysOuterRroCache = -2;
    private volatile DisplayCutout lastOrigCutout;
    private volatile DisplayCutout lastPatchedCutout;
    private volatile DisplayCutout lastOrigOuterCutout;
    private volatile DisplayCutout lastPatchedOuterCutout;
    private volatile boolean reportedCutoutSync;
    private volatile boolean reportedOuterCutoutSync;
    private volatile boolean reportedRotationDefault;

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam app) {
        if (ANDROID.equals(app.packageName) && ANDROID.equals(app.processName)) {
            installSystemServerCutoutHook(app.classLoader);
            installSystemServerRotationHook(app.classLoader);
            return;
        }
        if (!UI.equals(app.packageName) || !UI.equals(app.processName)) return;
        XposedHelpers.findAndHookMethod(android.app.Instrumentation.class,
                "callApplicationOnCreate", android.app.Application.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                Context context = (Context) call.args[0];
                if (!UI.equals(context.getPackageName())) return;
                try {
                    Bundle config = context.getContentResolver().call(
                            Uri.parse("content://local.foldnav.settings"), "load", null, null);
                    if (config == null) return;
                    install(context, app.classLoader, config);
                } catch (Throwable failure) {
                    XposedBridge.log("FoldNav: settings unavailable " + failure);
                }
            }
        });
    }

    private void installSystemServerCutoutHook(ClassLoader loader) {
        try {
            Class<?> displayFrames = XposedHelpers.findClassIfExists(
                    "com.android.server.wm.DisplayFrames", loader);
            if (displayFrames == null) {
                XposedBridge.log("FoldNav: DisplayFrames unavailable in system_server");
                return;
            }
            XposedBridge.hookAllMethods(displayFrames, "update", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    if (call.args == null || call.args.length < 4) return;
                    if (!(call.args[0] instanceof Integer)
                            || !(call.args[1] instanceof Integer)
                            || !(call.args[2] instanceof Integer)
                            || !(call.args[3] instanceof DisplayCutout)) {
                        return;
                    }
                    int rotation = (Integer) call.args[0];
                    int width = (Integer) call.args[1];
                    int height = (Integer) call.args[2];
                    if (rotation != Surface.ROTATION_0) return;

                    boolean isInnerPort = (width == 1672 && height == 2364);
                    boolean isOuterPort = (width == 1168 && height == 1712);
                    if (!isInnerPort && !isOuterPort) return;

                    int targetTop = isInnerPort
                            ? resolveSystemServerRroHeight("local.foldnav.overlay.innerbar", true)
                            : resolveSystemServerRroHeight("local.foldnav.overlay.outerbar", false);
                    if (targetTop <= 0) return;

                    DisplayCutout orig = (DisplayCutout) call.args[3];
                    if (orig.getSafeInsetTop() <= targetTop) return;

                    DisplayCutout cachedOrig = isInnerPort ? lastOrigCutout : lastOrigOuterCutout;
                    DisplayCutout cachedPatched = isInnerPort ? lastPatchedCutout : lastPatchedOuterCutout;
                    if (orig == cachedOrig && cachedPatched != null) {
                        call.args[3] = cachedPatched;
                        return;
                    }
                    try {
                        android.graphics.Rect safe = new android.graphics.Rect(
                                orig.getSafeInsetLeft(),
                                targetTop,
                                orig.getSafeInsetRight(),
                                orig.getSafeInsetBottom());
                        Object patchedObj = XposedHelpers.callMethod(orig, "replaceSafeInsets", safe);
                        if (patchedObj instanceof DisplayCutout) {
                            DisplayCutout patched = (DisplayCutout) patchedObj;
                            if (isInnerPort) {
                                lastOrigCutout = orig;
                                lastPatchedCutout = patched;
                                if (!reportedCutoutSync) {
                                    XposedBridge.log("FoldNav: synced inner portrait cutout safeInsetTop "
                                            + orig.getSafeInsetTop() + " -> " + targetTop);
                                    reportedCutoutSync = true;
                                }
                            } else {
                                lastOrigOuterCutout = orig;
                                lastPatchedOuterCutout = patched;
                                if (!reportedOuterCutoutSync) {
                                    XposedBridge.log("FoldNav: synced outer portrait cutout safeInsetTop "
                                            + orig.getSafeInsetTop() + " -> " + targetTop);
                                    reportedOuterCutoutSync = true;
                                }
                            }
                            call.args[3] = patched;
                        }
                    } catch (Throwable t) {
                        if (!reportedFailure) {
                            XposedBridge.log("FoldNav: cutout sync failed " + t);
                            reportedFailure = true;
                        }
                    }
                }
            });
            XposedBridge.log("FoldNav: system_server DisplayFrames cutout sync hook ready");
        } catch (Throwable failure) {
            XposedBridge.log("FoldNav: system_server hook unavailable " + failure);
        }
    }

    private void installSystemServerRotationHook(ClassLoader loader) {
        try {
            Class<?> miuiOrientation = XposedHelpers.findClassIfExists(
                    "com.android.server.wm.MiuiOrientationImpl", loader);
            if (miuiOrientation == null) {
                XposedBridge.log("FoldNav: MiuiOrientationImpl unavailable in system_server");
                return;
            }
            XposedHelpers.findAndHookMethod(miuiOrientation, "getShowRotationSuggestion", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    call.setResult(1);
                    if (!reportedRotationDefault) {
                        XposedBridge.log("FoldNav: enabled system_server rotation suggestion default -> 1");
                        reportedRotationDefault = true;
                    }
                }
            });
            XposedBridge.log("FoldNav: system_server rotation suggestion default hook ready");
        } catch (Throwable failure) {
            XposedBridge.log("FoldNav: system_server rotation hook unavailable " + failure);
        }
    }

    private int resolveSystemServerRroHeight(String pkg, boolean inner) {
        int cached = inner ? sysPortRroCache : sysOuterRroCache;
        if (cached != -2) return cached;
        try {
            Class<?> atClass = Class.forName("android.app.ActivityThread");
            Object thread = XposedHelpers.callStaticMethod(atClass, "currentActivityThread");
            if (thread == null) return -1;
            Context sysCtx = (Context) XposedHelpers.callMethod(thread, "getSystemContext");
            if (sysCtx == null) return -1;
            android.content.pm.PackageManager pm = sysCtx.getPackageManager();
            if (pm == null) return -1;
            try {
                android.content.pm.PackageInfo info = pm.getPackageInfo(pkg, 0);
                if (info == null) {
                    if (inner) sysPortRroCache = 0; else sysOuterRroCache = 0;
                    return 0;
                }
                long vc = info.getLongVersionCode();
                int h;
                if (inner) {
                    h = (vc == 1L) ? 110 : ((vc >= 60L && vc <= 138L) ? (int) vc : 0);
                    sysPortRroCache = h;
                } else {
                    h = (vc >= 56L && vc <= 124L) ? (int) vc : 0;
                    sysOuterRroCache = h;
                }
                return h;
            } catch (android.content.pm.PackageManager.NameNotFoundException notInstalled) {
                if (inner) sysPortRroCache = 0; else sysOuterRroCache = 0;
                return 0;
            }
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static int detectActiveRroHeight(Context context, String pkg, int minVc, int maxVc) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(pkg, 0);
            if (info == null) return -1;
            long vc = info.getLongVersionCode();
            if (vc == 1L && "local.foldnav.overlay.innerbar".equals(pkg)) return 110;
            if (vc >= minVc && vc <= maxVc) return (int) vc;
            return -1;
        } catch (Throwable ignored) {
            return -1;
        }
    }

    private static boolean isLandscapeRotation(int rotation) {
        return rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270;
    }

    private void install(Context context, ClassLoader loader, Bundle config) {
        boolean masterEnabled = config.getBoolean("enabled");
        compact = masterEnabled && config.getBoolean("compact");
        clear = masterEnabled && config.getBoolean("clear");
        notifWidthComp = masterEnabled && config.getBoolean("notifWidthComp");
        hidePill = masterEnabled && config.getBoolean("hide");
        portHeight = Math.max(72, Math.min(140, config.getInt("height", 96)));
        landHeight = Math.max(48, Math.min(140, config.getInt("landHeight", 76)));

        int rroPort = masterEnabled ? detectActiveRroHeight(context, "local.foldnav.overlay.innerbar", 60, 160) : -1;
        int rroLand = masterEnabled ? detectActiveRroHeight(context, "local.foldnav.overlay.innerbar.land", 24, 160) : -1;
        int rroOuter = masterEnabled ? detectActiveRroHeight(context, "local.foldnav.overlay.outerbar", 56, 130) : -1;
        if (rroPort > 0) {
            compact = true;
            portHeight = rroPort;
            landHeight = rroLand > 0 ? rroLand : rroPort;
            XposedBridge.log("FoldNav: rroActive port=" + portHeight + " land=" + landHeight
                    + (rroOuter > 0 ? (" outer=" + rroOuter) : "") + " -> lock compact=true");
        }
        if (rroOuter > 0) {
            outerCompact = true;
            outerHeight = rroOuter;
            // Route 3 borrow mode: keep StatusBar visual window >= 92px & clock centered at y~62px
            // (aligned with the centered physical lens & Super Island), while reporting smaller
            // status_bar_height / Insets / DisplayCutout safeInsetTop to reclaim app forehead space.
            outerVisualH = Math.max(outerHeight, 92);
            outerPadBottom = outerVisualH >= 104 ? 4 : 0;
            outerPadTop = Math.max(8, Math.min(34, 124 - outerVisualH + outerPadBottom));
        }
        portVisualH = Math.max(portHeight, MIN_VISUAL_H);
        landVisualH = Math.max(landHeight, MIN_VISUAL_H);

        rotationMode = masterEnabled
                ? config.getInt("rotationMode", config.getBoolean("rotation", true) ? ROTATION_INNER_ONLY : ROTATION_OFF)
                : ROTATION_OFF;
        mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());

        // Always attach fold listener, rotation hooks, gesture-pill draw hook & live reload receiver
        // so rotation mode and gesture pill visibility hot-switch in 0ms without restarting SystemUI.
        android.hardware.display.DisplayManager dm =
                context.getSystemService(android.hardware.display.DisplayManager.class);
        if (dm != null) {
            Display def = dm.getDisplay(Display.DEFAULT_DISPLAY);
            innerScreen = def != null && isInner(def);
            folded = !innerScreen;
            dm.registerDisplayListener(new android.hardware.display.DisplayManager.DisplayListener() {
                @Override public void onDisplayAdded(int displayId) {}
                @Override public void onDisplayRemoved(int displayId) {}
                @Override public void onDisplayChanged(int displayId) {
                    if (displayId != Display.DEFAULT_DISPLAY) return;
                    Display d = dm.getDisplay(Display.DEFAULT_DISPLAY);
                    boolean nowInner = d != null && isInner(d);
                    innerScreen = nowInner;
                    if (lastFoldState == null) folded = !nowInner;
                    if (!nowInner && rotationMode == ROTATION_INNER_ONLY) {
                        hideRotationButtonsNow();
                    }
                }
            }, mainHandler);
        }
        installFoldStateHook(loader);
        installHidePillHook(loader);
        installRotationHooks(loader);
        registerSysUiHotReloadReceiver(context);

        if (clear) {
            android.content.ContentResolver resolver = context.getContentResolver();
            gestureMode = Settings.Secure.getInt(resolver, "navigation_mode", -1) == 2;
            resolver.registerContentObserver(Settings.Secure.getUriFor("navigation_mode"), false,
                    new android.database.ContentObserver(mainHandler) {
                        @Override public void onChange(boolean selfChange) {
                            gestureMode = Settings.Secure.getInt(resolver, "navigation_mode", -1) == 2;
                        }
                    });
        }
        if (compact || outerCompact || notifWidthComp) {
            if (compact || outerCompact) {
                int maxPortPad = Math.max(0, portVisualH - 44);
                int maxLandPad = Math.max(0, landVisualH - 44);
                int fallbackPortPad = Math.max(0, Math.min(maxPortPad, portVisualH - 68));
                int fallbackLandPad = Math.max(0, Math.min(maxLandPad, landVisualH - 52));
                portPadding = Math.max(0, Math.min(maxPortPad, config.getInt("portPad", fallbackPortPad)));
                landPadding = Math.max(0, Math.min(maxLandPad, config.getInt("landPad", fallbackLandPad)));
            }
            installDimensions(context, loader);
        }
        if (compact || outerCompact) {
            hook("com.android.internal.policy.SystemBarUtils", loader, "getStatusBarHeight",
                    Context.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    if (!(call.getResult() instanceof Integer)) return;
                    Context target = (Context) call.args[0];
                    Display display;
                    try {
                        display = target.getDisplay();
                    } catch (UnsupportedOperationException ignored) {
                        return;
                    }
                    if (display == null) return;
                    if (compact && isInner(display)) {
                        boolean land = isLandscapeRotation(display.getRotation());
                        call.setResult(land ? landVisualH : portVisualH);
                    } else if (outerCompact && isOuter(display) && !isLandscapeRotation(display.getRotation())) {
                        call.setResult(outerVisualH);
                    }
                }
            });
            hook("com.android.internal.policy.SystemBarUtils", loader, "getStatusBarHeightForRotation",
                    Context.class, int.class, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    if (!(call.getResult() instanceof Integer)) return;
                    Context target = (Context) call.args[0];
                    Display display;
                    try {
                        display = target.getDisplay();
                    } catch (UnsupportedOperationException ignored) {
                        return;
                    }
                    if (display == null) return;
                    if (compact && isInner(display)) {
                        int rot = (int) call.args[1];
                        boolean land = isLandscapeRotation(rot);
                        call.setResult(land ? landVisualH : portVisualH);
                    } else if (outerCompact && isOuter(display) && !isLandscapeRotation((int) call.args[1])) {
                        call.setResult(outerVisualH);
                    }
                }
            });
        }
        XposedBridge.log("FoldNav: configured clear=" + clear + " compact=" + compact
                + " notifWidthComp=" + notifWidthComp
                + " port=" + portHeight + "(vis=" + portVisualH + ",pad=" + portPadding + ")"
                + " land=" + landHeight + "(vis=" + landVisualH + ",pad=" + landPadding + ")"
                + (outerCompact ? (" outer=" + outerHeight + "(vis=" + outerVisualH + ",top=" + outerPadTop + ",bot=" + outerPadBottom + ")") : "")
                + " rotationMode=" + rotationMode);
        if (!compact && !outerCompact && !clear) return;
        XC_MethodHook windowHook = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                if (!(call.args[1] instanceof WindowManager.LayoutParams)) return;
                WindowManager.LayoutParams params = (WindowManager.LayoutParams) call.args[1];
                boolean island = compact && params.type == 2009
                        && "DynamicIslandWindow".contentEquals(params.getTitle());
                if (params.type != STATUS && params.type != NAVIGATION && !island) return;
                if (params.type == STATUS && !compact && !outerCompact) return;
                if (params.type == NAVIGATION && !clear) return;
                try {
                    View view = (View) call.args[0];
                    Display display = view.getDisplay();
                    if (display == null) display = ((WindowManager) call.thisObject).getDefaultDisplay();
                    if (display == null) return;
                    if (island) {
                        installIsland(view);
                        return;
                    }
                    if (params.type == NAVIGATION && !gestureMode) return;
                    boolean curLand = isLandscapeRotation(display.getRotation());
                    adjust(params, display, curLand);
                    Object[] rotations = (Object[]) XposedHelpers.getObjectField(params, "paramsForRotation");
                    if (rotations == null) return;
                    for (int i = 0; i < rotations.length; i++) {
                        if (rotations[i] instanceof WindowManager.LayoutParams) {
                            adjust((WindowManager.LayoutParams) rotations[i], display, isLandscapeRotation(i));
                        }
                    }
                } catch (Throwable failure) {
                    if (!reportedFailure) XposedBridge.log("FoldNav: layout " + failure);
                    reportedFailure = true;
                }
            }
        };
        for (String method : new String[]{"addView", "updateViewLayout"}) {
            hook("android.view.WindowManagerImpl", loader, method, View.class,
                    ViewGroup.LayoutParams.class, windowHook);
        }
    }

    private void installHidePillHook(ClassLoader loader) {
        hook(UI + ".navigationbar.gestural.NavigationHandle", loader, "onDraw",
                Canvas.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                if (call.thisObject instanceof View) {
                    navHandleViews.add((View) call.thisObject);
                }
                if (hidePill) {
                    call.setResult(null);
                }
            }
        });
    }

    private void invalidateNavHandlesNow() {
        Runnable task = () -> {
            View[] snapshot;
            synchronized (navHandleViews) {
                snapshot = navHandleViews.toArray(new View[0]);
            }
            for (View v : snapshot) {
                if (v != null) {
                    try { v.invalidate(); } catch (Throwable ignored) {}
                }
            }
        };
        if (mainHandler == null || android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            task.run();
        } else {
            mainHandler.post(task);
        }
    }

    private void registerSysUiHotReloadReceiver(Context context) {
        try {
            android.content.BroadcastReceiver receiver = new android.content.BroadcastReceiver() {
                @Override public void onReceive(Context c, android.content.Intent intent) {
                    try {
                        Bundle cfg = context.getContentResolver().call(
                                Uri.parse("content://local.foldnav.settings"), "hot_reload", null, null);
                        if (cfg == null) return;
                        boolean master = cfg.getBoolean("enabled");
                        boolean newHide = master && cfg.getBoolean("hide");
                        int newRot = master ? cfg.getInt("rotationMode", ROTATION_OFF) : ROTATION_OFF;
                        boolean hideChanged = (newHide != hidePill);
                        hidePill = newHide;
                        rotationMode = newRot;
                        if (hideChanged) invalidateNavHandlesNow();
                        if (newRot == ROTATION_OFF
                                || (newRot == ROTATION_INNER_ONLY && (folded || !innerScreen))) {
                            hideRotationButtonsNow();
                        }
                        XposedBridge.log("FoldNav: hot-reload hide=" + hidePill + " rotationMode=" + rotationMode);
                    } catch (Throwable t) {
                        XposedBridge.log("FoldNav: hot-reload failed " + t);
                    }
                }
            };
            context.registerReceiver(receiver,
                    new android.content.IntentFilter("local.foldnav.ACTION_RELOAD_SYSUI"),
                    null, mainHandler, Context.RECEIVER_EXPORTED);
        } catch (Throwable t) {
            XposedBridge.log("FoldNav: hot-reload receiver failed " + t);
        }
    }

    private void installFoldStateHook(ClassLoader loader) {
        try {
            Class<?> deviceState = XposedHelpers.findClassIfExists(
                    "android.hardware.devicestate.DeviceState", loader);
            if (deviceState == null) {
                XposedBridge.log("FoldNav: DeviceState class unavailable");
                return;
            }
            XposedHelpers.findAndHookMethod(
                    UI + ".statusbar.phone.FoldStateListener", loader,
                    "onDeviceStateChanged", deviceState, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    if (call.args[0] == null) return;
                    try {
                        boolean nowFolded = (Boolean) XposedHelpers.callMethod(call.args[0], "hasProperty", 11);
                        Boolean prev = lastFoldState;
                        if (prev != null && prev == nowFolded) return;
                        lastFoldState = nowFolded;
                        folded = nowFolded;
                        innerScreen = !nowFolded;
                        if (nowFolded && rotationMode == ROTATION_INNER_ONLY) {
                            hideRotationButtonsNow();
                        }
                    } catch (Throwable failure) {
                        XposedBridge.log("FoldNav: fold callback failed " + failure);
                    }
                }
            });
        } catch (Throwable failure) {
            XposedBridge.log("FoldNav: fold hook unavailable " + failure);
        }
    }

    private void installRotationHooks(ClassLoader loader) {
        hook(UI + ".navigationbar.views.NavigationBar", loader, "onRotationProposal",
                int.class, boolean.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                Display display = null;
                try {
                    View view = (View) XposedHelpers.getObjectField(call.thisObject, "mView");
                    if (view != null) {
                        display = view.getDisplay();
                        Object ctrl = XposedHelpers.callMethod(view, "getRotationButtonController");
                        if (ctrl != null) rotationControllers.add(ctrl);
                    }
                } catch (Throwable ignored) {}
                if (rotationMode == ROTATION_OFF) {
                    call.setResult(null);
                    return;
                }
                if (rotationMode == ROTATION_INNER_ONLY
                        && (folded || !innerScreen || (display != null && !isInner(display)))) {
                    call.setResult(null);
                }
            }
        });
        hook(UI + ".shared.rotation.RotationButtonController", loader,
                "setRotateSuggestionButtonState", boolean.class, boolean.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                if (call.thisObject != null) rotationControllers.add(call.thisObject);
                if (!Boolean.TRUE.equals(call.args[0])) return;
                if (rotationMode == ROTATION_OFF
                        || (rotationMode == ROTATION_INNER_ONLY && (folded || !innerScreen))) {
                    call.setResult(null);
                }
            }
        });
        XposedBridge.log("FoldNav: fold+rotation hooks ready");
    }

    private void hideRotationButtonsNow() {
        Runnable task = () -> {
            Object[] snapshot;
            synchronized (rotationControllers) {
                snapshot = rotationControllers.toArray();
            }
            for (Object ctrl : snapshot) {
                if (ctrl == null) continue;
                try {
                    XposedHelpers.callMethod(ctrl, "setRotateSuggestionButtonState", false, true);
                    if (!reportedFoldHide) {
                        XposedBridge.log("FoldNav: instant hide rotation button on fold");
                        reportedFoldHide = true;
                    }
                } catch (Throwable failure) {
                    XposedBridge.log("FoldNav: hide rotation failed " + failure);
                }
            }
        };
        if (mainHandler == null || android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            task.run();
        } else {
            mainHandler.postAtFrontOfQueue(task);
        }
    }

    private void installDimensions(Context context, ClassLoader loader) {
        Resources res = context.getResources();
        int bar = (compact || outerCompact) ? res.getIdentifier("status_bar_height", "dimen", "android") : 0;
        int portrait = (compact || outerCompact) ? res.getIdentifier("status_bar_height_portrait", "dimen", "android") : 0;
        int landscape = (compact || outerCompact) ? res.getIdentifier("status_bar_height_landscape", "dimen", "android") : 0;
        int top = (compact || outerCompact) ? res.getIdentifier("status_bar_padding_top", "dimen", UI) : 0;
        int bottom = (compact || outerCompact) ? res.getIdentifier("status_bar_padding_bottom", "dimen", UI) : 0;
        int notifW = notifWidthComp ? res.getIdentifier("notification_panel_width", "dimen", UI) : 0;
        int notifLockW = notifWidthComp ? res.getIdentifier("notification_panel_width_lockscreen", "dimen", UI) : 0;
        int notifOuterW = notifWidthComp ? res.getIdentifier("notification_panel_width_outer_port", "dimen", UI) : 0;
        int qsW = notifWidthComp ? res.getIdentifier("qs_panel_width", "dimen", UI) : 0;
        XC_MethodHook dimensions = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam call) {
                int id = (int) call.args[0];
                if (id == 0 || call.hasThrowable()) return;
                boolean isNotifDimen = notifWidthComp && (id == notifW || id == notifLockW || id == notifOuterW || id == qsW);
                boolean isBarDimen = (compact || outerCompact)
                        && (id == bar || id == portrait || id == landscape || id == top || id == bottom);
                if (!isNotifDimen && !isBarDimen) return;
                Resources resources = (Resources) call.thisObject;
                android.util.DisplayMetrics metrics = resources.getDisplayMetrics();
                boolean matchInner = innerSize(metrics.widthPixels, metrics.heightPixels);
                boolean matchOuter = !matchInner && outerSize(metrics.widthPixels, metrics.heightPixels);
                if (!matchInner && !matchOuter) return;

                if (isNotifDimen) {
                    if (metrics.densityDpi <= 0 || metrics.densityDpi >= 440) return;
                    if (!UI.equals(resources.getResourcePackageName(id))) return;
                    Object resultObj = call.getResult();
                    if (resultObj instanceof Number) {
                        float origPx = ((Number) resultObj).floatValue();
                        if (origPx <= 0f) return; // Keep match_parent (-1) untouched.
                        float maxAllowed = Math.max(origPx, metrics.widthPixels - 40f);
                        float compensated = Math.min(maxAllowed, origPx * (440f / metrics.densityDpi));
                        if (resultObj instanceof Float) call.setResult(compensated);
                        else call.setResult(Math.round(compensated));
                        if (!reportedNotifComp) {
                            XposedBridge.log("FoldNav: compensated shade panel width "
                                    + Math.round(origPx) + " -> " + Math.round(compensated)
                                    + " px (dpi=" + metrics.densityDpi + ", w=" + metrics.widthPixels + ")");
                            reportedNotifComp = true;
                        }
                    }
                    return;
                }

                if ((id == top || id == bottom) && !UI.equals(resources.getResourcePackageName(id))) return;

                int value;
                if (matchInner) {
                    if (!compact || !innerScreen || folded || id == bottom) return;
                    boolean isLand = metrics.widthPixels > metrics.heightPixels;
                    if (id == top) {
                        value = isLand ? landPadding : portPadding;
                    } else if (id == portrait) {
                        value = portVisualH;
                    } else if (id == landscape) {
                        value = landVisualH;
                    } else {
                        value = isLand ? landVisualH : portVisualH;
                    }
                } else {
                    if (!outerCompact || (innerScreen && !folded)) return;
                    if (metrics.widthPixels > metrics.heightPixels || id == landscape) return;
                    if (id == top) {
                        value = outerPadTop;
                    } else if (id == bottom) {
                        value = outerPadBottom;
                    } else {
                        value = outerVisualH;
                    }
                }
                if (call.getResult() instanceof Float) call.setResult((float) value);
                else call.setResult(value);
            }
        };
        for (String name : new String[]{"getDimensionPixelSize", "getDimensionPixelOffset", "getDimension"}) {
            hook("android.content.res.Resources", loader, name, int.class, dimensions);
        }
    }

    private void installIsland(View root) {
        if (islandBase != null) return;
        String name = "miui.systemui.dynamicisland.window.content.DynamicIslandBaseContentView";
        Class<?> base = XposedHelpers.findClassIfExists(name, root.getContext().getClassLoader());
        if (base == null) base = XposedHelpers.findClassIfExists(name, root.getClass().getClassLoader());
        if (base == null) return;
        XposedHelpers.findAndHookMethod(base, "updateMarginTop", View.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                View content = (View) call.thisObject;
                Display display = content.getDisplay();
                if (display == null || !isInner(display)) return;
                boolean isLand = isLandscapeRotation(display.getRotation());
                int curH = isLand ? landVisualH : portVisualH;
                int curPad = isLand ? landPadding : portPadding;
                int pill = XposedHelpers.getIntField(content, "islandViewHeight");
                if (pill <= 0) return;
                // Center the floating island pill on the status bar clock row, keeping at least 12px top clearance.
                int centerY = (curH + curPad - 3) / 2;
                int margin = Math.max(12, centerY - pill / 2);
                XposedHelpers.setIntField(content, "islandViewMarginTop", margin);
                if (!reportedIsland) XposedBridge.log("FoldNav: native island margin=" + margin);
                reportedIsland = true;
            }
        });
        islandBase = base;
        XposedBridge.log("FoldNav: island layout hook ready");
    }

    private static boolean isInner(Display display) {
        if (display == null) return false;
        Display.Mode mode = display.getMode();
        return mode != null && innerSize(mode.getPhysicalWidth(), mode.getPhysicalHeight());
    }

    private static boolean isOuter(Display display) {
        if (display == null) return false;
        Display.Mode mode = display.getMode();
        return mode != null && outerSize(mode.getPhysicalWidth(), mode.getPhysicalHeight());
    }

    private static boolean innerSize(int width, int height) {
        return Math.min(width, height) == 1672 && Math.max(width, height) == 2364;
    }

    private static boolean outerSize(int width, int height) {
        return Math.min(width, height) == 1168 && Math.max(width, height) == 1712;
    }

    private void adjust(WindowManager.LayoutParams params, Display display, boolean isLand) {
        boolean top = params.type == STATUS;
        boolean innerDisp = isInner(display);
        boolean outerDisp = !innerDisp && isOuter(display);
        if (top && !((innerDisp && compact) || (outerDisp && outerCompact && !isLand))) return;
        Object[] providers = (Object[]) XposedHelpers.getObjectField(params, "providedInsets");
        if (providers == null) return;
        int targetH = outerDisp ? outerHeight : (isLand ? landHeight : portHeight);
        int visualH = outerDisp ? outerVisualH : (isLand ? landVisualH : portVisualH);
        for (Object provider : providers) {
            if (provider == null) continue;
            int type = (Integer) XposedHelpers.callMethod(provider, "getType");
            if (top && (type == WindowInsets.Type.statusBars() || type == WindowInsets.Type.tappableElement())) {
                XposedHelpers.callMethod(provider, "setInsetsSize", Insets.of(0, targetH, 0, 0));
                if (params.height > 0 && params.height <= 140) params.height = visualH;
                if (innerDisp && !reportedTop) {
                    XposedBridge.log("FoldNav: top port=" + portHeight + "(vis=" + portVisualH
                            + ") land=" + landHeight + "(vis=" + landVisualH + ")");
                    reportedTop = true;
                } else if (outerDisp && !reportedOuterTop) {
                    XposedBridge.log("FoldNav: outer top=" + outerHeight + "(vis=" + outerVisualH + ")");
                    reportedOuterTop = true;
                }
            } else if (!top && type == WindowInsets.Type.navigationBars()) {
                XposedHelpers.callMethod(provider, "setInsetsSize", Insets.NONE);
                if (!reportedBottom) XposedBridge.log("FoldNav: bottom=0");
                reportedBottom = true;
            }
        }
    }

    private static void hook(String owner, ClassLoader loader, String method, Object... signature) {
        try {
            XposedHelpers.findAndHookMethod(owner, loader, method, signature);
        } catch (Throwable failure) {
            XposedBridge.log("FoldNav: " + method + " unavailable " + failure);
        }
    }
}
