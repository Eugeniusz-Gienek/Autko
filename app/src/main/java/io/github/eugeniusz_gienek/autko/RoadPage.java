package io.github.eugeniusz_gienek.autko;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.net.Uri;
import android.telephony.TelephonyManager;
import android.text.InputType;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import io.github.eugeniusz_gienek.autko.car.Check;
import io.github.eugeniusz_gienek.autko.car.Finding;
import io.github.eugeniusz_gienek.autko.car.Judge;

import java.util.List;
import java.util.Locale;

/**
 * The car can't go on. No reason to panic: here's who can fetch it, and how to tell somebody.
 *
 * Autko has no internet and no list of tow trucks that would be outdated anyway. The phone's map app has both.
 */
final class RoadPage extends Page {
    private enum Place { NONE, SEARCHING, KNOWN, UNKNOWN }

    /** null if there hasn't been a check. */
    private final Check check;
    private final List<Finding> findings;
    private Place state = Place.NONE;
    private Location place;
    private Where where;

    RoadPage(MainActivity at, Check check, List<Finding> findings) {
        super(at);
        this.check = check;
        this.findings = findings;
    }

    @Override
    String title() {
        return at.getString(R.string.road);
    }

    @Override
    void build() {
        LinearLayout safe = Look.add(body, Look.card(at), 4);
        safe.addView(Look.heading(at, R.string.road_safe));
        Look.add(safe, Look.body(at, at.getString(R.string.road_safe_text)), 6);

        String number = session.store().assistance();
        LinearLayout tow = Look.add(body, Look.card(at), 14);
        tow.addView(Look.heading(at, R.string.road_tow));
        Look.add(tow, Look.quiet(at, at.getString(number.isEmpty() ? R.string.road_tow_text : R.string.road_tow_own)), 6);
        if (!number.isEmpty()) Look.add(tow, Look.button(at, R.string.road_call_own, true, () -> dial(number)), 14);
        Look.add(tow, Look.button(at, R.string.road_nearby, number.isEmpty(), this::nearby), number.isEmpty() ? 14 : 10);
        Look.add(tow, Look.button(at, number.isEmpty() ? R.string.road_number_add : R.string.road_number_change, false, this::editNumber), 10);

        LinearLayout tell = Look.add(body, Look.card(at), 14);
        tell.addView(Look.heading(at, R.string.road_tell));
        Look.add(tell, Look.quiet(at, at.getString(R.string.road_tell_text)), 6);
        switch (state) {
            case NONE:
                Look.add(tell, Look.button(at, R.string.road_place_add, false, this::askPlace), 14);
                break;
            case SEARCHING:
                Look.add(tell, Look.body(at, at.getString(R.string.road_place_searching)), 14);
                break;
            case KNOWN:
                Look.add(tell, Look.body(at, at.getString(R.string.road_place_known, Math.max(5, Math.round(place.getAccuracy())))), 14);
                break;
            default:
                Look.add(tell, Look.body(at, at.getString(Where.on(at) ? R.string.road_place_unknown : R.string.road_place_off)), 14);
                if (!Where.on(at)) Look.add(tell, Look.button(at, R.string.location_on, false, () -> at.go(new Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS))), 12);
                Look.add(tell, Look.button(at, R.string.road_place_again, false, this::askPlace), 10);
        }
        if (state != Place.SEARCHING) Look.add(tell, Look.button(at, place == null ? R.string.road_send : R.string.road_send_place, place != null, this::send), 10);

        LinearLayout danger = Look.add(body, Look.card(at), 14);
        danger.addView(Look.heading(at, R.string.road_danger));
        String emergency = emergency();
        Look.add(danger, Look.quiet(at, at.getString(R.string.road_danger_text)), 6);
        android.widget.Button call = Look.button(at, R.string.road, false, () -> dial(emergency));
        call.setText(at.getString(R.string.road_danger_call, emergency));
        Look.add(danger, call, 14);
    }

    /** Opens the phone with the number in it. Whoever holds it presses the green button. */
    private void dial(String number) {
        at.go(new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)));
    }

    private void editNumber() {
        EditText edit = new EditText(at);
        edit.setInputType(InputType.TYPE_CLASS_PHONE);
        edit.setText(session.store().assistance());
        edit.setTextSize(24);
        edit.setHint(R.string.road_number_hint);
        FrameLayout around = new FrameLayout(at);
        around.setPadding(Look.dp(at, 22), Look.dp(at, 8), Look.dp(at, 22), 0);
        around.addView(edit);
        new AlertDialog.Builder(at).setTitle(R.string.road_number).setMessage(R.string.road_number_text).setView(around)
                .setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.save, (d, w) -> {
                    session.store().assistance(edit.getText().toString().trim());
                    rebuild();
                }).show();
    }

    /** Which country the phone is in right now, from the mobile network. That needs no permission. */
    static String country(Context context) {
        TelephonyManager phone = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
        String country = phone == null ? "" : phone.getNetworkCountryIso();
        if ((country == null || country.isEmpty()) && phone != null) country = phone.getSimCountryIso();
        return country == null ? "" : country.toUpperCase(Locale.ROOT);
    }

    /** What the people there call it. In Poland a map finds much more with "pomoc drogowa" than with "евакуатор". */
    static String search(String country, String otherwise) {
        switch (country) {
            case "PL": return "pomoc drogowa laweta";
            case "UA": return "евакуатор";
            case "DE": case "AT": case "CH": case "LI": return "Abschleppdienst";
            case "CZ": return "odtahová služba";
            case "SK": return "odťahová služba";
            case "FR": case "BE": case "LU": case "MC": return "dépannage remorquage";
            case "ES": return "grúa asistencia en carretera";
            case "PT": return "reboque";
            case "IT": case "SM": return "soccorso stradale";
            case "NL": return "sleepdienst";
            case "GB": case "IE": case "MT": return "breakdown recovery";
            case "LT": return "techninė pagalba kelyje";
            case "LV": return "evakuators";
            case "EE": return "puksiirabi";
            case "FI": return "hinauspalvelu";
            case "SE": return "bärgning";
            case "NO": return "bilberging";
            case "DK": return "autohjælp";
            case "HU": return "autómentés";
            case "RO": case "MD": return "tractări auto";
            case "BG": return "пътна помощ";
            case "HR": case "BA": return "vučna služba";
            case "SI": return "vlečna služba";
            case "RS": case "ME": return "šlep služba";
            case "GR": case "CY": return "οδική βοήθεια";
            case "TR": return "oto çekici";
            case "BR": return "guincho";
            case "MX": case "AR": case "CL": case "CO": case "PE": return "grúa";
            case "US": case "CA": case "AU": case "NZ": case "IN": return "towing service";
            case "JP": return "ロードサービス";
            case "KR": return "견인";
            default: return otherwise;
        }
    }

    private void nearby() {
        String words = Uri.encode(search(country(at), at.getString(R.string.road_search)));
        Intent map = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + words));
        try {
            at.startActivity(map);
        } catch (android.content.ActivityNotFoundException e) {
            // No map app. The browser can do it, too
            at.go(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=" + words)));
        }
    }

    private String emergency() {
        switch (country(at)) {
            case "US": case "CA": case "MX": return "911";
            default: return "112";
        }
    }

    // ---- Telling somebody

    private void askPlace() {
        if (at.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || at.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            findPlace();
        } else {
            at.allowPlace(allowed -> {
                if (allowed) {
                    findPlace();
                } else {
                    state = Place.NONE;
                    rebuild();
                }
            });
        }
    }

    private void findPlace() {
        if (!Where.on(at)) {
            state = Place.UNKNOWN;
            rebuild();
            return;
        }
        state = Place.SEARCHING;
        rebuild();
        where = new Where(at, found -> {
            where = null;
            place = found;
            state = found == null ? Place.UNKNOWN : Place.KNOWN;
            rebuild();
        });
        where.find();
    }

    String message() {
        StringBuilder text = new StringBuilder();
        if (check != null && check.example) text.append(at.getString(R.string.report_example)).append("\n\n");
        text.append(at.getString(R.string.road_message));
        if (check != null) {
            text.append('\n').append(at.getString(R.string.road_message_autko, at.getString(Words.headline(session.level(check, Judge.level(check, findings)), check))));
            for (Finding finding : findings) text.append("\n• ").append(Words.title(at, finding));
        }
        if (place != null) text.append("\n\n").append(at.getString(R.string.road_message_place)).append('\n').append(Where.link(place));
        if (check != null) text.append("\n\n").append(ReportPage.report(at, session, at, check, findings).text());
        return text.toString();
    }

    private void send() {
        at.go(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message()), null));
    }

    @Override
    void hidden() {
        // The permission dialog and the settings hide it, too, so what was found stays
        if (where == null) return;
        where.cancel();
        where = null;
        state = Place.NONE;
    }

    @Override
    void shown() {
        if (state == Place.NONE && body.getChildCount() > 0) rebuild();
    }
}
