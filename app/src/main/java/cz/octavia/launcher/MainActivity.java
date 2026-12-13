package cz.octavia.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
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

    private TextView tvTime, tvDate, tvVoltage, tvBtStatus;
    private TextView tvMusicTitle, tvMusicArtist;
    private TextView tvCanVolt, tvCanTemp, tvCanDoors, tvCanExtTemp;
    private ImageButton btnNav, btnMusic, btnCar, btnApps, btnPrev, btnPlay, btnNext;

    private Handler timeHandler = new Handler(Looper.getMainLooper());
    private boolean isPlaying = false;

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

                tvCanTemp.setText(temp + " °C");
                tvCanVolt.setText(String.format(Locale.getDefault(), "%.1f V", volt));
                tvVoltage.setText(String.format(Locale.getDefault(), "%.1f V", volt));
                tvCanExtTemp.setText(String.format(Locale.getDefault(), "%.1f °C", extTemp));

                if (doorStatus != 0) {
                    tvCanDoors.setText("⚠️ Otevřené dveře");
                    tvCanDoors.setTextColor(0xFFFF4444);
                } else {
                    tvCanDoors.setText("Všechny zavřené");
                    tvCanDoors.setTextColor(0xFF4BA82E);
                }
            }

            // Zpracování hudby (Bluetooth AVRCP metadata)
            if (action.equals("android.media.METADATA_CHANGED") || action.contains("music") || action.contains("play")) {
                String track = intent.getStringExtra("track");
                String artist = intent.getStringExtra("artist");
                if (track != null) tvMusicTitle.setText(track);
                if (artist != null) tvMusicArtist.setText(artist);
                tvBtStatus.setText("🟢 Bluetooth: Připojeno • Hraje");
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

        // Inicializace prvků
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

        // Nastavení tlačítek
        btnNav.setOnClickListener(v -> launchApp("com.google.android.apps.maps", "cz.seznam.mapy"));
        btnMusic.setOnClickListener(v -> launchApp("com.spotify.music", "com.android.music"));
        btnApps.setOnClickListener(v -> {
            Intent intent = new Intent(Intent.ACTION_ALL_APPS);
            try {
                startActivity(intent);
            } catch (Exception e) {
                Toast.makeText(this, "Otevírám seznam aplikací...", Toast.LENGTH_SHORT).show();
            }
        });

        btnPlay.setOnClickListener(v -> {
            isPlaying = !isPlaying;
            btnPlay.setImageResource(isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
            sendMediaKey(126); // PLAY/PAUSE intent
        });

        btnPrev.setOnClickListener(v -> sendMediaKey(88)); // PREVIOUS
        btnNext.setOnClickListener(v -> sendMediaKey(87)); // NEXT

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
