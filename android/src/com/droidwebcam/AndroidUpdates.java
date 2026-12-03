package com.droidwebcam;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.function.Consumer;

final class AndroidUpdates {
    private static final String STARTUP = "startup_check";
    private final Activity activity;
    private final Button entry;
    private final SharedPreferences preferences;
    private final PackageInfo installed;
    private final Consumer<AppAppearance> onThemeSelected;
    private UpdateRelease available;
    private TextView statusView;
    private Button checkButton;
    private Button installButton;
    private String status = "";
    private boolean busy;

    AndroidUpdates(Activity activity, Button entry, Consumer<AppAppearance> onThemeSelected) {
        this.activity = activity;
        this.entry = entry;
        this.onThemeSelected = onThemeSelected;
        preferences = activity.getSharedPreferences("updates", Activity.MODE_PRIVATE);
        try {
            installed = activity.getPackageManager().getPackageInfo(
                    activity.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
        } catch (PackageManager.NameNotFoundException error) {
            throw new IllegalStateException("Could not read the installed app version.", error);
        }
    }

    void startupCheck() {
        if (preferences.getBoolean(STARTUP, true)) check(false);
    }

    AlertDialog show() {
        LinearLayout content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(24 * activity.getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding / 2, padding, padding / 2);
        LinearLayout themeRow = new LinearLayout(activity);
        themeRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView themeLabel = section(activity.getText(R.string.theme_heading), 0);
        LinearLayout.LayoutParams labelSize = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        labelSize.setMarginEnd(padding / 2);
        themeRow.addView(themeLabel, labelSize);
        RadioGroup themes = new RadioGroup(activity);
        themes.setOrientation(RadioGroup.HORIZONTAL);
        AppAppearance saved = AppAppearance.saved(activity);
        for (AppAppearance theme : AppAppearance.values()) {
            RadioButton option = new RadioButton(activity);
            option.setId(View.generateViewId());
            option.setText(theme.label);
            option.setMinHeight(padding * 2);
            themes.addView(option, new RadioGroup.LayoutParams(0, RadioGroup.LayoutParams.WRAP_CONTENT, 1));
            if (theme == saved) themes.check(option.getId());
            option.setOnClickListener(view -> {
                if (theme != AppAppearance.saved(activity)) onThemeSelected.accept(theme);
            });
        }
        themeRow.addView(themes, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        content.addView(themeRow);

        CheckBox splash = new CheckBox(activity);
        splash.setText("Show splash screen on launch");
        splash.setTextColor(activity.getColor(R.color.text));
        splash.setMinHeight(padding * 2);
        splash.setChecked(LaunchSplash.enabled(activity));
        splash.setOnCheckedChangeListener((view, enabled) -> LaunchSplash.setEnabled(activity, enabled));
        content.addView(splash);

        content.addView(section("Updates", padding));
        TextView version = new TextView(activity);
        version.setText("Installed version " + installed.versionName + "  ·  Preview");
        version.setTextColor(activity.getColor(R.color.text_muted));
        content.addView(version);
        Switch startup = new Switch(activity);
        startup.setText("Check for updates on startup");
        startup.setTextColor(activity.getColor(R.color.text));
        startup.setMinHeight(padding * 2);
        startup.setChecked(preferences.getBoolean(STARTUP, true));
        startup.setOnCheckedChangeListener((view, enabled) -> preferences.edit().putBoolean(STARTUP, enabled).apply());
        checkButton = new Button(activity);
        checkButton.setAllCaps(false);
        checkButton.setText("Check for updates");
        checkButton.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(R.color.icon_background)));
        checkButton.setOnClickListener(view -> check(true));
        if (activity.getResources().getConfiguration().screenWidthDp >= 600) {
            LinearLayout updateControls = new LinearLayout(activity);
            updateControls.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams startupSize = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
            startupSize.setMarginEnd(padding / 2);
            updateControls.addView(startup, startupSize);
            updateControls.addView(checkButton);
            content.addView(updateControls);
        } else {
            content.addView(startup);
            content.addView(checkButton);
        }
        statusView = new TextView(activity);
        statusView.setTextColor(activity.getColor(R.color.text_muted));
        statusView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        content.addView(statusView);
        installButton = new Button(activity);
        installButton.setAllCaps(false);
        installButton.setText("Download and install");
        installButton.setBackgroundTintList(ColorStateList.valueOf(activity.getColor(R.color.accent)));
        installButton.setTextColor(activity.getColor(R.color.accent_ink));
        installButton.setOnClickListener(view -> download());
        content.addView(installButton);
        ScrollView scroll = new ScrollView(activity);
        scroll.addView(content);
        AlertDialog dialog = new AlertDialog.Builder(activity).setTitle("Settings")
                .setView(scroll).setPositiveButton("Done", null).create();
        dialog.setOnDismissListener(ignored -> {
            statusView = null;
            checkButton = null;
            installButton = null;
        });
        refresh();
        dialog.show();
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(activity.getColor(R.color.panel));
        panel.setCornerRadius(padding * 0.75f);
        dialog.getWindow().setBackgroundDrawable(panel);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setAllCaps(false);
        return dialog;
    }

    private TextView section(CharSequence text, int padding) {
        TextView heading = new TextView(activity);
        heading.setText(text);
        heading.setTextColor(activity.getColor(R.color.text));
        heading.setTextSize(18);
        heading.setTypeface(null, Typeface.BOLD);
        heading.setAccessibilityHeading(true);
        heading.setPadding(0, padding / 2, 0, padding / 6);
        return heading;
    }

    private void check(boolean manual) {
        if (busy) return;
        busy = true;
        status = "Checking GitHub…";
        refresh();
        background(() -> {
            try {
                UpdateRelease result = UpdateRelease.check(installed.versionName);
                post(() -> {
                    available = result;
                    if (result != null) status = "Version " + result.version() + " is available.";
                    else status = manual ? "You’re up to date." : "";
                    busy = false;
                    refresh();
                });
            } catch (Exception error) {
                post(() -> finish(manual || statusView != null
                        ? "Could not check for updates. Check your internet connection and try again."
                        : ""));
            }
        });
    }

    private void download() {
        if (busy || available == null) return;
        if (!activity.getPackageManager().canRequestPackageInstalls()) {
            try {
                activity.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + activity.getPackageName())));
                finish("Allow app installs in Android settings, then return and tap Download and install again.");
            } catch (ActivityNotFoundException error) {
                finish("Android’s app installation permission is unavailable on this device.");
            }
            return;
        }
        UpdateRelease release = available;
        busy = true;
        status = "Downloading version " + release.version() + "…";
        refresh();
        background(() -> {
            try {
                File temporary = File.createTempFile("update-", ".apk", activity.getCacheDir());
                try {
                    release.download(temporary, percent -> post(() -> {
                        status = "Downloading version " + release.version() + "… " + percent + "%";
                        refresh();
                    }));
                    validateApk(temporary, release);
                    Files.move(temporary.toPath(), new File(activity.getCacheDir(), "update.apk").toPath(),
                            StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temporary.toPath());
                }
                post(this::openInstaller);
            } catch (Exception error) {
                post(() -> finish("Could not prepare the update. " + error.getLocalizedMessage()));
            }
        });
    }

    private void validateApk(File file, UpdateRelease release) throws IOException {
        PackageInfo apk = activity.getPackageManager().getPackageArchiveInfo(
                file.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (apk == null || !installed.packageName.equals(apk.packageName)
                || !release.version().equals(apk.versionName) || apk.getLongVersionCode() <= installed.getLongVersionCode()) {
            throw new IOException("The download is not a newer Droid Webcam APK.");
        }
        Signature[] expected = installed.signingInfo.getApkContentsSigners();
        if (apk.signingInfo == null || !Arrays.equals(expected, apk.signingInfo.getApkContentsSigners())) {
            throw new IOException("The update uses a different signing certificate.");
        }
    }

    private void openInstaller() {
        try {
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(UpdateFileProvider.APK, "application/vnd.android.package-archive");
            install.setClipData(ClipData.newRawUri("Droid Webcam update", UpdateFileProvider.APK));
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            activity.startActivity(install);
            finish("Confirm the update in Android’s installer.");
        } catch (ActivityNotFoundException | SecurityException error) {
            finish("Android could not open the package installer.");
        }
    }

    private void finish(String message) {
        busy = false;
        status = message;
        refresh();
    }

    private void refresh() {
        entry.setText(available == null ? "Settings" : "Update available");
        if (statusView == null) return;
        statusView.setText(status);
        statusView.setVisibility(status.isEmpty() ? View.GONE : View.VISIBLE);
        checkButton.setEnabled(!busy);
        installButton.setEnabled(!busy);
        installButton.setVisibility(available == null ? View.GONE : View.VISIBLE);
    }

    private void post(Runnable action) {
        activity.runOnUiThread(() -> {
            if (!activity.isDestroyed() && !activity.isFinishing()) action.run();
        });
    }

    private void background(Runnable operation) {
        new Thread(operation, "Droid Webcam updates").start();
    }
}
