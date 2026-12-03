package com.droidwebcam;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;

enum AppAppearance {
    DARK("dark", R.string.theme_dark, Configuration.UI_MODE_NIGHT_YES, R.style.Theme_DroidWebcam),
    LIGHT("light", R.string.theme_light, Configuration.UI_MODE_NIGHT_NO, R.style.Theme_DroidWebcam_Light);

    final int label;
    final int style;
    private final String key;
    private final int nightMode;

    AppAppearance(String key, int label, int nightMode, int style) {
        this.key = key;
        this.label = label;
        this.nightMode = nightMode;
        this.style = style;
    }

    static AppAppearance saved(Context context) {
        return LIGHT.key.equals(preferences(context).getString("theme", DARK.key)) ? LIGHT : DARK;
    }

    void save(Context context) {
        preferences(context).edit().putString("theme", key).apply();
    }

    Configuration overrideFor(Context base) {
        Configuration override = new Configuration();
        int mode = base.getResources().getConfiguration().uiMode;
        override.uiMode = (mode & ~Configuration.UI_MODE_NIGHT_MASK) | nightMode;
        return override;
    }

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("appearance", Context.MODE_PRIVATE);
    }
}
