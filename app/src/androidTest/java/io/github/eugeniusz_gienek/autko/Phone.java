package io.github.eugeniusz_gienek.autko;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.text.Layout;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.test.platform.app.InstrumentationRegistry;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicReference;

/** What the tests do with the phone. */
final class Phone {
    static final Instrumentation TEST = InstrumentationRegistry.getInstrumentation();
    static final Context CONTEXT = TEST.getTargetContext();

    private Phone() {
    }

    static MainActivity open() {
        return (MainActivity) TEST.startActivitySync(new Intent(CONTEXT, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    static void close(Activity activity) {
        TEST.runOnMainSync(activity::finish);
        TEST.waitForIdleSync();
    }

    static void on(Runnable what) {
        TEST.runOnMainSync(what);
        TEST.waitForIdleSync();
    }

    static <T> T get(Callable<T> what) {
        AtomicReference<T> result = new AtomicReference<>();
        TEST.runOnMainSync(() -> {
            try {
                result.set(what.call());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        return result.get();
    }

    interface Until {
        boolean there();
    }

    static void wait(String what, int seconds, Until until) {
        long end = SystemClock.elapsedRealtime() + seconds * 1000L;
        while (!until.there()) {
            if (SystemClock.elapsedRealtime() > end) {
                Session session = Session.get(CONTEXT);
                Log.e("AutkoTest", "Waited for: " + what + "\nPhase " + session.phase + "\n" + session.log.text());
                throw new AssertionError(what + " (" + session.phase + ")\n" + session.log.text());
            }
            SystemClock.sleep(50);
        }
        TEST.waitForIdleSync();
    }

    static String shell(String command) {
        try (FileInputStream in = new ParcelFileDescriptor.AutoCloseInputStream(TEST.getUiAutomation().executeShellCommand(command))) {
            StringBuilder out = new StringBuilder();
            byte[] buffer = new byte[4096];
            for (int n; (n = in.read(buffer)) > 0; ) out.append(new String(buffer, 0, n));
            return out.toString();
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static List<TextView> texts(View view) {
        List<TextView> all = new ArrayList<>();
        if (view.getVisibility() != View.VISIBLE) return all;
        if (view instanceof TextView) all.add((TextView) view);
        if (view instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++) all.addAll(texts(((ViewGroup) view).getChildAt(i)));
        return all;
    }

    static String all(Activity activity) {
        return get(() -> {
            StringBuilder all = new StringBuilder();
            for (TextView text : texts(activity.getWindow().getDecorView())) all.append(text.getText()).append('\n');
            return all.toString();
        });
    }

    /** Taps what has this text, wherever it is on the page. */
    static void tap(Activity activity, int text) {
        tap(activity, activity.getString(text));
    }

    static void tap(Activity activity, String wanted) {
        boolean done = get(() -> {
            for (TextView view : texts(activity.getWindow().getDecorView())) {
                if (!wanted.contentEquals(view.getText())) continue;
                for (View at = view; at != null; at = at.getParent() instanceof View ? (View) at.getParent() : null) {
                    if (at.isClickable()) return at.performClick();
                }
            }
            return false;
        });
        assertTrue("Nothing to tap: " + wanted, done);
        TEST.waitForIdleSync();
    }

    /** Nothing cut off, and everything big enough for a finger. */
    static void readable(Activity activity, String where) {
        SystemClock.sleep(150);
        on(() -> {
            for (TextView view : texts(activity.getWindow().getDecorView())) {
                Layout layout = view.getLayout();
                if (layout == null || view.length() == 0) continue;
                assertTrue(where + ", too low: " + view.getText(), layout.getHeight() <= view.getHeight() - view.getCompoundPaddingTop() - view.getCompoundPaddingBottom() + 1);
                for (int i = 0; i < layout.getLineCount(); i++) {
                    assertTrue(where + ", cut off: " + view.getText(), layout.getEllipsisCount(i) == 0 && layout.getLineMax(i) <= layout.getWidth() + 1);
                }
                if (view.isClickable() && !view.isTextSelectable()) {
                    assertTrue(where + ", too small to tap: " + view.getText(), view.getHeight() >= Look.dp(activity, 44));
                }
            }
        });
    }

    static void picture(Activity activity, String name) {
        picture(activity, name, 0.4f);
    }

    static void picture(Activity activity, String name, float scale) {
        readable(activity, name);
        screen(name, scale);
    }

    /** Whatever is on the screen, Autko or not. */
    static void screen(String name) {
        screen(name, 0.4f);
    }

    private static void screen(String name, float scale) {
        SystemClock.sleep(350);
        Bitmap whole = TEST.getUiAutomation().takeScreenshot();
        if (whole == null) return;
        Bitmap small = Bitmap.createScaledBitmap(whole, Math.round(whole.getWidth() * scale), Math.round(whole.getHeight() * scale), true);
        File folder = new File(CONTEXT.getExternalFilesDir(null), "pictures");
        folder.mkdirs();
        try (FileOutputStream out = new FileOutputStream(new File(folder, name + ".webp"))) {
            small.compress(Bitmap.CompressFormat.WEBP, 70, out);
        } catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    static void scroll(Activity activity, boolean down) {
        on(() -> {
            View view = activity.findViewById(android.R.id.content);
            while (view instanceof ViewGroup && !(view instanceof ScrollView)) {
                ViewGroup group = (ViewGroup) view;
                view = group.getChildAt(group.getChildCount() - 1);
            }
            if (view instanceof ScrollView) ((ScrollView) view).scrollTo(0, down ? 100000 : 0);
        });
    }
}
