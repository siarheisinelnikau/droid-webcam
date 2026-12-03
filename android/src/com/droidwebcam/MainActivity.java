package com.droidwebcam;

import android.Manifest;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.util.Size;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class MainActivity extends Activity {
    private static final int CAMERA_PERMISSION = 1;
    private static final int[] QUALITIES = { 55, 80, 95 };
    private static final String REOPEN_SETTINGS = "reopen_settings";
    private static boolean firstActivityInProcess = true;

    private WebcamScreen screen;
    private LaunchSplash splash;
    private StreamSession current;
    private AppAppearance appearance;
    private boolean destroyed;
    private boolean skippingSplashGesture;
    private boolean continueSplashAfterConfiguration;
    private boolean reopenSettings;

    @Override protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        appearance = AppAppearance.saved(base);
        applyOverrideConfiguration(appearance.overrideFor(base));
    }

    @Override public void onCreate(Bundle state) {
        setTheme(appearance.style);
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        getWindow().setBackgroundDrawableResource(R.color.background);
        screen = new WebcamScreen(this);
        FrameLayout surface = new FrameLayout(this);
        surface.addView(screen.root, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        AndroidUpdates updates = new AndroidUpdates(this, screen.updates, this::changeTheme);
        screen.updates.setOnClickListener(view -> updates.show());
        screen.setItems(screen.quality, Arrays.asList("Economy", "Balanced", "High"));
        screen.quality.setSelection(1);
        WebcamScreen.onSelection(screen.camera, this::refreshResolutions);
        WebcamScreen.onSelection(screen.resolution, this::refreshFps);
        screen.action.setOnClickListener(view -> {
            if (current == null) requestStart();
            else stopSession();
        });
        loadCameras(false);
        updates.startupCheck();

        boolean visibleLaunch = firstActivityInProcess || state == null
                || Boolean.TRUE.equals(getLastNonConfigurationInstance());
        firstActivityInProcess = false;
        if (visibleLaunch && LaunchSplash.enabled(this) && ValueAnimator.areAnimatorsEnabled()) {
            splash = new LaunchSplash(this, surface, screen.root, () -> splash = null);
        }
        setContentView(surface);
        if (splash == null) screen.root.requestFocus();
        if (state != null && state.getBoolean(REOPEN_SETTINGS)) surface.post(updates::show);
    }

    private void changeTheme(AppAppearance selected) {
        selected.save(this);
        if (selected == appearance) return;
        if (current != null) {
            Toast.makeText(this, R.string.theme_next_launch, Toast.LENGTH_SHORT).show();
            return;
        }
        reopenSettings = true;
        recreate();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(REOPEN_SETTINGS, reopenSettings);
    }

    private void loadCameras(boolean permissionJustGranted) {
        screen.render(StreamSession.Phase.CAMERA_SETUP, "Checking camera capabilities.");
        CameraManager manager = getSystemService(CameraManager.class);
        new Thread(() -> {
            try {
                List<CameraOptions.Camera> cameras = CameraOptions.enumerate(manager);
                runOnUiThread(() -> showCameras(cameras, permissionJustGranted));
            } catch (Exception error) {
                runOnUiThread(() -> showCameras(null, permissionJustGranted));
            }
        }, "Droid Webcam camera discovery").start();
    }

    private void showCameras(List<CameraOptions.Camera> cameras, boolean permissionJustGranted) {
        if (destroyed || isFinishing()) return;
        if (cameras == null) {
            showError("Could not list cameras. If prompted, allow camera access and try again.");
        } else {
            screen.setItems(screen.camera, cameras);
            refreshResolutions();
            if (cameras.isEmpty()) {
                showError("No compatible camera mode is available. If prompted, allow camera access and try again.");
            } else {
                screen.render(StreamSession.Phase.IDLE, permissionJustGranted
                        ? "Review the capture settings, then tap Start camera."
                        : "Start the desktop host to get an invitation.");
            }
        }
    }

    private void refreshResolutions() {
        CameraOptions.Camera camera = (CameraOptions.Camera) screen.camera.getSelectedItem();
        List<Size> sizes = new ArrayList<>();
        if (camera != null) {
            for (CameraOptions.Mode mode : camera.modes) {
                if (!sizes.contains(mode.size)) sizes.add(mode.size);
            }
        }
        Size previous = (Size) screen.resolution.getSelectedItem();
        screen.setItems(screen.resolution, sizes);
        int selected = sizes.indexOf(previous);
        if (selected >= 0) screen.resolution.setSelection(selected);
        refreshFps();
    }

    private void refreshFps() {
        CameraOptions.Camera camera = (CameraOptions.Camera) screen.camera.getSelectedItem();
        Size size = (Size) screen.resolution.getSelectedItem();
        Integer previous = (Integer) screen.fps.getSelectedItem();
        List<Integer> rates = new ArrayList<>();
        if (camera != null && size != null) {
            for (CameraOptions.Mode mode : camera.modes) {
                if (mode.size.equals(size)) rates.add(mode.fps);
            }
        }
        screen.setItems(screen.fps, rates);
        int selected = rates.indexOf(previous);
        if (selected >= 0) screen.fps.setSelection(selected);
    }

    private void requestStart() {
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] { Manifest.permission.CAMERA }, CAMERA_PERMISSION);
        } else {
            startSession();
        }
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != CAMERA_PERMISSION || isFinishing() || current != null) return;
        if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
            showError("Allow camera access to start streaming.");
        } else if (screen.camera.getCount() == 0) {
            loadCameras(true);
        } else {
            startSession();
        }
    }

    private void startSession() {
        try {
            CameraOptions.Camera camera = (CameraOptions.Camera) screen.camera.getSelectedItem();
            Size size = (Size) screen.resolution.getSelectedItem();
            Integer fps = (Integer) screen.fps.getSelectedItem();
            if (camera == null || size == null || fps == null) {
                throw new IOException("Choose a supported camera mode.");
            }
            CameraOptions.Mode selected = null;
            for (CameraOptions.Mode mode : camera.modes) {
                if (mode.size.equals(size) && mode.fps == fps) {
                    selected = mode;
                    break;
                }
            }
            if (selected == null) throw new IOException("Choose a supported frame rate.");
            CaptureSettings settings = new CaptureSettings(size.getWidth(), size.getHeight(), fps,
                    QUALITIES[screen.quality.getSelectedItemPosition()], camera.front);
            Connection.Invite invite = Connection.Invite.parse(screen.invitation.getText().toString());
            screen.invitation.setText("");
            screen.clearKeyboard();
            current = new StreamSession(getSystemService(CameraManager.class), invite, camera, selected,
                    settings, this::onStreamState);
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            screen.render(StreamSession.Phase.PAIRING, "Connecting to your computer.");
            current.start();
        } catch (IOException error) {
            showError(error.getMessage());
        }
    }

    private void showError(String detail) {
        screen.render(StreamSession.Phase.ERROR, detail);
    }

    private void stopSession() {
        if (current == null) return;
        screen.render(StreamSession.Phase.STOPPING, "Closing the connection.");
        current.requestStop();
    }

    private void onStreamState(StreamSession session, StreamSession.Phase phase, String detail) {
        if (destroyed || current != session) return;
        if (phase == StreamSession.Phase.IDLE || phase == StreamSession.Phase.ERROR) {
            current = null;
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        screen.render(phase, detail);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (splash != null && event.getAction() == KeyEvent.ACTION_DOWN) {
            switch (event.getKeyCode()) {
                case KeyEvent.KEYCODE_ESCAPE:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_SPACE:
                    splash.dismiss();
                    return true;
                case KeyEvent.KEYCODE_TAB:
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    splash.dismiss();
                    break;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            skippingSplashGesture = splash != null;
            if (skippingSplashGesture) splash.dismiss();
        }
        if (skippingSplashGesture) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                skippingSplashGesture = false;
            }
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override protected void onStop() {
        // A portrait launcher can recreate this activity before the landscape scene is visible.
        continueSplashAfterConfiguration = isChangingConfigurations() && splash != null;
        if (splash != null) splash.dismiss();
        stopSession();
        super.onStop();
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return continueSplashAfterConfiguration ? Boolean.TRUE : null;
    }

    @Override protected void onDestroy() {
        destroyed = true;
        if (splash != null) splash.dismiss();
        super.onDestroy();
    }
}
