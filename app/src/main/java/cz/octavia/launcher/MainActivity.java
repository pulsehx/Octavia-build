package cz.octavia.launcher;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {

    private static final String PREFS_NAME = "octavia_launcher_prefs";
    private static final String KEY_THEME_INDEX = "theme_index";

    private View rootLayout;
    private View panelLeft, panelCenter, panelClock, panelMusic, panelCanbus;
    private ImageView ivMapBanner, ivMusicCover, ivCarStatus;
    private TextView tvMapTitle, tvMapHint, tvCanbusHeader;
    private TextView tvTime, tvDate, tvVoltage, tvBtStatus;
    private TextView tvMusicTitle, tvMusicArtist;
    private TextView tvCanVolt, tvCanTemp, tvCanOil, tvCanBoost, tvCanDoors, tvCanExtTemp;
    private ImageButton btnNav, btnMusic, btnCar, btnApps, btnPrev, btnPlay, btnNext;

    private final Handler liveHandler = new Handler(Looper.getMainLooper());
    private AudioManager audioManager;

    private boolean isPlaying = false;
    private boolean hasOpenDoors = false;
    private boolean hasLiveCanbus = false;
    private boolean hasLiveOilTemp = false;
    private boolean hasLiveBoost = false;
    private boolean hasLiveExtTemp = false;
    private boolean mediaSessionAvailable = false;
    private boolean hasCustomAlbumArt = false;
    private boolean receiverRegistered = false;
    private int currentThemeIndex = 0;
    private long startTimeMs = 0L;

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

    private final BroadcastReceiver carReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent == null) return;
            String action = intent.getAction();
            if (action == null) return;

            String lowerAction = action.toLowerCase(Locale.ROOT);
            if (lowerAction.contains("canbus") || lowerAction.contains("car") || lowerAction.contains("mcu")) {
                parseCanbusIntent(intent);
            }

            if (action.equals("android.media.METADATA_CHANGED") || lowerAction.contains("music") || lowerAction.contains("play")) {
                String track = intent.getStringExtra("track");
                if (track == null || track.isEmpty()) track = intent.getStringExtra("title");
                String artist = intent.getStringExtra("artist");
                if (track != null && !track.isEmpty() && tvMusicTitle != null) tvMusicTitle.setText(track);
                if (artist != null && !artist.isEmpty() && tvMusicArtist != null) tvMusicArtist.setText(artist);
                isPlaying = true;
                updateMediaVisuals();
            }

            if (action.equals(BluetoothAdapter.ACTION_STATE_CHANGED)) {
                updateBluetoothStatus();
            }

            if (action.equals(Intent.ACTION_BATTERY_CHANGED)) {
                updateBatteryLive(intent);
            }
        }
    };

    private void parseCanbusIntent(Intent intent) {
        hasLiveCanbus = true;
        int temp = intent.getIntExtra("water_temp", intent.getIntExtra("temp", Integer.MIN_VALUE));
        float volt = intent.getFloatExtra("battery_volt", intent.getFloatExtra("voltage", -1f));
        if (volt <= 0f) {
            int voltInt = intent.getIntExtra("volt", -1);
            if (voltInt > 0) volt = voltInt / 10f;
        }
        int doorStatus = intent.getIntExtra("door_status", intent.getIntExtra("doors", 0));
        float extTemp = intent.getFloatExtra("out_temp", intent.getFloatExtra("ext_temp", Float.NaN));
        float oilTemp = intent.getFloatExtra("oil_temp", intent.getFloatExtra("engine_oil", Float.NaN));
        float boostBar = intent.getFloatExtra("boost", intent.getFloatExtra("turbo_boost", Float.NaN));

        if (temp != Integer.MIN_VALUE && tvCanTemp != null) {
            tvCanTemp.setText("Chladicí kapalina: " + temp + " °C");
        }
        if (volt > 0f) {
            String voltText = String.format(Locale.getDefault(), "%.1f V", volt);
            if (tvCanVolt != null) tvCanVolt.setText("Napětí (CAN): " + voltText);
            if (tvVoltage != null) tvVoltage.setText(voltText);
        }
        if (!Float.isNaN(oilTemp) && tvCanOil != null) {
            hasLiveOilTemp = true;
            tvCanOil.setText(String.format(Locale.getDefault(), "Teplota oleje: %.0f °C", oilTemp));
            tvCanOil.setTextColor(themes[currentThemeIndex].textPrimary);
        }
        if (!Float.isNaN(boostBar) && tvCanBoost != null) {
            hasLiveBoost = true;
            tvCanBoost.setText(String.format(Locale.getDefault(), "Tlak turba: %.2f bar", boostBar));
            tvCanBoost.setTextColor(themes[currentThemeIndex].accentColor);
        }
        if (!Float.isNaN(extTemp)) {
            hasLiveExtTemp = true;
        }

        hasOpenDoors = (doorStatus != 0);
        updateDoorsDisplay();
        if (!Float.isNaN(extTemp)) {
            updateExtAndRamDisplay(extTemp);
        }
    }

    private final Runnable liveUpdater = new Runnable() {
        @Override
        public void run() {
            refreshAllLiveData();
            liveHandler.postDelayed(this, 1000);
        }
    };

    private void refreshAllLiveData() {
        SimpleDateFormat timeFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        SimpleDateFormat dateFormat = new SimpleDateFormat("EEEE, d. MMMM", new Locale("cs", "CZ"));
        Date now = new Date();

        if (tvTime != null) tvTime.setText(timeFormat.format(now));
        if (tvDate != null) tvDate.setText(dateFormat.format(now));

        Intent batterySticky = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (batterySticky != null) {
            updateBatteryLive(batterySticky);
        }

        updateBluetoothStatus();
        updateActiveMediaSession();
        updateAudioLive();
        updateFallbackLiveTelemetry();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        startTimeMs = System.currentTimeMillis();
        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);

        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        currentThemeIndex = prefs.getInt(KEY_THEME_INDEX, 0);

        initViews();
        setupListeners();
        applyTheme(currentThemeIndex);
        registerCarReceiverSafe();
        refreshAllLiveData();
    }

    @Override
    protected void onResume() {
        super.onResume();
        registerCarReceiverSafe();
        refreshAllLiveData();
        liveHandler.removeCallbacks(liveUpdater);
        liveHandler.post(liveUpdater);
    }

    @Override
    protected void onPause() {
        super.onPause();
        liveHandler.removeCallbacks(liveUpdater);
    }

    private void registerCarReceiverSafe() {
        if (receiverRegistered) return;
        try {
            IntentFilter filter = new IntentFilter();
            filter.addAction("com.tw.canbus");
            filter.addAction("com.syu.canbus");
            filter.addAction("com.ts.canbus");
            filter.addAction("android.media.METADATA_CHANGED");
            filter.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
            filter.addAction(Intent.ACTION_BATTERY_CHANGED);

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(carReceiver, filter, Context.RECEIVER_EXPORTED);
            } else {
                registerReceiver(carReceiver, filter);
            }
            receiverRegistered = true;
        } catch (Exception ignored) {
        }
    }

    private <T extends View> T findViewByName(String idName) {
        int resId = getResources().getIdentifier(idName, "id", getPackageName());
        if (resId == 0) return null;
        return findViewById(resId);
    }

    private void initViews() {
        rootLayout = findViewByName("root_layout");
        panelLeft = findViewByName("panel_left");
        panelCenter = findViewByName("panel_center");
        panelClock = findViewByName("panel_clock");
        panelMusic = findViewByName("panel_music");
        panelCanbus = findViewByName("panel_canbus");

        ivMapBanner = findViewByName("iv_map_banner");
        ivMusicCover = findViewByName("iv_music_cover");
        ivCarStatus = findViewByName("iv_car_status");

        tvMapTitle = findViewByName("tv_map_status");
        tvMapHint = findViewByName("tv_map_hint");
        tvCanbusHeader = findViewByName("tv_canbus_header");

        tvTime = findViewByName("tv_time");
        tvDate = findViewByName("tv_date");
        tvVoltage = findViewByName("tv_voltage");
        tvBtStatus = findViewByName("tv_bt_status");
        tvMusicTitle = findViewByName("tv_music_title");
        tvMusicArtist = findViewByName("tv_music_artist");
        tvCanVolt = findViewByName("tv_can_volt");
        tvCanTemp = findViewByName("tv_can_temp");
        tvCanOil = findViewByName("tv_can_oil");
        tvCanBoost = findViewByName("tv_can_boost");
        tvCanDoors = findViewByName("tv_can_doors");
        tvCanExtTemp = findViewByName("tv_can_ext_temp");

        btnNav = findViewByName("btn_nav");
        btnMusic = findViewByName("btn_music");
        btnCar = findViewByName("btn_car");
        btnApps = findViewByName("btn_apps");
        btnPrev = findViewByName("btn_prev");
        btnPlay = findViewByName("btn_play");
        btnNext = findViewByName("btn_next");
    }

    private void setupListeners() {
        if (btnNav != null) {
            btnNav.setOnClickListener(v -> launchApp("com.google.android.apps.maps", "cz.seznam.mapy"));
        }
        if (btnMusic != null) {
            btnMusic.setOnClickListener(v -> launchApp("com.spotify.music", "com.android.music"));
        }
        if (btnCar != null) {
            btnCar.setOnClickListener(v -> showMainOptionsDialog());
            btnCar.setOnLongClickListener(v -> {
                showThemePickerDialog();
                return true;
            });
        }
        if (btnApps != null) {
            btnApps.setOnClickListener(v -> {
                Intent intent = new Intent(Intent.ACTION_MAIN);
                intent.addCategory(Intent.CATEGORY_LAUNCHER);
                try {
                    startActivity(Intent.createChooser(intent, "Aplikace"));
                } catch (Exception e) {
                    Toast.makeText(this, "Seznam aplikací nelze otevřít", Toast.LENGTH_SHORT).show();
                }
            });
        }
        if (btnPlay != null) {
            btnPlay.setOnClickListener(v -> {
                isPlaying = !isPlaying;
                updateMediaVisuals();
                controlActiveSession(isPlaying ? "play" : "pause");
            });
        }
        if (btnPrev != null) {
            btnPrev.setOnClickListener(v -> controlActiveSession("prev"));
        }
        if (btnNext != null) {
            btnNext.setOnClickListener(v -> controlActiveSession("next"));
        }
    }

    private void showMainOptionsDialog() {
        String[] options = {
                "Vybrat téma vzhledu (12 motivů)",
                "Nastavit výchozí domovskou obrazovku",
                "Povolit přístup k oznámením (názvy skladeb)",
                "Nastavení Bluetooth / Aplikací",
                "Přepnout test stavu dveří"
        };

        new AlertDialog.Builder(this)
                .setTitle("Nastavení launcheru")
                .setItems(options, (dialog, which) -> {
                    switch (which) {
                        case 0:
                            showThemePickerDialog();
                            break;
                        case 1:
                            openSafeSettings(Settings.ACTION_HOME_SETTINGS, "Výchozí domovskou obrazovku nastavíte v Nastavení -> Aplikace");
                            break;
                        case 2:
                            openSafeSettings(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "Přístup k oznámením povolíte v Nastavení -> Aplikace");
                            break;
                        case 3:
                            openSafeSettings(Settings.ACTION_BLUETOOTH_SETTINGS, "Nastavení Bluetooth se nepodařilo otevřít");
                            break;
                        case 4:
                            hasOpenDoors = !hasOpenDoors;
                            updateDoorsDisplay();
                            Toast.makeText(this, hasOpenDoors ? "Test: Otevřené dveře" : "Test: Dveře zavřené", Toast.LENGTH_SHORT).show();
                            break;
                    }
                })
                .setNegativeButton("Zavřít", null)
                .show();
    }

    private void openSafeSettings(String action, String fallbackMsg) {
        try {
            startActivity(new Intent(action));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (Exception ignored) {
                Toast.makeText(this, fallbackMsg, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void updateActiveMediaSession() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        try {
            MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
            if (msm == null) return;
            ComponentName listenerComp = new ComponentName(this, MusicListenerService.class);
            List<MediaController> controllers = msm.getActiveSessions(listenerComp);
            mediaSessionAvailable = (controllers != null && !controllers.isEmpty());
            if (!mediaSessionAvailable) {
                hasCustomAlbumArt = false;
                if (tvMusicArtist != null && "Přehrávání aktivní".contentEquals(tvMusicArtist.getText())) {
                    tvMusicArtist.setText("Povolte přístup k oznámením pro názvy");
                }
                return;
            }

            MediaController active = controllers.get(0);
            MediaMetadata metadata = active.getMetadata();
            if (metadata != null) {
                String title = metadata.getString(MediaMetadata.METADATA_KEY_TITLE);
                String artist = metadata.getString(MediaMetadata.METADATA_KEY_ARTIST);
                Bitmap art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (art == null) {
                    art = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART);
                }

                if (title != null && !title.isEmpty() && tvMusicTitle != null) {
                    tvMusicTitle.setText(title);
                }
                if (artist != null && !artist.isEmpty() && tvMusicArtist != null) {
                    tvMusicArtist.setText(artist);
                }
                if (art != null && ivMusicCover != null) {
                    ivMusicCover.clearColorFilter();
                    ivMusicCover.setImageBitmap(art);
                    hasCustomAlbumArt = true;
                } else {
                    hasCustomAlbumArt = false;
                }
            }

            PlaybackState state = active.getPlaybackState();
            if (state != null) {
                boolean activeState = (state.getState() == PlaybackState.STATE_PLAYING
                        || state.getState() == PlaybackState.STATE_BUFFERING);
                if (activeState != isPlaying) {
                    isPlaying = activeState;
                    updateMediaVisuals();
                }
            }
        } catch (SecurityException se) {
            mediaSessionAvailable = false;
            hasCustomAlbumArt = false;
        } catch (Exception ignored) {
        }
    }

    private void controlActiveSession(String command) {
        boolean handledBySession = false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            try {
                MediaSessionManager msm = (MediaSessionManager) getSystemService(Context.MEDIA_SESSION_SERVICE);
                if (msm != null) {
                    ComponentName listenerComp = new ComponentName(this, MusicListenerService.class);
                    List<MediaController> controllers = msm.getActiveSessions(listenerComp);
                    if (controllers != null && !controllers.isEmpty()) {
                        MediaController.TransportControls tc = controllers.get(0).getTransportControls();
                        if ("play".equals(command)) tc.play();
                        else if ("pause".equals(command)) tc.pause();
                        else if ("prev".equals(command)) tc.skipToPrevious();
                        else if ("next".equals(command)) tc.skipToNext();
                        handledBySession = true;
                    }
                }
            } catch (SecurityException ignored) {
                handledBySession = false;
            } catch (Exception ignored) {
                handledBySession = false;
            }
        }

        if (!handledBySession) {
            if ("play".equals(command)) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY);
            else if ("pause".equals(command)) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PAUSE);
            else if ("prev".equals(command)) sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS);
            else if ("next".equals(command)) sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT);
        }
    }

    private void updateBatteryLive(Intent batteryIntent) {
        int level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        int tempTenths = batteryIntent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250);
        float sysTemp = tempTenths / 10f;
        int pct = (scale > 0 && level >= 0) ? (level * 100 / scale) : 100;

        float estVolt = 12.2f + (pct / 100f) * 2.1f;
        if (!hasLiveCanbus) {
            String voltText = String.format(Locale.getDefault(), "%.1f V (%d%%)", estVolt, pct);
            if (tvVoltage != null) tvVoltage.setText(voltText);
            if (tvCanVolt != null) tvCanVolt.setText("Napětí (SYS): " + voltText);
            if (tvCanTemp != null) tvCanTemp.setText(String.format(Locale.getDefault(), "Teplota jednotky: %.1f °C", sysTemp));
        }
    }

    private void updateBluetoothStatus() {
        if (tvBtStatus == null) return;
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            tvBtStatus.setText("Bluetooth: Nedostupné");
            return;
        }
        if (!adapter.isEnabled()) {
            tvBtStatus.setText("Bluetooth: Vypnuto");
            return;
        }
        tvBtStatus.setText(isPlaying ? "Bluetooth: Aktivní • Hraje" : "Bluetooth: Zapnuto • Ready");
    }

    private void updateAudioLive() {
        if (mediaSessionAvailable) return;
        boolean musicActive = audioManager != null && audioManager.isMusicActive();
        if (musicActive != isPlaying) {
            isPlaying = musicActive;
            updateMediaVisuals();
        }
    }

    private void updateMediaVisuals() {
        if (btnPlay != null) {
            btnPlay.setImageResource(isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
        }
        if (!hasCustomAlbumArt && ivMusicCover != null) {
            ivMusicCover.setImageResource(android.R.drawable.ic_media_play);
            ivMusicCover.setColorFilter(themes[currentThemeIndex].accentColor);
        }
        if (isPlaying && tvMusicArtist != null && "Čekám na přehrávání...".contentEquals(tvMusicArtist.getText())) {
            tvMusicArtist.setText("Přehrávání aktivní");
        }
    }

    private void updateFallbackLiveTelemetry() {
        updateExtAndRamDisplay(Float.NaN);
        updateDoorsDisplay();
        if (!hasLiveOilTemp && tvCanOil != null) {
            tvCanOil.setText("Teplota oleje: bez OBD (-- °C)");
            tvCanOil.setTextColor(themes[currentThemeIndex].textSecondary);
        }
        if (!hasLiveBoost && tvCanBoost != null) {
            tvCanBoost.setText("Tlak turba: bez OBD (-- bar)");
            tvCanBoost.setTextColor(themes[currentThemeIndex].textSecondary);
        }
    }

    private void updateExtAndRamDisplay(float extTemp) {
        if (tvCanExtTemp == null) return;
        long elapsedSec = (System.currentTimeMillis() - startTimeMs) / 1000L;
        long mins = elapsedSec / 60L;
        long secs = elapsedSec % 60L;

        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        long freeMb = 0L;
        if (am != null) {
            am.getMemoryInfo(mi);
            freeMb = mi.availMem / (1024L * 1024L);
        }

        if (!Float.isNaN(extTemp)) {
            tvCanExtTemp.setText(String.format(Locale.getDefault(), "Venkovní: %.1f °C | RAM: %d MB", extTemp, freeMb));
        } else if (!hasLiveExtTemp) {
            tvCanExtTemp.setText(String.format(Locale.getDefault(), "RAM: %d MB | Běh: %02d:%02d", freeMb, mins, secs));
        }
    }

    private void showThemePickerDialog() {
        String[] names = new String[themes.length];
        for (int i = 0; i < themes.length; i++) {
            names[i] = themes[i].name;
        }

        new AlertDialog.Builder(this)
                .setTitle("Vyber motiv vzhledu (12)")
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

        if (tvCanOil != null) {
            tvCanOil.setTextColor(hasLiveOilTemp ? theme.textPrimary : theme.textSecondary);
        }
        if (tvCanBoost != null) {
            tvCanBoost.setTextColor(hasLiveBoost ? theme.accentColor : theme.textSecondary);
        }

        setIconTintIfNotNull(btnNav, theme.accentColor);
        setIconTintIfNotNull(btnMusic, theme.accentColor);
        setIconTintIfNotNull(btnCar, theme.accentColor);
        setIconTintIfNotNull(btnApps, theme.textPrimary);
        setIconTintIfNotNull(btnPrev, theme.textPrimary);
        setIconTintIfNotNull(btnPlay, theme.accentColor);
        setIconTintIfNotNull(btnNext, theme.textPrimary);

        if (ivMapBanner != null) ivMapBanner.setColorFilter(theme.accentColor);
        if (ivMusicCover != null && !hasCustomAlbumArt) ivMusicCover.setColorFilter(theme.accentColor);
        if (ivCarStatus != null) ivCarStatus.setColorFilter(theme.accentColor);

        updateDoorsDisplay();
    }

    private void updateDoorsDisplay() {
        if (tvCanDoors == null) return;
        if (hasOpenDoors) {
            tvCanDoors.setText("Dveře: Otevřené");
            tvCanDoors.setTextColor(0xFFFF4444);
        } else {
            tvCanDoors.setText("Dveře: Zavřené");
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

    private void setIconTintIfNotNull(ImageView button, int color) {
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
        if (audioManager != null) {
            audioManager.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, keyCode));
            audioManager.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, keyCode));
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        liveHandler.removeCallbacks(liveUpdater);
        if (receiverRegistered) {
            try {
                unregisterReceiver(carReceiver);
            } catch (Exception ignored) {
            }
            receiverRegistered = false;
        }
    }
}
