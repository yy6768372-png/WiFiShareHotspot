package com.example.wifishare;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.*;
import android.net.wifi.*;
import android.os.*;
import android.provider.Settings;
import android.text.InputType;
import android.widget.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.*;

public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private WifiManager wifi;
    private TextView status;
    private String internet = "checking...";
    private int ticks;

    private final Runnable refresh = new Runnable() {
        public void run() {
            if (ticks++ % 5 == 0) checkInternet();
            show();
            ui.postDelayed(this, 2000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        wifi = (WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(24, 24, 24, 24);
        button(box, "1. Scan and connect Wi-Fi", this::scan);
        button(box, "Open Wi-Fi settings", () -> startActivity(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        button(box, "2. Start Sharing", this::start);
        button(box, "Stop Sharing", () -> stopService(new Intent(this, ShareService.class)));
        status = new TextView(this);
        status.setTextSize(16);
        status.setTextIsSelectable(true);
        box.addView(status);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        setContentView(scroll);
        askPermission();
    }

    @Override protected void onResume() { super.onResume(); ui.post(refresh); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(refresh); }

    private void button(LinearLayout box, String text, Runnable action) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(v -> action.run());
        box.addView(b);
    }

    private boolean askPermission() {
        if (Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED) return true;
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION}, 1);
        return false;
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    private void scan() {
        if (!askPermission()) return;
        if (!wifi.isWifiEnabled()) wifi.setWifiEnabled(true);
        wifi.startScan();
        toast("Scanning... keep Location ON");
        ui.postDelayed(this::showNetworks, 4000);
    }

    private void showNetworks() {
        if (isFinishing()) return;
        List<ScanResult> found = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (ScanResult r : wifi.getScanResults())
            if (!r.SSID.isEmpty() && names.add(r.SSID)) found.add(r);
        if (found.isEmpty()) { toast("No networks. Turn Location ON and retry."); return; }
        String[] items = new String[found.size()];
        for (int i = 0; i < items.length; i++)
            items[i] = found.get(i).SSID + "  (" + found.get(i).level + " dBm)";
        new AlertDialog.Builder(this).setTitle("Choose network")
                .setItems(items, (d, i) -> askPassword(found.get(i))).show();
    }

    private void askPassword(ScanResult r) {
        boolean wpa = r.capabilities.contains("PSK");
        if (!wpa && (r.capabilities.contains("WEP") || r.capabilities.contains("EAP")
                || r.capabilities.contains("SAE"))) {
            toast("Use Wi-Fi settings for this network type");
            return;
        }
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        input.setHint(wpa ? "Password" : "Open network: leave empty");
        new AlertDialog.Builder(this).setTitle("Connect to " + r.SSID).setView(input)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Connect", (d, w) -> connect(r.SSID, wpa, input.getText().toString()))
                .show();
    }

    private void connect(String ssid, boolean wpa, String password) {
        WifiConfiguration c = new WifiConfiguration();
        c.SSID = "\"" + ssid + "\"";
        if (wpa) c.preSharedKey = "\"" + password + "\"";
        else c.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE);
        int id = wifi.addNetwork(c);
        if (id < 0) { toast("Android refused (maybe already saved). Use Wi-Fi settings."); return; }
        wifi.disconnect();
        wifi.enableNetwork(id, true);
        wifi.reconnect();
        toast("Connecting...");
    }

    private void start() {
        if (!askPermission()) return;
        if (!getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)) {
            alternatives("This phone does not report Wi-Fi Direct support.");
            return;
        }
        if (ShareService.wifiNetwork(this) == null) { toast("Connect to Wi-Fi first"); return; }
        Intent i = new Intent(this, ShareService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
        else startService(i);
    }

    private void alternatives(String why) {
        new AlertDialog.Builder(this).setTitle("Sharing not possible")
                .setMessage(why + "\n\nAlternatives:\n- Connect the other phone to the same router\n"
                        + "- A Wi-Fi repeater or travel router\n- USB tethering to a PC, if your phone offers it")
                .setPositiveButton("OK", null).show();
    }

    private void checkInternet() {
        Network n = ShareService.wifiNetwork(this);
        if (n == null) { internet = "no Wi-Fi"; return; }
        new Thread(() -> {
            String result = "NOT reachable (login page or no internet)";
            try {
                HttpURLConnection h = (HttpURLConnection)
                        n.openConnection(new URL("https://www.google.com/generate_204"));
                h.setConnectTimeout(5000);
                h.setReadTimeout(5000);
                if (h.getResponseCode() == 204) result = "working";
                h.disconnect();
            } catch (Exception ignored) { }
            internet = result;
        }).start();
    }

    private void show() {
        boolean onWifi = ShareService.wifiNetwork(this) != null;
        String model = Build.MODEL + ", Android " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")";
        boolean direct = getPackageManager().hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT);
        status.setText("Phone: " + model
                + "\nWi-Fi Direct: " + (direct ? "yes" : "no")
                + "\nWi-Fi: " + (onWifi ? wifi.getConnectionInfo().getSSID() : "not connected")
                + "\nInternet: " + internet
                + "\nWi-Fi + sharing together: " + (ShareService.info.isEmpty() ? "not tested (press Start)"
                        : onWifi ? "WORKING" : "Wi-Fi dropped")
                + "\n\n" + ShareService.message + "\n" + ShareService.info);
    }
}
