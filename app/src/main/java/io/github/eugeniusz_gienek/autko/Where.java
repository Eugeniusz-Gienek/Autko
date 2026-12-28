package io.github.eugeniusz_gienek.autko;

import android.annotation.SuppressLint;
import android.content.Context;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import java.util.Locale;

/** Finds out where the phone is, once, and only because somebody has just asked for it. Works without internet. */
@SuppressLint("MissingPermission") // RoadPage asks before
final class Where {
    interface Found {
        /** @param place null if it couldn't be found out */
        void at(Location place);
    }

    /** Good enough to find a car on a road. */
    private static final float ENOUGH = 40;

    private final LocationManager manager;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Found found;
    private Location best;
    private boolean done;

    private final LocationListener listener = new LocationListener() {
        @Override
        public void onLocationChanged(Location place) {
            better(place);
        }

        // Android 8 and 9 call these, and have nothing of their own for them
        @Override
        public void onStatusChanged(String provider, int status, Bundle extras) {
        }

        @Override
        public void onProviderEnabled(String provider) {
        }

        @Override
        public void onProviderDisabled(String provider) {
        }
    };

    Where(Context context, Found found) {
        this.found = found;
        manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
    }

    static boolean on(Context context) {
        LocationManager manager = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        return Build.VERSION.SDK_INT >= 28 ? manager.isLocationEnabled()
                : manager.isProviderEnabled(LocationManager.GPS_PROVIDER) || manager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    void find() {
        boolean any = false;
        for (String provider : manager.getProviders(true)) {
            if (provider.equals(LocationManager.PASSIVE_PROVIDER)) continue;
            try {
                Location last = manager.getLastKnownLocation(provider);
                // Where it was a few minutes ago doesn't help in a car
                if (last != null && System.currentTimeMillis() - last.getTime() < 60000) better(last);
                if (done) return;
                manager.requestLocationUpdates(provider, 0, 0, listener, Looper.getMainLooper());
                any = true;
            } catch (SecurityException | IllegalArgumentException e) {
                // Only roughly allowed: then the others have to do
            }
        }
        main.postDelayed(this::finish, any ? 25000 : 0);
    }

    private void better(Location place) {
        if (done || place == null) return;
        if (best == null || place.getAccuracy() < best.getAccuracy()) best = place;
        if (best.hasAccuracy() && best.getAccuracy() <= ENOUGH) finish();
    }

    private void finish() {
        if (done) return;
        cancel();
        found.at(best);
    }

    void cancel() {
        done = true;
        main.removeCallbacksAndMessages(null);
        manager.removeUpdates(listener);
    }

    /** Everybody can open that, with whatever map they have. */
    static String link(Location place) {
        return String.format(Locale.ROOT, "https://maps.google.com/?q=%.5f,%.5f", place.getLatitude(), place.getLongitude());
    }
}
