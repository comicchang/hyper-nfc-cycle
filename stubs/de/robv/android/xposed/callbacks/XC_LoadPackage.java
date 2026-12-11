package de.robv.android.xposed.callbacks;

import android.content.pm.ApplicationInfo;

/** Compile-only stub. Vector's legacy framework provides the real implementation at runtime. */
public final class XC_LoadPackage {
    private XC_LoadPackage() {
    }

    public static class LoadPackageParam {
        public String packageName;
        public String processName;
        public ClassLoader classLoader;
        public ApplicationInfo appInfo;
        public boolean isFirstApplication;
    }
}
