package com.droidwebcam;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import java.util.List;

final class WebcamScreen {
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;

    final ScrollView root;
    final EditText invitation;
    final Spinner camera;
    final Spinner resolution;
    final Spinner fps;
    final Spinner quality;
    final Button action;
    final Button updates;

    private final Activity activity;
    private final LinearLayout content;
    private final TextView status;
    private final TextView detail;
    private StreamSession.Phase renderedPhase;

    WebcamScreen(Activity activity) {
        this.activity = activity;
        LinearLayout header = row();
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mark = new ImageView(activity);
        mark.setImageResource(R.drawable.brand_mark);
        mark.setBackground(background(R.color.icon_background, 14));
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        header.addView(mark, new LinearLayout.LayoutParams(dp(54), dp(54)));
        TextView title = label(activity.getText(R.string.app_name), 26, R.color.text, true);
        title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(0, WRAP, 1);
        titleSize.setMarginStart(dp(14));
        header.addView(title, titleSize);
        updates = new Button(activity);
        updates.setAllCaps(false);
        updates.setMinHeight(dp(48));
        updates.setTextColor(color(R.color.accent));
        updates.setText("Settings");
        updates.setBackground(buttonBackground(R.color.icon_background, R.color.panel));
        header.addView(updates);

        LinearLayout pairing = panel();
        heading(pairing, "Pair with your computer");
        add(pairing, label("Connect both devices to the same Wi-Fi.", 14, R.color.text_muted, false), 4);
        invitation = new EditText(activity);
        invitation.setSingleLine();
        invitation.setTextSize(15);
        invitation.setHint("One-time invitation");
        invitation.setTextColor(color(R.color.text));
        invitation.setHintTextColor(color(R.color.text_muted));
        invitation.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        invitation.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        invitation.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
                | EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        invitation.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        invitation.setSaveEnabled(false);
        invitation.setFilters(new InputFilter[] { new InputFilter.LengthFilter(192) });
        invitation.setMinHeight(dp(48));
        invitation.setPadding(dp(12), dp(8), dp(12), dp(8));
        invitation.setBackground(background(R.color.input_background, 10));
        invitation.setOnFocusChangeListener((view, focused) -> {
            ((GradientDrawable) view.getBackground()).setStroke(dp(focused ? 2 : 1),
                    color(focused ? R.color.accent : R.color.outline));
        });
        ((GradientDrawable) invitation.getBackground()).setStroke(dp(1), color(R.color.outline));
        add(pairing, invitation, 14);
        action = new Button(activity);
        action.setAllCaps(false);
        action.setTextSize(16);
        action.setMinHeight(dp(48));
        action.setTextColor(color(R.color.accent_ink));
        action.setBackground(buttonBackground(R.color.accent, R.color.outline));
        invitation.setOnEditorActionListener((view, id, event) ->
                id == EditorInfo.IME_ACTION_DONE && action.performClick());
        add(pairing, action, 6);

        LinearLayout capture = panel();
        heading(capture, "Capture settings");
        LinearLayout first = row();
        camera = selector(first, "Camera");
        resolution = selector(first, "Resolution");
        add(capture, first, 14);
        LinearLayout second = row();
        fps = selector(second, "Target FPS");
        quality = selector(second, "Image quality");
        add(capture, second, 8);

        LinearLayout connection = panel();
        status = label("", 16, R.color.accent, true);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        detail = label("", 14, R.color.text_muted, false);
        connection.addView(status);
        add(connection, detail, 3);
        LinearLayout form = column();
        form.addView(pairing);
        add(form, connection, 12);

        boolean wide = activity.getResources().getConfiguration().screenWidthDp >= 600;
        LinearLayout body = wide ? row() : column();
        if (wide) {
            body.addView(form, new LinearLayout.LayoutParams(0, WRAP, 1));
            LinearLayout.LayoutParams aside = new LinearLayout.LayoutParams(0, WRAP, 1);
            aside.setMarginStart(dp(12));
            body.addView(capture, aside);
        } else {
            body.addView(form);
            add(body, capture, 12);
        }
        content = column();
        int margin = dp(16);
        content.setPadding(margin, margin, margin, margin);
        content.addView(header);
        add(content, body, 14);
        root = new ScrollView(activity);
        root.setFillViewport(true);
        root.setBackgroundColor(color(R.color.background));
        root.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
        root.setFocusableInTouchMode(true);
        root.setDefaultFocusHighlightEnabled(false);
        root.addView(content);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            content.setPadding(margin + insets.getSystemWindowInsetLeft(),
                    margin + insets.getSystemWindowInsetTop(),
                    margin + insets.getSystemWindowInsetRight(),
                    margin + insets.getSystemWindowInsetBottom());
            return insets;
        });
        root.requestFocus();
    }

    void render(StreamSession.Phase phase, String description) {
        if (!description.contentEquals(detail.getText())) detail.setText(description);
        if (phase == renderedPhase) return;
        renderedPhase = phase;
        boolean active = phase == StreamSession.Phase.PAIRING || phase == StreamSession.Phase.OPENING_CAMERA
                || phase == StreamSession.Phase.STREAMING || phase == StreamSession.Phase.STOPPING;
        String title;
        switch (phase) {
            case CAMERA_SETUP: title = "Finding cameras"; break;
            case PAIRING: title = "Pairing"; break;
            case OPENING_CAMERA: title = "Opening camera"; break;
            case STREAMING: title = "Streaming"; break;
            case STOPPING: title = "Stopping"; break;
            case ERROR: title = "Needs attention"; break;
            default: title = "Ready to pair"; break;
        }
        status.setTextColor(color(phase == StreamSession.Phase.ERROR ? R.color.error : R.color.accent));
        status.setText(title);
        action.setText(active ? "Stop camera" : "Start camera");
        action.setEnabled(phase != StreamSession.Phase.STOPPING && phase != StreamSession.Phase.CAMERA_SETUP);
        invitation.setEnabled(!active);
        for (Spinner option : new Spinner[] { camera, resolution, fps, quality }) option.setEnabled(!active);
    }

    void clearKeyboard() {
        activity.getSystemService(InputMethodManager.class).hideSoftInputFromWindow(invitation.getWindowToken(), 0);
        root.requestFocus();
    }

    <T> void setItems(Spinner spinner, List<T> items) {
        ArrayAdapter<T> adapter = new ArrayAdapter<>(activity, android.R.layout.simple_spinner_item, items);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
    }

    static void onSelection(Spinner spinner, Runnable changed) {
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                changed.run();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {}
        });
    }

    private Spinner selector(LinearLayout parent, String name) {
        LinearLayout field = column();
        TextView caption = label(name, 13, R.color.text_muted, true);
        Spinner spinner = new Spinner(activity);
        spinner.setId(View.generateViewId());
        spinner.setMinimumHeight(dp(48));
        spinner.setContentDescription(name);
        caption.setLabelFor(spinner.getId());
        field.addView(caption);
        add(field, spinner, 2);
        LinearLayout.LayoutParams width = new LinearLayout.LayoutParams(0, WRAP, 1);
        if (parent.getChildCount() != 0) width.setMarginStart(dp(12));
        parent.addView(field, width);
        return spinner;
    }

    private void heading(LinearLayout parent, String title) {
        TextView text = label(title, 18, R.color.text, true);
        text.setAccessibilityHeading(true);
        parent.addView(text);
    }

    private TextView label(CharSequence text, int size, int tint, boolean medium) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color(tint));
        view.setTypeface(Typeface.create(medium ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private LinearLayout panel() {
        LinearLayout panel = column();
        panel.setBackground(background(R.color.panel, 16));
        panel.setPadding(dp(16), dp(13), dp(16), dp(13));
        return panel;
    }

    private GradientDrawable background(int tint, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color(tint));
        background.setCornerRadius(dp(radius));
        return background;
    }

    private RippleDrawable buttonBackground(int enabled, int disabled) {
        StateListDrawable fills = new StateListDrawable();
        fills.addState(new int[] { -android.R.attr.state_enabled }, background(disabled, 10));
        GradientDrawable focused = background(enabled, 10);
        focused.setStroke(dp(2), color(R.color.text));
        fills.addState(new int[] { android.R.attr.state_focused }, focused);
        fills.addState(new int[0], background(enabled, 10));
        return new RippleDrawable(ColorStateList.valueOf(0x24455B70), fills, null);
    }

    private void add(LinearLayout parent, View view, int margin) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(MATCH, WRAP);
        params.topMargin = dp(margin);
        parent.addView(view, params);
    }

    private LinearLayout column() {
        LinearLayout view = new LinearLayout(activity);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    private LinearLayout row() {
        return new LinearLayout(activity);
    }

    private int color(int resource) {
        return activity.getColor(resource);
    }

    private int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
