package io.github.eugeniusz_gienek.autko;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.os.Build;
import android.os.SystemClock;

import io.github.eugeniusz_gienek.autko.car.Link;
import io.github.eugeniusz_gienek.autko.car.Log;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * An adapter with Bluetooth LE. No pairing and no PIN.
 *
 * Android's callbacks come on a thread of its own, everything else here waits for them on the session's thread.
 */
@SuppressLint("MissingPermission") // Session asks before it gets here
final class BleLink extends BluetoothGattCallback implements Link {
    private static final UUID SWITCH = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

    private final Context context;
    private final BluetoothDevice device;
    private final String name;
    private final Log log;

    private final Object lock = new Object();
    private BluetoothGatt gatt;
    private boolean connected, ended, closed;
    /** What Android is busy with. It can only do one thing at a time. */
    private boolean busy;
    private int result;
    private final StringBuilder incoming = new StringBuilder();
    private BluetoothGattCharacteristic out;
    private int most = 20;
    private String about = "";
    private byte[] read;
    /** For somebody who isn't asking anything right now, but wants to know. */
    private volatile Runnable whenLost;

    BleLink(Context context, BluetoothDevice device, String name, Log log) {
        this.context = context;
        this.device = device;
        this.name = name;
        this.log = log;
    }

    void whenLost(Runnable what) {
        whenLost = what;
    }

    /** What it said about itself, empty if nothing. */
    String about() {
        return about;
    }

    /** Connects and finds the serial line. @param curious whether to ask it what it is, too */
    void open(boolean curious) throws IOException {
        // "133" is Android's word for "didn't work". The second time it mostly does
        for (int attempt = 1; ; attempt++) {
            synchronized (lock) {
                if (closed) throw new IOException("closed");
                connected = ended = false;
                result = 0;
                // Many adapters have both kinds of Bluetooth, so it has to be said which one
                gatt = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE);
            }
            if (waitFor(() -> connected, 8000)) break;
            log.note("connecting failed, status " + result + ", try " + attempt);
            synchronized (lock) {
                if (gatt != null) gatt.close();
                gatt = null;
            }
            if (attempt == 2) throw new IOException("Bluetooth status " + result);
            SystemClock.sleep(600);
        }
        log.note("connected");
        SystemClock.sleep(200);
        start(() -> gatt.requestMtu(185), 3000);
        if (!start(() -> gatt.discoverServices(), 12000)) throw new IOException("no services");
        List<BluetoothGattCharacteristic[]> lines = lines();
        if (curious) introduce();
        for (BluetoothGattCharacteristic[] line : lines) {
            if (listen(line[0]) && answers(line[1])) {
                log.note("talking over " + line[1].getUuid());
                return;
            }
            log.note("nothing on " + line[1].getUuid());
        }
        throw new NoAdapter();
    }

    /** It's there, but it doesn't talk like an adapter. */
    static final class NoAdapter extends IOException {
        NoAdapter() {
            super("not an ELM327");
        }
    }

    /** The known places first, and then everything that looks like a serial line. */
    private List<BluetoothGattCharacteristic[]> lines() {
        List<BluetoothGattCharacteristic[]> lines = new ArrayList<>();
        for (UUID[] known : Adapters.LINES) {
            BluetoothGattService service = gatt.getService(known[0]);
            if (service == null) continue;
            BluetoothGattCharacteristic from = service.getCharacteristic(known[1]), to = service.getCharacteristic(known[2]);
            if (from != null && to != null && speaks(from) && hears(to)) lines.add(new BluetoothGattCharacteristic[] {from, to});
        }
        for (BluetoothGattService service : gatt.getServices()) {
            log.note("service " + service.getUuid());
            BluetoothGattCharacteristic from = null, to = null;
            for (BluetoothGattCharacteristic each : service.getCharacteristics()) {
                log.note("  " + each.getUuid() + " properties " + each.getProperties());
                if (from == null && speaks(each)) from = each;
                if (hears(each) && (to == null || to == from)) to = each;
            }
            // 1800, 1801 and 180a are Bluetooth's own
            String id = service.getUuid().toString();
            if (from == null || to == null || id.startsWith("0000180") && id.endsWith("-0000-1000-8000-00805f9b34fb")) continue;
            boolean twice = false;
            for (BluetoothGattCharacteristic[] line : lines) twice |= line[0] == from && line[1] == to;
            if (!twice) lines.add(new BluetoothGattCharacteristic[] {from, to});
        }
        return lines;
    }

    /** Model, versions and maker, if it has them. Not the serial number, that's nobody's business. */
    private void introduce() throws IOException {
        BluetoothGattService service = gatt.getService(Adapters.ABOUT);
        if (service == null) return;
        Set<String> all = new LinkedHashSet<>();
        for (UUID id : Adapters.ABOUT_PARTS) {
            BluetoothGattCharacteristic part = service.getCharacteristic(id);
            if (part == null || (part.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) == 0) continue;
            read = null;
            if (!start(() -> gatt.readCharacteristic(part), 1500)) {
                log.note("  it doesn't tell " + id);
                break;
            }
            String said = read == null ? "" : new String(read, StandardCharsets.UTF_8).replaceAll("[^\\p{L}\\p{N} ._+/()-]", "").trim();
            log.note("  " + id + " says \"" + said + "\"");
            if (!said.isEmpty() && said.length() <= 40) all.add(said);
        }
        about = String.join(" ", all);
    }

    private static boolean speaks(BluetoothGattCharacteristic c) {
        return (c.getProperties() & (BluetoothGattCharacteristic.PROPERTY_NOTIFY | BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0;
    }

    private static boolean hears(BluetoothGattCharacteristic c) {
        return (c.getProperties() & (BluetoothGattCharacteristic.PROPERTY_WRITE | BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0;
    }

    private boolean listen(BluetoothGattCharacteristic from) throws IOException {
        if (!gatt.setCharacteristicNotification(from, true)) return false;
        BluetoothGattDescriptor descriptor = from.getDescriptor(SWITCH);
        // A few cheap ones forgot it and send anyway
        if (descriptor == null) return true;
        byte[] on = (from.getProperties() & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
                ? BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE : BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
        return start(() -> {
            if (Build.VERSION.SDK_INT >= 33) return gatt.writeDescriptor(descriptor, on) == BluetoothStatusCodes.SUCCESS;
            descriptor.setValue(on);
            return gatt.writeDescriptor(descriptor);
        }, 5000);
    }

    private boolean answers(BluetoothGattCharacteristic to) throws IOException {
        out = to;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                ask("ATI", 2500);
                return true;
            } catch (IOException e) {
                if (ended || closed) throw e;
            }
        }
        out = null;
        return false;
    }

    @Override
    public String ask(String command, int millis) throws IOException {
        synchronized (lock) {
            incoming.setLength(0);
        }
        byte[] bytes = (command + "\r").getBytes(StandardCharsets.US_ASCII);
        for (int at = 0; at < bytes.length; at += most) {
            byte[] piece = java.util.Arrays.copyOfRange(bytes, at, Math.min(bytes.length, at + most));
            if (!start(() -> write(piece), 3000)) throw new IOException("can't send");
        }
        if (!waitFor(() -> incoming.indexOf(">") >= 0, millis)) throw new IOException("no answer to " + command);
        synchronized (lock) {
            return incoming.toString();
        }
    }

    private boolean write(byte[] piece) {
        int type = (out.getProperties() & BluetoothGattCharacteristic.PROPERTY_WRITE) != 0
                ? BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT : BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE;
        if (Build.VERSION.SDK_INT >= 33) return gatt.writeCharacteristic(out, piece, type) == BluetoothStatusCodes.SUCCESS;
        out.setWriteType(type);
        out.setValue(piece);
        return gatt.writeCharacteristic(out);
    }

    private interface Ask {
        boolean go();
    }

    /** Asks Android for something and waits until it's done. */
    private boolean start(Ask ask, int millis) throws IOException {
        for (int attempt = 0; attempt < 10; attempt++) {
            synchronized (lock) {
                if (gatt == null || ended || closed) throw new IOException("connection lost");
                busy = true;
                result = 0;
                if (ask.go()) break;
                busy = false;
            }
            if (attempt == 9) return false;
            SystemClock.sleep(60);
        }
        return waitFor(() -> !busy, millis) && result == BluetoothGatt.GATT_SUCCESS;
    }

    private interface Until {
        boolean there();
    }

    private boolean waitFor(Until until, int millis) throws IOException {
        long end = SystemClock.elapsedRealtime() + millis;
        synchronized (lock) {
            while (!until.there()) {
                if (closed) throw new IOException("closed");
                if (ended) {
                    // While connecting, that's one try that didn't work
                    if (!connected) return false;
                    throw new IOException("connection lost");
                }
                long left = end - SystemClock.elapsedRealtime();
                if (left <= 0) return false;
                try {
                    lock.wait(left);
                } catch (InterruptedException e) {
                    throw new IOException("interrupted");
                }
            }
            return true;
        }
    }

    private void done(int status) {
        synchronized (lock) {
            result = status;
            busy = false;
            lock.notifyAll();
        }
    }

    @Override
    public void onConnectionStateChange(BluetoothGatt gatt, int status, int state) {
        synchronized (lock) {
            if (gatt != this.gatt && this.gatt != null) return;
            result = status;
            if (state == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected = true;
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                ended = true;
                log.note("disconnected, status " + status);
            }
            lock.notifyAll();
        }
        Runnable lost = whenLost;
        if (state == BluetoothProfile.STATE_DISCONNECTED && lost != null) lost.run();
    }

    @Override
    public void onMtuChanged(BluetoothGatt gatt, int mtu, int status) {
        if (status == BluetoothGatt.GATT_SUCCESS) most = Math.max(20, mtu - 3);
        done(status);
    }

    @Override
    public void onServicesDiscovered(BluetoothGatt gatt, int status) {
        done(status);
    }

    @Override
    public void onDescriptorWrite(BluetoothGatt gatt, BluetoothGattDescriptor descriptor, int status) {
        done(status);
    }

    @Override
    public void onCharacteristicWrite(BluetoothGatt gatt, BluetoothGattCharacteristic characteristic, int status) {
        done(status);
    }

    // Android 13 and newer calls the first one of each, everything before it the second one
    @Override
    public void onCharacteristicRead(BluetoothGatt gatt, BluetoothGattCharacteristic from, byte[] value, int status) {
        read = value;
        done(status);
    }

    @Override
    public void onCharacteristicRead(BluetoothGatt gatt, BluetoothGattCharacteristic from, int status) {
        read = from.getValue();
        done(status);
    }

    @Override
    public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic from, byte[] value) {
        came(value);
    }

    @Override
    public void onCharacteristicChanged(BluetoothGatt gatt, BluetoothGattCharacteristic from) {
        came(from.getValue());
    }

    private void came(byte[] value) {
        if (value == null) return;
        synchronized (lock) {
            // Copies of the ELM327 like to throw in a zero now and then
            for (byte b : value) if (b != 0) incoming.append((char) (b & 127));
            lock.notifyAll();
        }
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public void close() {
        synchronized (lock) {
            if (closed) return;
            closed = true;
            if (gatt != null) {
                gatt.disconnect();
                gatt.close();
                gatt = null;
            }
            lock.notifyAll();
        }
    }
}
