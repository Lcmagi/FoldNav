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
    private static final int STATUS = 2000, NAVIGATION = 2019;
    private static final int ROTATION_OFF = 0, ROTATION_INNER_ONLY = 1, ROTATION_ALL = 2;
    private boolean compact, clear, reportedTop, reportedBottom, reportedFailure, reportedIsland, reportedFoldHide;
    private int height, padding, rotationMode = ROTATION_INNER_ONLY;
    private volatile boolean folded, innerScreen, gestureMode;
    private volatile Boolean lastFoldState;
    private Class<?> islandBase;
    private android.os.Handler mainHandler;
    private final java.util.Set<Object> rotationControllers =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>()));

    @Override public void handleLoadPackage(XC_LoadPackage.LoadPackageParam app) {
        if (!UI.equals(app.packageName) || !UI.equals(app.processName)) return;
        XposedHelpers.findAndHookMethod(android.app.Instrumentation.class,
                "callApplicationOnCreate", android.app.Application.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                Context context = (Context) call.args[0];
                if (!UI.equals(context.getPackageName())) return;
                try {
                    Bundle config = context.getContentResolver().call(
                            Uri.parse("content://local.foldnav.settings"), "load", null, null);
                    if (config != null && config.getBoolean("enabled")) install(context, app.classLoader, config);
                } catch (Throwable failure) {
                    XposedBridge.log("FoldNav: settings unavailable " + failure);
                }
            }
        });
    }

    private void install(Context context, ClassLoader loader, Bundle config) {
        compact = config.getBoolean("compact");
        clear = config.getBoolean("clear");
        height = Math.max(88, Math.min(140, config.getInt("height", 110)));
        rotationMode = config.getInt("rotationMode",
                config.getBoolean("rotation", true) ? ROTATION_INNER_ONLY : ROTATION_OFF);
        mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
        boolean needFoldState = compact || rotationMode != ROTATION_ALL;
        if (needFoldState) {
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
        }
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
        if (config.getBoolean("hide")) {
            hook(UI + ".navigationbar.gestural.NavigationHandle", loader, "onDraw",
                    Canvas.class, XC_MethodReplacement.DO_NOTHING);
        }
        if (rotationMode != ROTATION_ALL) {
            installRotationHooks(loader);
        }
        if (compact) {
            padding = Math.max(0, Math.min(height - 48, 58 + config.getInt("paddingDelta", -30)));
            installDimensions(context, loader);
            XC_MethodHook adjustHeight = new XC_MethodHook() {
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

                    if (isInner(display)) call.setResult(height);
                }
            };
            hook("com.android.internal.policy.SystemBarUtils", loader, "getStatusBarHeight",
                    Context.class, adjustHeight);
            hook("com.android.internal.policy.SystemBarUtils", loader, "getStatusBarHeightForRotation",
                    Context.class, int.class, adjustHeight);
        }
        XposedBridge.log("FoldNav: configured clear=" + clear + " compact=" + compact
                + " height=" + height + " rotationMode=" + rotationMode);
        if (!compact && !clear) return;
        XC_MethodHook windowHook = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                if (!(call.args[1] instanceof WindowManager.LayoutParams)) return;
                WindowManager.LayoutParams params = (WindowManager.LayoutParams) call.args[1];
                boolean island = compact && params.type == 2009
                        && "DynamicIslandWindow".contentEquals(params.getTitle());
                if (params.type != STATUS && params.type != NAVIGATION && !island) return;
                if (params.type == STATUS && !compact) return;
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
                    adjust(params, display);
                    Object[] rotations = (Object[]) XposedHelpers.getObjectField(params, "paramsForRotation");
                    if (rotations == null) return;
                    for (int i = 0; i < rotations.length; i++) {
                        if (rotations[i] instanceof WindowManager.LayoutParams)
                            adjust((WindowManager.LayoutParams) rotations[i], display);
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
                        // Property 11 == PROPERTY_FOLDABLE_DISPLAY_CONFIGURATION_OUTER_PRIMARY (matches FoldStateListener).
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
                    // force=true skips fade-out animation and calls FloatingRotationButton.hide() -> removeViewImmediate.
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
        int bar = res.getIdentifier("status_bar_height", "dimen", "android");
        int portrait = res.getIdentifier("status_bar_height_portrait", "dimen", "android");
        int landscape = res.getIdentifier("status_bar_height_landscape", "dimen", "android");
        int top = res.getIdentifier("status_bar_padding_top", "dimen", UI);
        XC_MethodHook dimensions = new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam call) {
                int id = (int) call.args[0];
                if (id == 0 || (id != bar && id != portrait && id != landscape && id != top) || call.hasThrowable()) return;
                Resources resources = (Resources) call.thisObject;
                android.util.DisplayMetrics metrics = resources.getDisplayMetrics();
                if (!innerSize(metrics.widthPixels, metrics.heightPixels)) return;
                // Plugin and SystemUI APKs can assign the same 0x7f ID to different resources.
                if (id == top && !UI.equals(resources.getResourcePackageName(id))) return;
                if (!innerScreen || folded) return;
                int value = id == top ? padding : height;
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
        // The plugin reads this field for both child margins and the collapse animation endpoint.
        XposedHelpers.findAndHookMethod(base, "updateMarginTop", View.class, new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                View content = (View) call.thisObject;
                Display display = content.getDisplay();
                if (display == null || !isInner(display)) return;
                int pill = XposedHelpers.getIntField(content, "islandViewHeight");
                if (pill <= 0 || pill > height) return;
                int margin = Math.max(0, Math.min(height - pill, (height + padding - pill) / 2));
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

    private static boolean innerSize(int width, int height) {
        return Math.min(width, height) == 1672 && Math.max(width, height) == 2364;
    }

    private void adjust(WindowManager.LayoutParams params, Display display) {
        boolean top = params.type == STATUS;
        if (top && !isInner(display)) return;
        Object[] providers = (Object[]) XposedHelpers.getObjectField(params, "providedInsets");
        if (providers == null) return;
        for (Object provider : providers) {
            if (provider == null) continue;
            int type = (Integer) XposedHelpers.callMethod(provider, "getType");
            if (top && (type == WindowInsets.Type.statusBars() || type == WindowInsets.Type.tappableElement())) {
                XposedHelpers.callMethod(provider, "setInsetsSize", Insets.of(0, height, 0, 0));
                if (params.height > 0 && params.height <= 140) params.height = height;
                if (!reportedTop) XposedBridge.log("FoldNav: top=" + height);
                reportedTop = true;
            } else if (!top && type == WindowInsets.Type.navigationBars()) {
                // Only the app inset changes. Keep the gesture window at its original size.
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
