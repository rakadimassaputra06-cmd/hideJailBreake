package com.raka.hidejailbreak;

import android.content.res.Resources;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Set;
import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class MainHook implements IXposedHookLoadPackage {

    private static final Set<String> TARGET_LABELS = new HashSet<>(Arrays.asList(
            "Mode jailbreak",
            "Jailbreak mode",
            "Jailbreak Mode"
    ));

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) throws Throwable {
        if (lpparam.appInfo == null || lpparam.classLoader == null) {
            return;
        }

        if ("android".equals(lpparam.packageName) || "com.raka.hidejailbreak".equals(lpparam.packageName)) {
            return;
        }

        boolean composeHooked = hookComposeLabelText(lpparam);
        if (!composeHooked) {
            hookResourcesFallback(lpparam);
        }
    }

    private boolean hookComposeLabelText(XC_LoadPackage.LoadPackageParam lpparam) {
        int hookedCount = 0;
        try {
            Class<?> composerClass = XposedHelpers.findClassIfExists(
                    "androidx.compose.runtime.Composer",
                    lpparam.classLoader
            );
            if (composerClass == null) {
                return false;
            }

            Object pathList = XposedHelpers.getObjectField(lpparam.classLoader, "pathList");
            Object[] dexElements = (Object[]) XposedHelpers.getObjectField(pathList, "dexElements");
            if (dexElements == null) {
                return false;
            }

            for (Object element : dexElements) {
                Object dexFile = XposedHelpers.getObjectField(element, "dexFile");
                if (dexFile == null) continue;

                @SuppressWarnings("unchecked")
                Enumeration<String> entries = (Enumeration<String>) XposedHelpers.callMethod(dexFile, "entries");
                if (entries == null) continue;

                while (entries.hasMoreElements()) {
                    String className = entries.nextElement();
                    if (className.startsWith("androidx.")
                            || className.startsWith("kotlin.")
                            || className.startsWith("kotlinx.")
                            || className.startsWith("android.")
                            || className.startsWith("java.")) {
                        continue;
                    }

                    Class<?> clazz = XposedHelpers.findClassIfExists(className, lpparam.classLoader);
                    if (clazz == null) continue;

                    for (Method method : clazz.getDeclaredMethods()) {
                        if (!Modifier.isStatic(method.getModifiers())) continue;
                        Class<?>[] params = method.getParameterTypes();
                        // Signature @Composable fun LabelText(label: String)
                        if (params.length == 3
                                && params[0] == String.class
                                && params[1] == composerClass
                                && params[2] == int.class) {

                            XposedBridge.hookMethod(method, new XC_MethodHook() {
                                @Override
                                protected void beforeHookedMethod(MethodHookParam param) {
                                    Object arg0 = param.args[0];
                                    if (arg0 instanceof String && TARGET_LABELS.contains(((String) arg0).trim())) {
                                        // Skip rendering kotak badge & teks sekaligus
                                        param.setResult(null);
                                    }
                                }
                            });
                            hookedCount++;
                        }
                    }
                }
            }
            XposedBridge.log("HideJailbreakBadge: hooked " + hookedCount + " Compose label(s) in " + lpparam.packageName);
        } catch (Throwable t) {
            XposedBridge.log("HideJailbreakBadge error: " + t.getMessage());
        }
        return hookedCount > 0;
    }

    private void hookResourcesFallback(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    Resources.class,
                    "getString",
                    int.class,
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            Object result = param.getResult();
                            if (result instanceof String && TARGET_LABELS.contains(((String) result).trim())) {
                                param.setResult("");
                            }
                        }
                    }
            );
        } catch (Throwable t) {
            XposedBridge.log("HideJailbreakBadge fallback error: " + t.getMessage());
        }
    }
}
