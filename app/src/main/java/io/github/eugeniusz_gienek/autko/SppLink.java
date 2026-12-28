package io.github.eugeniusz_gienek.autko;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.os.SystemClock;

import io.github.eugeniusz_gienek.autko.car.Link;
import io.github.eugeniusz_gienek.autko.car.Log;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** An older adapter, with classic Bluetooth. It has to be paired in the phone's settings before. */
@SuppressLint("MissingPermission") // Session asks before it gets here
final class SppLink implements Link {
    private static final UUID SERIAL = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb");

    private final BluetoothSocket socket;
    private final String name;
    private volatile boolean closed;

    SppLink(BluetoothDevice device, String name) throws IOException {
        this.name = name;
        socket = device.createInsecureRfcommSocketToServiceRecord(SERIAL);
    }

    void open(Log log) throws IOException {
        socket.connect();
        log.note("connected, classic Bluetooth");
        try {
            ask("ATI", 3000);
        } catch (IOException e) {
            // Sometimes there's half a command left from the last time
            try {
                ask("ATI", 3000);
            } catch (IOException again) {
                throw new BleLink.NoAdapter();
            }
        }
    }

    @Override
    public String ask(String command, int millis) throws IOException {
        InputStream in = socket.getInputStream();
        while (in.available() > 0) if (in.read() < 0) break;
        socket.getOutputStream().write((command + "\r").getBytes(StandardCharsets.US_ASCII));
        StringBuilder answer = new StringBuilder();
        long end = SystemClock.elapsedRealtime() + millis;
        while (true) {
            // read() would wait forever if the adapter is gone
            while (in.available() == 0) {
                if (closed) throw new IOException("closed");
                if (SystemClock.elapsedRealtime() > end) throw new IOException("no answer to " + command);
                SystemClock.sleep(8);
            }
            int b = in.read();
            if (b < 0) throw new IOException("connection lost");
            if (b != 0) answer.append((char) (b & 127));
            if (b == '>') return answer.toString();
        }
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public void close() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // It's gone anyway
        }
    }
}
