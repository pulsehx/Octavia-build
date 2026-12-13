package cz.octavia.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {

    private TextView clockText;
    private TextView canLogText;

    // Přijímač pro běžné čínské CANBUS broadcasty (Allwinner / MTK / UIS)
    private final BroadcastReceiver canReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (intent != null && intent.getAction() != null) {
                String info = "CAN: " + intent.getAction();
                if (intent.getExtras() != null) {
                    info += " | Data: " + intent.getExtras().toString();
                }
                canLogText.setText(info);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Hlavní rozvržení (tmavý režim do auta)
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#0D1117"));
        root.setPadding(40, 30, 40, 30);
        root.setGravity(Gravity.CENTER_HORIZONTAL);

        // Nadpis
        TextView title = new TextView(this);
        title.setText("ŠKODA OCTAVIA // SYSTEM v0.1");
        title.setTextColor(Color.parseColor("#4BA82E")); // Škoda zelená
        title.setTextSize(18);
        title.setTypeface(null, Typeface.BOLD);
        root.addView(title);

        // Velké hodiny
        clockText = new TextView(this);
        clockText.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));
        clockText.setTextColor(Color.WHITE);
        clockText.setTextSize(72);
        clockText.setTypeface(null, Typeface.BOLD);
        clockText.setPadding(0, 20, 0, 10);
        root.addView(clockText);

        // Diagnostické okno pro CANBUS
        canLogText = new TextView(this);
        canLogText.setText("Čekám na signál z CANBUSu (otevři dveře nebo otoč klimatizací)...");
        canLogText.setTextColor(Color.parseColor("#8B949E"));
        canLogText.setTextSize(16);
        canLogText.setPadding(0, 20, 0, 30);
        root.addView(canLogText);

        // Tlačítko pro návrat do klasického nastavení Androidu (bezpečnostní pojistka!)
        Button settingsBtn = new Button(this);
        settingsBtn.setText("OTEVŘÍT NASTAVENÍ RÁDIA");
        settingsBtn.setBackgroundColor(Color.parseColor("#21262D"));
        settingsBtn.setTextColor(Color.WHITE);
        settingsBtn.setOnClickListener(v -> {
            startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS));
        });
        root.addView(settingsBtn);

        setContentView(root);
    }

    @Override
    protected void onResume() {
        super.onResume();
        clockText.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));

        // Registrace nejčastějších CANBUS kanálů čínských rádií
        IntentFilter filter = new IntentFilter();
        filter.addAction("com.tw.canbus.ACTION_CANBUS");
        filter.addAction("com.xyauto.broadcast.canbus");
        filter.addAction("com.ts.canbus.DATA");
        filter.addAction("com.syu.canbus");
        registerReceiver(canReceiver, filter);
    }

    @Override
    protected void onPause() {
        super.onPause();
        try {
            unregisterReceiver(canReceiver);
        } catch (Exception ignored) {}
    }
}
