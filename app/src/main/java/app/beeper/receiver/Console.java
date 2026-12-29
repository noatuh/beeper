package app.beeper.receiver;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.osmdroid.config.Configuration;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.MapView;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;

import java.io.File;

import static android.view.ViewGroup.LayoutParams.MATCH_PARENT;
import static android.view.ViewGroup.LayoutParams.WRAP_CONTENT;

/** The physical controls stay put as the receiver goes from standby to live. */
final class Console extends LinearLayout {
    static final int INK = 0xff1b1c1a, LIGHT = 0xfff6f3e9, ORANGE = 0xffff792e;
    private final MainActivity activity;
    private final float density;
    private final FrameLayout area;
    private final TextView status, detail;
    private final View lamp;
    private final Key primary, secondary;
    private final ImageButton clear, focus, locate;
    private final View search;
    private final Meter meter;
    private final ReceiverFace receiver;
    final MapView map;
    final TargetOverlay overlay;

    Console(Context context) {
        super(context);
        activity = (MainActivity)context;
        density = getResources().getDisplayMetrics().density;
        var screen = getResources().getConfiguration();
        boolean wide = screen.screenWidthDp >= 590 && screen.screenWidthDp > screen.screenHeightDp;
        boolean compact = screen.screenHeightDp < 675;
        setOrientation(VERTICAL);
        setBackgroundColor(INK);
        if (Build.VERSION.SDK_INT >= 30) {
            setOnApplyWindowInsetsListener((v, insets) -> {
                var b = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                setPadding(b.left, b.top, b.right, b.bottom);
                return WindowInsets.CONSUMED;
            });
        }

        LinearLayout header = row();
        header.setPadding(dp(17), 0, dp(15), 0);
        ImageView mark = new ImageView(context);
        mark.setImageDrawable(icon(R.drawable.ic_signal, ORANGE));
        header.addView(mark, dp(31), dp(31));
        TextView brand = label("BEEPER", 25, LIGHT);
        brand.setTypeface(Typeface.create("sans-serif-black", Typeface.ITALIC));
        brand.setLetterSpacing(.035f);
        brand.setPadding(dp(9), 0, dp(4), 0);
        header.addView(brand, fill());
        secondary = new Key(false, () -> activity.secondary());
        header.addView(secondary, WRAP_CONTENT, dp(40));
        addView(header, MATCH_PARENT, dp(compact ? 54 : 66));

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(wide ? HORIZONTAL : VERTICAL);
        addView(body, new LayoutParams(MATCH_PARENT, 0, 1));
        area = new FrameLayout(context);
        body.addView(area, wide ? fill() : new LayoutParams(MATCH_PARENT, 0, 1));
        configureTiles(context);
        map = new MapView(context);
        map.setTileSource(TileSourceFactory.MAPNIK);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setMultiTouchControls(true);
        map.setTilesScaledToDpi(true);
        map.setVerticalMapRepetitionEnabled(false);
        map.setScrollableAreaLimitLatitude(85.05112878, -85.05112878, 0);
        map.setMaxZoomLevel(19.0);
        map.setMinZoomLevel(1.0);
        map.getMapOverlay().setLoadingBackgroundColor(0xffe2ddce);
        map.getMapOverlay().setLoadingLineColor(0xffc9c5b8);
        ColorMatrix colors = new ColorMatrix();
        colors.setSaturation(.56f);
        colors.postConcat(new ColorMatrix(new float[]{
                1.08f,0,0,0,-16, 0,1.05f,0,0,-19, 0,0,.98f,0,-20, 0,0,0,1,0}));
        map.getMapOverlay().setColorFilter(new ColorMatrixColorFilter(colors));
        overlay = new TargetOverlay(density, activity::place);
        map.getOverlays().add(overlay);
        area.addView(map, MATCH_PARENT, MATCH_PARENT);

        LinearLayout tools = row();
        TextView find = label("Search places or coordinates", 14, 0xff5a584f);
        find.setGravity(Gravity.CENTER_VERTICAL);
        find.setPadding(dp(14), 0, dp(8), 0);
        find.setCompoundDrawablesRelativeWithIntrinsicBounds(icon(R.drawable.ic_search, INK), null, null, null);
        find.setCompoundDrawablePadding(dp(10));
        surface(find, LIGHT, 0x30000000, 10);
        find.setOnClickListener(v -> activity.search());
        tools.addView(find, fill());
        search = find;
        locate = tool(R.drawable.ic_locate, "My location", activity::locate);
        LayoutParams locator = new LayoutParams(dp(48), dp(48));
        locator.leftMargin = dp(10);
        tools.addView(locate, locator);
        FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(MATCH_PARENT, dp(48), Gravity.TOP);
        top.setMargins(dp(14), dp(14), dp(14), 0);
        area.addView(tools, top);

        LinearLayout zoom = new LinearLayout(context);
        zoom.setOrientation(VERTICAL);
        zoom.setBackground(shape(LIGHT, 0x30000000, 10));
        zoom.setElevation(dp(3));
        ImageButton up = tool(R.drawable.ic_plus, "Zoom in", () -> map.getController().zoomIn());
        ImageButton down = tool(R.drawable.ic_minus, "Zoom out", () -> map.getController().zoomOut());
        for (ImageButton key : new ImageButton[]{up, down}) {
            key.setElevation(0);
            key.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), null, shape(LIGHT,0,10)));
            if (key == down) {
                View separator = new View(context);
                separator.setBackgroundColor(0xffd4cfc1);
                zoom.addView(separator, dp(32), dp(1));
            }
            zoom.addView(key, dp(48), dp(46));
        }
        zoom.setGravity(Gravity.CENTER_HORIZONTAL);
        area.addView(zoom, corner(Gravity.END, 48, 93, 16));
        focus = tool(R.drawable.ic_pin, "Show pin", activity::focusPin);
        area.addView(focus, corner(Gravity.START, 48, 48, 32));

        TextView credit = label("© OpenStreetMap contributors", 11, 0xff35342e);
        credit.setBackgroundColor(0xd9fffdf6);
        credit.setPadding(dp(6), dp(3), dp(6), dp(3));
        credit.setOnClickListener(v -> {
            Intent link = new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.openstreetmap.org/copyright"));
            try { context.startActivity(link); }
            catch (android.content.ActivityNotFoundException ignored) { activity.message("openstreetmap.org/copyright"); }
        });
        area.addView(credit, new FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM | Gravity.START));
        receiver = new ReceiverFace(context);
        body.addView(receiver, wide ? fill() : new LayoutParams(MATCH_PARENT, 0, 1));

        LinearLayout panel = new LinearLayout(context);
        panel.setOrientation(VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(18), dp(compact ? 6 : 12), dp(18), dp(compact ? 10 : 18));
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff363734,0xff252624,INK});
        panel.setBackground(surface);
        panel.setElevation(dp(5));
        body.addView(panel, wide ? new LayoutParams(dp(Math.min(390, screen.screenWidthDp / 2)), MATCH_PARENT)
                : new LayoutParams(MATCH_PARENT, WRAP_CONTENT));

        LinearLayout readout = row();
        lamp = new View(context);
        readout.addView(lamp, dp(11), dp(11));
        status = label("", 12, LIGHT);
        status.setPadding(dp(9), 0, 0, 0);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        status.setLetterSpacing(.11f);
        readout.addView(status, fill());
        TextView range = label("RANGE  300 FT", 12, 0xffcccac0);
        range.setTypeface(Typeface.MONOSPACE);
        range.setLetterSpacing(.08f);
        readout.addView(range);
        panel.addView(readout, MATCH_PARENT, dp(compact ? 29 : 34));
        meter = new Meter(context);
        panel.addView(meter, MATCH_PARENT, dp(compact ? 78 : 96));
        detail = label("", 14, 0xffdedcd3);
        detail.setGravity(Gravity.CENTER);
        detail.setAutoSizeTextTypeUniformWithConfiguration(10,14,1,TypedValue.COMPLEX_UNIT_SP);
        panel.addView(detail, MATCH_PARENT, dp(compact ? 34 : 44));
        LinearLayout actionRow = row();
        primary = new Key(true, activity::primary);
        actionRow.addView(primary, fill());
        clear = tool(R.drawable.ic_delete, "Clear pin", activity::clear);
        clear.setColorFilter(LIGHT);
        surface(clear, 0xff3b3c39, 0xff575852, 10);
        LayoutParams remove = new LayoutParams(dp(56), MATCH_PARENT);
        remove.leftMargin = dp(11);
        actionRow.addView(clear, remove);
        panel.addView(actionRow, MATCH_PARENT, dp(compact ? 49 : 57));
    }

    private void configureTiles(Context context) {
        var config = Configuration.getInstance();
        File cache = new File(context.getCacheDir(), "osm");
        File tiles = new File(cache, "tiles");
        tiles.mkdirs();
        config.setOsmdroidBasePath(cache);
        config.setOsmdroidTileCache(tiles);
        config.load(context, context.getSharedPreferences("map", Context.MODE_PRIVATE));
        config.setUserAgentValue("Beeper/1.0 (" + context.getPackageName() + ")");
        config.setTileFileSystemCacheMaxBytes(128L << 20);
        config.setTileFileSystemCacheTrimBytes(96L << 20);
    }

    void update(boolean active, boolean demo, boolean hidden, boolean locating,
                String state, String hint, double feet) {
        boolean pinned = overlay.target != null;
        overlay.live = active;
        map.invalidate();
        area.setVisibility(hidden ? GONE : VISIBLE);
        receiver.setVisibility(hidden ? VISIBLE : GONE);
        meter.setVisibility(hidden ? GONE : VISIBLE);
        meter.setFeet(feet);
        lamp.setBackground(shape(active || demo ? ORANGE : pinned ? 0xffffc064 : 0xff878881, 0xff191a17, 10));
        status.setText(state);
        detail.setText(hint);
        clear.setVisibility(pinned && !active && !demo ? VISIBLE : GONE);
        focus.setVisibility(pinned ? VISIBLE : GONE);
        locate.setColorFilter(locating ? 0xffd24b00 : INK);
        search.setVisibility(active || demo ? INVISIBLE : VISIBLE);
        locate.setVisibility(demo ? INVISIBLE : VISIBLE);
        if (demo) primary.set("Stop test", R.drawable.ic_stop);
        else if (active) primary.set("Stop tracking", R.drawable.ic_stop);
        else if (pinned) primary.set("Start tracking", R.drawable.ic_power);
        else primary.set("Drop pin", R.drawable.ic_pin);
        if (active || demo) secondary.set(hidden ? "Map" : "Receiver", hidden ? R.drawable.ic_map : R.drawable.ic_signal);
        else secondary.set("Test beep", R.drawable.ic_sound);
    }

    void beat() {
        meter.flash();
        receiver.flash();
    }

    private int dp(int value) { return Math.round(density * value); }
    private LayoutParams fill() { return new LayoutParams(0, MATCH_PARENT, 1); }

    private FrameLayout.LayoutParams corner(int side, int w, int h, int bottom) {
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(dp(w), dp(h), Gravity.BOTTOM | side);
        params.setMargins(dp(14), 0, dp(14), dp(bottom));
        return params;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        return row;
    }

    private TextView label(String text, int size, int color) {
        TextView v = new TextView(activity);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setSingleLine(true);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setGravity(Gravity.CENTER_VERTICAL);
        return v;
    }

    private Drawable icon(int res, int color) {
        Drawable d = activity.getDrawable(res).mutate();
        d.setTint(color);
        return d;
    }

    private GradientDrawable shape(int color, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        d.setStroke(dp(1), stroke);
        return d;
    }

    private void surface(View v, int color, int stroke, int radius) {
        v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33000000), shape(color, stroke, radius), null));
        v.setElevation(dp(3));
    }

    private ImageButton tool(int res, String description, Runnable action) {
        ImageButton b = new ImageButton(activity);
        b.setPadding(0,0,0,0);
        b.setImageDrawable(icon(res, INK));
        b.setContentDescription(description);
        surface(b, LIGHT, 0x30000000, 10);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private final class Key extends LinearLayout {
        final ImageView glyph;
        final TextView caption;
        final int ink;
        Key(boolean main, Runnable action) {
            super(activity);
            setGravity(Gravity.CENTER);
            setPadding(dp(14), 0, dp(14), 0);
            ink = main ? INK : LIGHT;
            glyph = new ImageView(activity);
            caption = label("", main ? 18 : 14, ink);
            caption.setTypeface(Typeface.create(main ? "sans-serif" : "sans-serif-medium", main ? Typeface.BOLD : Typeface.NORMAL));
            caption.setPadding(dp(9), 0, 0, 0);
            int size = dp(main ? 23 : 18);
            addView(glyph, size, size);
            addView(caption);
            surface(this, main ? ORANGE : 0xff30312e, main ? 0xffff9959 : 0xff4a4b47, 10);
            setOnClickListener(v -> action.run());
            setFocusable(true);
        }

        void set(String name, int res) {
            if (name.contentEquals(caption.getText())) return;
            caption.setText(name);
            glyph.setImageDrawable(icon(res, ink));
            setContentDescription(name);
        }
        @Override public CharSequence getAccessibilityClassName() { return "android.widget.Button"; }
    }
}
