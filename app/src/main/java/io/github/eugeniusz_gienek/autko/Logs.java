package io.github.eugeniusz_gienek.autko;

import android.content.Context;

import io.github.eugeniusz_gienek.autko.car.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The connection logs of the last times. Whoever sits in the car has other things to do than to send a log before Autko gets
 * closed, and the one who could read it is somewhere else and asks for it in the evening.
 */
final class Logs {
    private static final int MOST = 8;

    private final File folder;
    private final Log now;
    private final ExecutorService writer = Executors.newSingleThreadExecutor();

    Logs(Context context, Log now) {
        folder = new File(context.getFilesDir(), "logs");
        this.now = now;
    }

    /** Often enough that nothing gets lost if Android ends Autko without a word. */
    void keep() {
        if (now.worth()) writer.execute(this::write);
    }

    private synchronized void write() {
        folder.mkdirs();
        File mine = new File(folder, now.start() + ".txt"), fresh = new File(folder, "new");
        try (FileOutputStream out = new FileOutputStream(fresh)) {
            out.write(now.text().getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // No space left. A log isn't worth a complaint
            fresh.delete();
            return;
        }
        fresh.renameTo(mine);
        File[] all = all();
        for (int i = 0; i < all.length - MOST; i++) all[i].delete();
    }

    /** The oldest first. */
    private File[] all() {
        File[] all = folder.listFiles((folder, name) -> name.matches("[0-9]+\\.txt"));
        if (all == null) return new File[0];
        Arrays.sort(all, (one, other) -> Long.compare(time(one), time(other)));
        return all;
    }

    private static long time(File file) {
        return Long.parseLong(file.getName().replace(".txt", ""));
    }

    /** All of them, and the present one last. */
    synchronized String text() {
        StringBuilder text = new StringBuilder();
        for (File file : all()) {
            if (time(file) == now.start()) continue;
            try (FileInputStream in = new FileInputStream(file)) {
                ByteArrayOutputStream whole = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0; ) whole.write(buffer, 0, n);
                text.append(heading(time(file))).append(new String(whole.toByteArray(), StandardCharsets.UTF_8)).append('\n');
            } catch (IOException e) {
                // Then without that one
            }
        }
        return text.append(heading(now.start())).append(now.text()).toString();
    }

    private static String heading(long time) {
        return "==== " + new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(new Date(time)) + " ====\n";
    }
}
