package io.github.eugeniusz_gienek.autko;

import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Drawable;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import io.github.eugeniusz_gienek.autko.car.Sockets;

import java.util.Arrays;
import java.util.List;

/** Where the adapter goes: a picture with arrows, the same in words, and a light because it's dark down there. */
final class SocketPage extends Page {
    /** Where the steering wheel is on the right. */
    private static final List<String> RIGHT = Arrays.asList("GB", "IE", "MT", "CY", "JP", "AU", "NZ", "ZA", "IN", "PK", "BD", "LK", "NP", "TH", "MY", "SG", "ID", "HK", "MO",
            "KE", "TZ", "UG", "ZM", "ZW", "BW", "NA", "MZ", "JM", "TT", "BB", "GY", "FJ", "IM", "JE", "GG");

    private final String brand, model;
    private final Sockets.Model exact;
    private String lamp;
    private boolean shining;
    private Button light;

    /** @param brand null if nobody knows, just like the other two */
    SocketPage(MainActivity at, String brand, String model, Sockets.Model exact) {
        super(at);
        this.brand = brand;
        this.model = model;
        this.exact = exact;
    }

    @Override
    String title() {
        return at.getString(R.string.socket);
    }

    @Override
    void build() {
        Sockets.Answer answer = exact != null ? session.sockets().of(exact) : session.sockets().of(brand, model);
        String car = brand == null ? "" : model == null ? brand : brand + " " + model;
        Look.add(body, Look.bold(at, car.isEmpty() ? at.getString(R.string.socket_any) : car, 24), 6);
        if (exact != null) Look.add(body, Look.quiet(at, SocketAskPage.years(at, exact)), 2);
        Look.add(body, Look.body(at, at.getString(exact != null || model != null && answer.likely.size() == 1 ? R.string.socket_exact : brand == null ? R.string.socket_any_text : model == null ? R.string.socket_brand_known
                : R.string.socket_model_known)), 8);
        boolean right = right();
        Look.add(body, new CabinView(at, answer, right), 16);

        LinearLayout here = Look.add(body, Look.card(at), 16);
        int number = 1;
        for (Sockets.Place place : answer.likely) {
            String text = at.getString(words(place));
            if (number == 1 && answer.front != Sockets.Front.NOTHING) text += " " + at.getString(front(answer.front));
            Look.add(here, line(number, text, true), number == 1 ? 0 : 14);
            number++;
        }

        LinearLayout look = Look.add(body, Look.card(at), 14);
        look.addView(Look.heading(at, R.string.socket_looks));
        ImageView picture = new ImageView(at);
        Drawable drawn = at.getDrawable(R.drawable.socket);
        picture.setImageDrawable(drawn);
        picture.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams small = new LinearLayout.LayoutParams(Look.dp(at, 132), Look.dp(at, 66));
        small.topMargin = Look.dp(at, 14);
        small.gravity = Gravity.CENTER_HORIZONTAL;
        look.addView(picture, small);
        Look.add(look, Look.body(at, at.getString(R.string.socket_looks_text)), 14);

        lamp = lamp();
        if (lamp != null) {
            light = Look.button(at, shining ? R.string.light_off : R.string.light_on, true, () -> { });
            light.setOnClickListener(v -> shine(!shining));
            Look.add(body, light, 20);
        }
        Look.add(body, Look.button(at, R.string.socket_done, lamp == null, () -> {
            at.home();
            if (session.phase == Session.Phase.NOT_FOUND) session.searchAgain();
        }), lamp == null ? 20 : 12);

        LinearLayout others = Look.add(body, Look.card(at), 22);
        others.addView(Look.heading(at, R.string.socket_others));
        for (Sockets.Place place : answer.others) Look.add(others, line(number++, at.getString(words(place)), false), 14);
        Look.add(others, Look.quiet(at, at.getString(R.string.socket_covers)), 16);

        // Somebody has photographed almost every car. That's the browser's job, Autko itself has no internet
        String search = (car.isEmpty() ? "" : car + " " + (exact == null ? "" : exact.from + " ")) + at.getString(R.string.socket_search);
        Look.add(body, Look.button(at, R.string.socket_photos, false, () -> at.go(new Intent(Intent.ACTION_VIEW,
                new Uri.Builder().scheme("https").authority("duckduckgo.com").path("/").appendQueryParameter("q", search)
                        .appendQueryParameter("iax", "images").appendQueryParameter("ia", "images").build()))), 16);
        Look.add(body, Look.button(at, right ? R.string.wheel_left : R.string.wheel_right, false, () -> {
            session.store().wheelRight(!right);
            rebuild();
        }), 12);
    }

    private View line(int number, String text, boolean likely) {
        LinearLayout row = Look.row(at);
        row.setGravity(Gravity.TOP);
        TextView first = Look.bold(at, String.valueOf(number), 19);
        first.setTextColor(at.getColor(likely ? R.color.soon : R.color.quiet));
        row.addView(first, new LinearLayout.LayoutParams(Look.dp(at, 28), LinearLayout.LayoutParams.WRAP_CONTENT));
        row.addView(likely ? Look.body(at, text) : Look.quiet(at, text), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    private boolean right() {
        Boolean said = session.store().wheelRight();
        return said != null ? said : RIGHT.contains(RoadPage.country(at));
    }

    static int words(Sockets.Place place) {
        switch (place) {
            case DOOR: return R.string.place_door;
            case WHEEL: return R.string.place_wheel;
            case MIDDLE: return R.string.place_middle;
            case CONSOLE: return R.string.place_console;
            case SEATS: return R.string.place_seats;
            default: return R.string.place_passenger;
        }
    }

    static int front(Sockets.Front front) {
        switch (front) {
            case FUSES: return R.string.front_fuses;
            case ASHTRAY: return R.string.front_ashtray;
            case BOX: return R.string.front_box;
            default: return R.string.front_cover;
        }
    }

    // ---- The phone's lamp. Needs no permission, and nobody takes pictures

    private String lamp() {
        CameraManager cameras = (CameraManager) at.getSystemService(Context.CAMERA_SERVICE);
        if (cameras == null) return null;
        try {
            for (String id : cameras.getCameraIdList()) {
                if (Boolean.TRUE.equals(cameras.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) return id;
            }
        } catch (CameraAccessException | IllegalArgumentException e) {
            // Then without
        }
        return null;
    }

    private void shine(boolean on) {
        if (lamp == null || on == shining) return;
        try {
            ((CameraManager) at.getSystemService(Context.CAMERA_SERVICE)).setTorchMode(lamp, on);
            shining = on;
        } catch (CameraAccessException | IllegalArgumentException e) {
            shining = false;
            if (on) at.say(R.string.light_busy);
        }
        if (light != null) light.setText(shining ? R.string.light_off : R.string.light_on);
    }

    @Override
    void hidden() {
        shine(false);
    }
}
