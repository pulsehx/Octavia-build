package cz.octavia.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "octavia_launcher_prefs";
    private static final String KEY_THEME_INDEX = "theme_index";

    private View rootLayout;
    private View panelLeft, panelCenter, panelClock, panelMusic, panelCanbus;
    private TextView tvMapTitle, tvMapHint, tvCanbusHeader;
    private TextView tvTime, tvDate, tvVoltage, tvBtStatus;
    private TextView tvMusicTitle, tvMusicArtist;
    private TextView tvCanVolt, tvCanTemp, tvCanDoors, tvCanExtTemp;
    private ImageButton btnNav, btnMusic, btnCar, btnApps, btnPrev, btnPlay, btnNext;

    private final Handler timeHandler = new Handler(Looper.getMainLooper());
    private boolean isPlaying = false;
    private boolean hasOpenDoors = false;
    private int currentThemeIndex = 0;

    private static class ThemePreset {
        final String name;
        final int bgColor;
        final int cardColor;
        final int accentColor;
        final int textPrimary;
        final int textSecondary;

        ThemePreset(String name, int bgColor, int cardColor, int accentColor, int textPrimary, int textSecondary) {
            this.name = name;
            this.bgColor = bgColor;
            this.cardColor = cardColor;
            this.accentColor = accentColor;
            this.textPrimary = textPrimary;
            this.textSecondary = textSecondary;
        }
    }

    private final ThemePreset[] themes = new ThemePreset[]{
            new ThemePreset("1. Octavia vRS (Zelená)", 0xFF0F1115, 0xFF16191E, 0xFF4BA82E, 0xFFFFFFFF, 0xFF8A929A),
            new ThemePreset("2. CarPlay Dark", 0xFF090A0D, 0xFF14171F, 0xFF0A84FF, 0xFFFFFFFF, 0xFF98A2B3),
            new ThemePreset("3. Tesla Minimal", 0xFF0B0C0E, 0xFF13151A, 0xFFE5E7EB, 0xFFF9FAFB, 0xFF9CA3AF),
            new ThemePreset("4. Futuristic HUD", 0xFF050B14, 0xFF0B1626, 0xFF00E5FF, 0xFFE0F7FA, 0xFF7FA6B2),
            new ThemePreset("5. Cyber Amber", 0xFF120E09, 0xFF1C160E, 0xFFFF9800, 0xFFFFF8E1, 0xFFB8A384),
            new ThemePreset("6. Crimson Sport", 0xFF14090B, 0xFF1F1013, 0xFFEF4444, 0xFFFFFFFF, 0xFFB59398),
            new ThemePreset("7. Ice Glacier", 0xFF08111A, 0xFF101E2C, 0xFF38BDF8, 0xFFF0F9FF, 0xFF8FB3C9),
            new ThemePreset("8. Violet Synth", 0xFF0E0918, 0xFF181029, 0xFFC084FC, 0xFFFAF5FF, 0xFFA594C2),
            new ThemePreset("9. Emerald Eco", 0xFF07120E, 0xFF0E1F19, 0xFF10B981, 0xFFECFDF5, 0xFF86B09E),
            new ThemePreset("10. Gold Edition", 0xFF12100A, 0xFF1C1910, 0xFFEAB308, 0xFFFEFCE8, 0xFFB5AA84),
            new ThemePreset("11. Stealth Gray", 0xFF101012, 0xFF18181B, 0xFFA1A1AA, 0xFFF4F4F5, 0xFF8E8E96),
            new ThemePreset("12. Daylight Clean", 0xFFE5E7EB, 0xFFFFFFFF, 0xFF16A34A, 0xFF111827, 0xFF4B5563)
    };

    // Přijímač pro CANBUS zprávy z auta a hudbu
    private final BroadcastReceiver carReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (action == null) return;

            // Zpracování CANBUS dat (podle čínských rádií: com.tw.canbus, com.syu.canbus atd.)
            if (action.contains("canbus") || action.contains("CANBUS")) {
                int temp = intent.getIntExtra("water_temp", 88);
                float volt = intent.getFloatExtra("battery_volt", 14.1f);
                int doorStatus = intent.getIntExtra("door_status", 0);
                float extTemp = intent.getFloatExtra("out_temp", 3.0f);

                tvCanTemp.setText("Chladicí kapalina: " + temp + " °C");
                tvCanVolt.setText(String.format(Locale.getDefault(), "Napětí: %.1f V", volt));
                tvVoltage.setText(String.format(Locale.getDefault(), "%.1f V", volt));
                tvCanExtTemp.setText(String.format(Locale.getDefault(), "Venkovní teplota: %.1f °C", extTemp));

                hasOpenDoors = (doorStatus != 0);
                updateDoorsDisplay();
            }

            // Zpracování hudby (Bluetooth AVRCP metadata)
            if (action.equals("android.media.METADATA_CHANGED") || action.contains("music") || action.contains("play")) {
                String track = intent.getStringExtra("track");
                String artist = intent.getStringExtra("artist");
                if (track != null && !track.isEmpty()) tvMusicTitle.setText(track);
                if (artist != null && !artist.isEmpty()) tvMusicArtist.setText(artist);
                tvBtStatus.setText("Bluetooth: Připojeno • Hraje");
            }
        }
    };

    private final Runnable timeUpdater = new Runnable() {
        @Override
        public void run() {
            SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm", Locale.getDefault());
            SimpleDateFormat dateFormat = new SimpleDateFormat("EEEE, d. MMMM", new Locale("cs", "CZ"));
            Date now = new Date();

            tvTime.setText(timeFormat.format(now));
            tvDate.setText(dateFormat.format(now));

            timeHandler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentThemeIndex = prefs.getInt(KEY_THEME_INDEX, 0);

        initViews();
        setupListeners();
        applyTheme(currentThemeIndex);

        // Registrace auto-connect a CANBUS příjmu
        IntentFilter filter = new IntentFilter();
        filter.addAction("com.tw.canbus");
        filter.addAction("com.syu.canbus");
        filter.addAction("com.ts.canbus");
        filter.addAction("android.media.METADATA_CHANGED");
        filter.addAction("android.bluetooth.adapter.action.STATE_CHANGED");
        registerReceiver(carReceiver, filter);

        timeHandler.post(timeUpdater);
    }

    private void initViews() {
        rootLayout = findViewById(R.id.root_layout);
        panelLeft = findViewById(R.id.panel_left);
        panelCenter = findViewById(R.id.panel_center);
        panelClock = findViewById(R.id.panel_clock);
        panelMusic = findViewById(R.id.panel_music);
        panelCanbus = findViewById(R.id.panel_canbus);

        tvMapTitle = findViewById(R.id.tv_map_status);
        tvMapHint = findViewById(R.id.tv_map_hint);
        tvCanbusHeader = findViewById(R.id.tv_canbus_header);

        tvTime = findViewById(R.id.tv_time);
        tvDate = findViewById(R.id.tv_date);
        tvVoltage = findViewById(R.id.tv_voltage);
        tvBtStatus = findViewById(R.id.tv_bt_status);
        tvMusicTitle = findViewById(R.id.tv_music_title);
        tvMusicArtist = findViewById(R.id.tv_music_artist);
        tvCanVolt = findViewById(R.id.tv_can_volt);
        tvCanTemp = findViewById(R.id.tv_can_temp);
        tvCanDoors = findViewById(R.id.tv_can_doors);
        tvCanExtTemp = findViewById(R.id.tv_can_ext_temp);

        btnNav = findViewById(R.id.btn_nav);
        btnMusic = findViewById(R.id.btn_music);
        btnCar = findViewById(R.id.btn_car);
        btnApps = findViewById(R.id.btn_apps);
        btnPrev = findViewById(R.id.btn_prev);
        btnPlay = findViewById(R.id.btn_play);
        btnNext = findViewById(R.id.btn_next);
    }

    private void setupListeners() {
        btnNav.setOnClickListener(v -> launchApp("com.google.android.apps.maps", "cz.seznam.mapy"));
        btnMusic.setOnClickListener(v -> launchApp("com.spotify.music", "com.android.music"));

        // Tlačítko auta/nastavení otevře výběr z 12 témat vzhledu
        btnCar.setOnClickListener(v -> showThemePickerDialog());

        btnApps.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_ALL_APPS);
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, "Seznam aplikací není v tomto systému dostupný", Toast.LENGTH_SHORT).show();
            }
        });

        btnPlay.setOnClickListener(v -> {
            isPlaying = !isPlaying;
            btnPlay.setImageResource(isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
            sendMediaKey(126); // PLAY/PAUSE intent
        });

        btnPrev.setOnClickListener(v -> sendMediaKey(88)); // PREVIOUS
        btnNext.setOnClickListener(v -> sendMediaKey(87)); // NEXT
    }

    private void showThemePickerDialog() {
        String[] names = new String[themes.length];
        for (int i = 0; i < themes.length; i++) {
            names[i] = themes[i].name;
        }

        new AlertDialog.Builder(this)
                .setTitle("Vyber motiv vzhledu")
                .setSingleChoiceItems(names, currentThemeIndex, (dialog, which) -> {
                    currentThemeIndex = which;
                    getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                            .edit()
                            .putInt(KEY_THEME_INDEX, currentThemeIndex)
                            .apply();
                    applyTheme(currentThemeIndex);
                    dialog.dismiss();
                })
                .setNegativeButton("Zavřít", null)
                .show();
    }

    private void applyTheme(int index) {
        if (index < 0 || index >= themes.length) {
            index = 0;
        }
        ThemePreset theme = themes[index];

        setBackgroundIfNotNull(rootLayout, theme.bgColor);
        setBackgroundIfNotNull(panelLeft, theme.cardColor);
        setBackgroundIfNotNull(panelCenter, theme.cardColor);
        setBackgroundIfNotNull(panelClock, theme.cardColor);
        setBackgroundIfNotNull(panelMusic, theme.cardColor);
        setBackgroundIfNotNull(panelCanbus, theme.cardColor);

        setTextColorIfNotNull(tvMapTitle, theme.accentColor);
        setTextColorIfNotNull(tvMapHint, theme.textSecondary);
        setTextColorIfNotNull(tvCanbusHeader, theme.accentColor);

        setTextColorIfNotNull(tvTime, theme.textPrimary);
        setTextColorIfNotNull(tvDate, theme.textSecondary);
        setTextColorIfNotNull(tvVoltage, theme.accentColor);
        setTextColorIfNotNull(tvBtStatus, theme.accentColor);

        setTextColorIfNotNull(tvMusicTitle, theme.textPrimary);
        setTextColorIfNotNull(tvMusicArtist, theme.textSecondary);

        setTextColorIfNotNull(tvCanVolt, theme.textPrimary);
        setTextColorIfNotNull(tvCanTemp, theme.textPrimary);
        setTextColorIfNotNull(tvCanExtTemp, theme.textPrimary);

        setIconTintIfNotNull(btnNav, theme.accentColor);
        setIconTintIfNotNull(btnMusic, theme.accentColor);
        setIconTintIfNotNull(btnCar, theme.accentColor);
        setIconTintIfNotNull(btnApps, theme.textPrimary);
        setIconTintIfNotNull(btnPrev, theme.textPrimary);
        setIconTintIfNotNull(btnPlay, theme.accentColor);
        setIconTintIfNotNull(btnNext, theme.textPrimary);

        updateDoorsDisplay();
    }

    private void updateDoorsDisplay() {
        if (tvCanDoors == null) return;
        if (hasOpenDoors) {
            tvCanDoors.setText("Otevřené dveře");
            tvCanDoors.setTextColor(0xFFFF4444);
        } else {
            tvCanDoors.setText("Dveře: Všechny zavřené");
            ThemePreset theme = themes[currentThemeIndex];
            tvCanDoors.setTextColor(theme.accentColor);
        }
    }

    private void setBackgroundIfNotNull(View view, int color) {
        if (view != null) {
            view.setBackgroundColor(color);
        }
    }

    private void setTextColorIfNotNull(TextView view, int color) {
        if (view != null) {
            view.setTextColor(color);
        }
    }

    private void setIconTintIfNotNull(ImageButton button, int color) {
        if (button != null) {
            button.setColorFilter(color);
        }
    }

    private void launchApp(String primaryPkg, String fallbackPkg) {
        Intent intent = getPackageManager().getLaunchIntentForPackage(primaryPkg);
        if (intent == null && fallbackPkg != null) {
            intent = getPackageManager().getLaunchIntentForPackage(fallbackPkg);
        }
        if (intent != null) {
            startActivity(intent);
        } else {
            Toast.makeText(this, "Aplikace není nainstalována", Toast.LENGTH_SHORT).show();
        }
    }

    private void sendMediaKey(int keyCode) {
        Intent intent = new Intent(Intent.ACTION_MEDIA_BUTTON);
        intent.putExtra(Intent.EXTRA_KEY_EVENT, new android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, keyCode));
        sendOrderedBroadcast(intent, null);
        intent.putExtra(Intent.EXTRA_KEY_EVENT, new android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, keyCode));
        sendOrderedBroadcast(intent, null);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        timeHandler.removeCallbacks(timeUpdater);
        unregisterReceiver(carReceiver);
    }
}
