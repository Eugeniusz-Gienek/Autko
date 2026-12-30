package io.github.eugeniusz_gienek.autko;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.LocaleManager;
import android.bluetooth.BluetoothAdapter;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.LocaleList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int ALLOW = 1, SWITCH_ON = 2, OPEN = 3, PLACE = 4, REMIND = 5;

    /** The top one is on the screen. */
    private final Deque<Page> pages = new ArrayDeque<>();
    private Session session;
    private LinearLayout frame, bar, example;
    /** What's on the screen is about a car that isn't there. */
    private boolean pretending;
    private ScrollView scroll;
    private boolean visible;
    private final Session.Listener news = this::changed;
    private Object backCallback;
    private Reading reading;

    interface Reading {
        void read(Uri uri);
    }

    private final BroadcastReceiver bluetoothChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_ON) session.start();
        }
    };

    @Override
    protected void attachBaseContext(Context base) {
        // Android 13 has a setting for that and does it by itself
        String tag = Build.VERSION.SDK_INT >= 33 ? "" : Store.language(base);
        if (!tag.isEmpty()) {
            Configuration configuration = new Configuration(base.getResources().getConfiguration());
            configuration.setLocales(new LocaleList(Locale.forLanguageTag(tag)));
            base = base.createConfigurationContext(configuration);
        }
        super.attachBaseContext(base);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = Session.get(this);
        frame = Look.column(this);
        frame.setBackgroundColor(getColor(R.color.ground));
        bar = Look.row(this);
        frame.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        example = example();
        frame.addView(example, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setDefaultFocusHighlightEnabled(false);
        frame.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(frame);
        edges();
        open(new HomePage(this));
    }

    /** Up to the edges of the screen, but nothing important below the camera or the navigation. */
    @SuppressWarnings("deprecation")
    private void edges() {
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            int light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) controller.setSystemBarsAppearance(dark ? 0 : light, light);
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
            if (!dark) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            frame.setSystemUiVisibility(flags);
        }
        frame.setOnApplyWindowInsetsListener((view, insets) -> {
            int left, top, right, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                Insets all = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = all.left; top = all.top; right = all.right; bottom = all.bottom;
            } else {
                left = insets.getSystemWindowInsetLeft(); top = insets.getSystemWindowInsetTop();
                right = insets.getSystemWindowInsetRight(); bottom = insets.getSystemWindowInsetBottom();
            }
            frame.setPadding(left, top, right, 0);
            scroll.setPadding(0, 0, 0, bottom);
            return insets;
        });
    }

    // ---- Pages

    void open(Page page) {
        if (visible && !pages.isEmpty()) pages.peek().hidden();
        pages.push(page);
        show();
    }

    void back() {
        if (pages.size() < 2) return;
        if (visible) pages.peek().hidden();
        pages.pop();
        show();
    }

    void home() {
        if (pages.size() < 2) return;
        if (visible) pages.peek().hidden();
        while (pages.size() > 1) pages.pop();
        show();
    }

    private void show() {
        Page page = pages.peek();
        page.body = Look.column(this);
        int side = Look.dp(this, 20);
        page.body.setPadding(side, Look.dp(this, 4), side, Look.dp(this, 28));
        page.build();
        // On a tablet nobody wants to read lines from one end to the other
        LinearLayout middle = Look.column(this);
        middle.setGravity(Gravity.CENTER_HORIZONTAL);
        int most = Look.dp(this, 640), wide = getResources().getDisplayMetrics().widthPixels;
        middle.addView(page.body, new LinearLayout.LayoutParams(wide > most ? most : ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.removeAllViews();
        scroll.addView(middle);
        scroll.scrollTo(0, 0);
        bar();
        backs();
        if (visible) page.shown();
    }

    private void bar() {
        bar.removeAllViews();
        boolean home = pages.size() == 1;
        int side = Look.dp(this, 8);
        bar.setPadding(home ? Look.dp(this, 20) : side, side, side, side);
        if (!home) bar.addView(symbol(R.drawable.ic_back, R.string.back, this::back));
        TextView title = Look.bold(this, pages.peek().title(), 22);
        if (Build.VERSION.SDK_INT >= 28) title.setAccessibilityHeading(true);
        LinearLayout.LayoutParams wide = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        if (!home) wide.setMarginStart(Look.dp(this, 4));
        bar.addView(title, wide);
        if (home) bar.addView(symbol(R.drawable.ic_menu, R.string.menu, () -> open(new MenuPage(this))));
    }

    /** On every page as long as it's about an example, so that nobody takes it for the own car. */
    private LinearLayout example() {
        LinearLayout row = Look.row(this);
        int side = Look.dp(this, 20), small = Look.dp(this, 10);
        row.setBackgroundColor(getColor(R.color.soon));
        row.setPadding(side, small, small, small);
        TextView words = Look.bold(this, getString(R.string.pretending), 17);
        words.setTextColor(getColor(R.color.card));
        row.addView(words, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView stop = Look.bold(this, getString(R.string.pretending_stop), 17);
        stop.setTextColor(getColor(R.color.soon));
        stop.setGravity(Gravity.CENTER);
        stop.setMinHeight(Look.dp(this, 48));
        stop.setPadding(side, small, side, small);
        stop.setBackground(Look.shape(this, R.color.card, 24));
        stop.setOnClickListener(v -> session.pretend(null));
        LinearLayout.LayoutParams beside = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        beside.setMarginStart(small);
        row.addView(stop, beside);
        row.setVisibility(View.GONE);
        return row;
    }

    /** Says whether it's an example, and leaves its pages when it's over. */
    private void examples() {
        boolean now = session.pretending();
        if (now == pretending) return;
        pretending = now;
        example.setVisibility(now ? View.VISIBLE : View.GONE);
        if (!now) home();
    }

    private ImageButton symbol(int icon, int name, Runnable what) {
        ImageButton button = new ImageButton(this);
        button.setImageResource(icon);
        button.setImageTintList(getColorStateList(R.color.ink));
        button.setBackground(new android.graphics.drawable.RippleDrawable(getColorStateList(R.color.ripple), null, null));
        button.setContentDescription(getString(name));
        button.setOnClickListener(v -> what.run());
        int size = Look.dp(this, 56);
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return button;
    }

    /** Android wants to know in advance if "back" leaves the app. */
    private void backs() {
        if (Build.VERSION.SDK_INT < 33) return;
        boolean needed = pages.size() > 1;
        if (needed && backCallback == null) {
            OnBackInvokedCallback callback = this::back;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
            backCallback = callback;
        } else if (!needed && backCallback != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback((OnBackInvokedCallback) backCallback);
            backCallback = null;
        }
    }

    @SuppressWarnings("deprecation")
    @SuppressLint("GestureBackNavigation") // Until Android 12, see backs()
    @Override
    public void onBackPressed() {
        if (pages.size() > 1) back();
        else super.onBackPressed();
    }

    private void changed() {
        if (!visible) return;
        examples();
        Page page = pages.peek();
        if (page.needsCar() && (session.phase != Session.Phase.DONE || !session.connected())) {
            // The connection is gone. The first page says what's going on
            home();
            return;
        }
        page.changed();
        awake();
    }

    /** The screen stays on as long as something is going on with the car. */
    private void awake() {
        boolean busy;
        switch (session.phase) {
            case SEARCHING: case NOT_FOUND: case CONNECTING: case CANT_CONNECT: case CHECKING: case NO_IGNITION: busy = true; break;
            default: busy = session.taken;
        }
        if (busy) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }

    @Override
    protected void onStart() {
        super.onStart();
        visible = true;
        registerReceiver(bluetoothChanged, new IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED));
        Reminder.hide(this);
        // It's on the first page, too
        StayService.unwarn(this);
        session.listen(news);
        session.start();
        examples();
        pages.peek().shown();
        changed();
    }

    @Override
    protected void onStop() {
        super.onStop();
        visible = false;
        unregisterReceiver(bluetoothChanged);
        pages.peek().hidden();
        session.leave(news, isChangingConfigurations());
    }

    // ---- Things that Android has to be asked for

    void allow() {
        boolean refused = false;
        for (String permission : Session.permissions()) {
            refused |= checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED && !shouldShowRequestPermissionRationale(permission);
        }
        // Refused for good: Android doesn't even show the question any more
        if (refused && asked()) settings();
        else requestPermissions(Session.permissions(), ALLOW);
        getPreferences(MODE_PRIVATE).edit().putBoolean("asked", true).apply();
    }

    boolean asked() {
        return getPreferences(MODE_PRIVATE).getBoolean("asked", false);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == ALLOW) session.start();
        if (code == PLACE && answered != null) {
            boolean any = false;
            for (int result : results) any |= result == PackageManager.PERMISSION_GRANTED;
            answered.is(any);
            answered = null;
        }
        if (code == REMIND) {
            // Refused: then it doesn't ask again
            if (!Reminder.allowed(this)) session.store().noReminder(true);
            changed();
        }
    }

    interface Answered {
        void is(boolean allowed);
    }

    private Answered answered;

    /** Only for "Add where I am" on the roadside page. */
    void allowPlace(Answered answered) {
        this.answered = answered;
        requestPermissions(new String[] {Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION}, PLACE);
    }

    void allowReminder() {
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[] {Manifest.permission.POST_NOTIFICATIONS}, REMIND);
    }

    void say(int text) {
        Toast.makeText(this, text, Toast.LENGTH_LONG).show();
    }

    void settings() {
        go(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
    }

    void go(Intent intent) {
        try {
            startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.cant_open, Toast.LENGTH_LONG).show();
        }
    }

    @SuppressWarnings("deprecation")
    void switchBluetoothOn() {
        try {
            startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), SWITCH_ON);
        } catch (ActivityNotFoundException | SecurityException e) {
            go(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
        }
    }

    /** Lets somebody choose a file. */
    @SuppressWarnings("deprecation")
    void openFile(Reading reading) {
        this.reading = reading;
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
        try {
            startActivityForResult(intent, OPEN);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.cant_open, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code == OPEN && result == RESULT_OK && data != null && data.getData() != null && reading != null) reading.read(data.getData());
        if (code == SWITCH_ON) session.start();
    }

    // ---- Language

    String language() {
        if (Build.VERSION.SDK_INT < 33) return Store.language(this);
        LocaleList chosen = getSystemService(LocaleManager.class).getApplicationLocales();
        return chosen.isEmpty() ? "" : chosen.get(0).toLanguageTag();
    }

    void language(String tag) {
        if (tag.equals(language())) return;
        if (Build.VERSION.SDK_INT >= 33) {
            getSystemService(LocaleManager.class).setApplicationLocales(tag.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(tag));
        } else {
            Store.language(this, tag);
            recreate();
        }
    }
}
