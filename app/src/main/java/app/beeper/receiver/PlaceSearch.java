package app.beeper.receiver;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.location.Address;
import android.location.Geocoder;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;

import org.osmdroid.util.GeoPoint;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

final class PlaceSearch {
    private PlaceSearch() {}

    static void show(Activity activity, Consumer<GeoPoint> select) {
        EditText input = new EditText(activity);
        input.setHint("Place or latitude, longitude");
        input.setSingleLine(true);
        input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        int pad = (int)(activity.getResources().getDisplayMetrics().density * 22);
        FrameLayout field = new FrameLayout(activity);
        field.setPadding(pad, pad, pad, 0);
        field.addView(input);
        AlertDialog dialog = new AlertDialog.Builder(activity)
                .setTitle("Find a pin")
                .setView(field)
                .setNegativeButton("Cancel", null)
                .setPositiveButton(R.string.find, null).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        input.requestFocus();
        dialog.show();
        var find = dialog.getButton(DialogInterface.BUTTON_POSITIVE);
        input.setOnEditorActionListener((v, action, event) -> {
            if (find.isEnabled()) find.performClick();
            return true;
        });
        find.setOnClickListener(v -> {
            String query = input.getText().toString().trim();
            if (query.isEmpty()) {
                input.setError("Enter a place or coordinates");
                return;
            }
            if (query.matches("[+-]?[0-9.]+\\s*,\\s*[+-]?[0-9.]+")) {
                String[] pair = query.split(",");
                try {
                    double lat = Double.parseDouble(pair[0]);
                    double lon = Double.parseDouble(pair[1]);
                    if (Math.abs(lat) <= 85.05112878 && Math.abs(lon) <= 180) {
                        dialog.dismiss();
                        select.accept(new GeoPoint(lat, lon));
                        return;
                    }
                } catch (NumberFormatException ignored) {}
                input.setError("Check the map coordinates. Try 30.2644, -97.7476");
                return;
            }
            if (!Geocoder.isPresent()) {
                input.setError("Place search unavailable. Use latitude, longitude.");
                return;
            }
            find.setEnabled(false);
            find.setText(R.string.finding);
            input.setEnabled(false);
            new Thread(() -> {
                List<Address> matches = lookup(activity, query);
                activity.runOnUiThread(() -> {
                    if (!dialog.isShowing() || activity.isDestroyed() || activity.isFinishing()) return;
                    find.setText(R.string.find);
                    find.setEnabled(true);
                    input.setEnabled(true);
                    if (matches == null || matches.isEmpty()) {
                        input.setError(matches == null ? "Search unavailable. Try coordinates."
                                : "No results. Try a more specific name.");
                        return;
                    }
                    String[] names = new String[matches.size()];
                    for (int i = 0; i < names.length; i++) {
                        Address a = matches.get(i);
                        names[i] = a.getAddressLine(0);
                        if (names[i] == null) names[i] = a.getLatitude() + ", " + a.getLongitude();
                    }
                    dialog.dismiss();
                    new AlertDialog.Builder(activity).setTitle("Drop pin at")
                            .setItems(names, (d, i) -> {
                                Address a = matches.get(i);
                                select.accept(new GeoPoint(a.getLatitude(), a.getLongitude()));
                            }).setNegativeButton("Cancel", null).show();
                });
            }, "Place search").start();
        });
    }

    @SuppressWarnings("deprecation") // One common worker-thread implementation down to API 26.
    private static List<Address> lookup(Activity activity, String query) {
        try {
            return new Geocoder(activity.getApplicationContext(), Locale.getDefault())
                    .getFromLocationName(query, 5);
        } catch (IOException | IllegalArgumentException | IllegalStateException unavailable) {
            return null;
        }
    }
}
