package io.github.eugeniusz_gienek.autko;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.os.SystemClock;

import io.github.eugeniusz_gienek.autko.car.Log;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Looks around for adapters. */
@SuppressLint("MissingPermission") // Session asks before it gets here
final class Finder extends ScanCallback {
    /** Something with Bluetooth nearby. */
    static final class Near {
        final BluetoothDevice device;
        final String name;
        /** The name is one that adapters have. */
        final boolean likely;
        /** It has to be paired, and Autko talks to it in the old way. */
        final boolean classic;
        final long since = SystemClock.elapsedRealtime();
        volatile int strength;
        /** When it was heard the last time. One that has been pulled out goes silent. */
        volatile long heard = since;

        Near(BluetoothDevice device, String name, boolean classic, int strength) {
            this.device = device;
            this.name = name;
            this.likely = Adapters.known(name);
            this.classic = classic;
            this.strength = strength;
        }
    }

    private final BluetoothAdapter bluetooth;
    private final Log log;
    private final Map<String, Near> seen = new LinkedHashMap<>();
    private BluetoothLeScanner scanner;
    private volatile int error;

    Finder(BluetoothAdapter bluetooth, Log log) {
        this.bluetooth = bluetooth;
        this.log = log;
    }

    /** When the last searches began. */
    private static final long[] BEGUN = new long[5];

    /**
     * Milliseconds until a new search makes sense. Android allows five in half a minute. After that it says nothing, and finds nothing
     * either, which would be hard to understand for somebody who's impatient with the button.
     */
    static long rest() {
        synchronized (BEGUN) {
            return BEGUN[0] == 0 ? 0 : Math.max(0, BEGUN[0] + 31000 - SystemClock.elapsedRealtime());
        }
    }

    void start() {
        scanner = bluetooth.getBluetoothLeScanner();
        if (scanner == null) return;
        synchronized (BEGUN) {
            System.arraycopy(BEGUN, 1, BEGUN, 0, BEGUN.length - 1);
            BEGUN[BEGUN.length - 1] = SystemClock.elapsedRealtime();
        }
        error = 0;
        scanner.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), this);
    }

    void stop() {
        if (scanner == null) return;
        try {
            scanner.stopScan(this);
        } catch (IllegalStateException e) {
            // Bluetooth has been switched off in the meantime
        }
        scanner = null;
    }

    @Override
    public void onScanResult(int type, ScanResult result) {
        String name = result.getScanRecord() == null ? null : result.getScanRecord().getDeviceName();
        if (name == null) name = result.getDevice().getName();
        if (name == null || name.trim().isEmpty()) return;
        synchronized (seen) {
            Near near = seen.get(result.getDevice().getAddress());
            if (near == null) {
                near = new Near(result.getDevice(), name.trim(), false, result.getRssi());
                seen.put(result.getDevice().getAddress(), near);
                // The neighbours' things are nobody's business, the log may end up in a bug report
                if (near.likely) log.note("found \"" + near.name + "\", " + result.getRssi() + " dBm");
            }
            // It jumps a lot, so only a part of every new number counts
            near.strength = Math.round(0.7f * near.strength + 0.3f * result.getRssi());
            near.heard = SystemClock.elapsedRealtime();
        }
    }

    @Override
    public void onScanFailed(int code) {
        error = code;
        log.note("searching failed, error " + code);
    }

    int error() {
        return error;
    }

    /** The strongest first. */
    List<Near> seen() {
        List<Near> all;
        synchronized (seen) {
            seen.values().removeIf(near -> SystemClock.elapsedRealtime() - near.heard > 12000);
            all = new ArrayList<>(seen.values());
        }
        all.sort((a, b) -> a.likely != b.likely ? a.likely ? -1 : 1 : b.strength - a.strength);
        return all;
    }

    /** Older adapters that are paired with the phone already. */
    List<Near> paired() {
        List<Near> all = new ArrayList<>();
        Set<BluetoothDevice> bonded = bluetooth.getBondedDevices();
        if (bonded == null) return all;
        for (BluetoothDevice device : bonded) {
            if (device.getType() == BluetoothDevice.DEVICE_TYPE_LE) continue;
            Near near = new Near(device, String.valueOf(device.getName()), true, 0);
            if (near.likely) all.add(near);
        }
        return all;
    }
}
