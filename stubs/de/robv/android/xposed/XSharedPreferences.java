package de.robv.android.xposed;

import java.io.File;
import java.util.Set;

/** Compile-only stub. Vector's legacy framework provides the real implementation at runtime. */
public class XSharedPreferences {
    public XSharedPreferences(String packageName, String prefFileName) {
    }

    public void reload() {
    }

    public File getFile() {
        return null;
    }

    public boolean getBoolean(String key, boolean defValue) {
        return defValue;
    }

    public Set<String> getStringSet(String key, Set<String> defValues) {
        return defValues;
    }
}
