package com.example.wifishare;

import android.app.*;
import android.content.*;
import android.net.*;
import android.net.wifi.WifiManager;
import android.net.wifi.p2p.*;
import android.os.*;

public class ShareService extends Service {
    static volatile String message = "Sharing is OFF", info = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ProxyServer proxy = new ProxyServer(this);
    private WifiP2pManager p2p;
    private WifiP2pManager.Channel channel;
    private PowerManager.WakeLock cpu;
    private WifiManager.WifiLock radio;
    private boolean running;
    private String error;

    static Network wifiNetwork(Context c) {
        ConnectivityManager cm = (ConnectivityManager) c.getSystemService(CONNECTIVITY_SERVICE);
        for (Network n : cm.getAllNetworks()) {
            NetworkCapabilities caps = cm.getNetworkCapabilities(n);
            if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return n;
        }
        return null;
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        if (running) return START_NOT_STICKY;
        running = true;
        Notification.Builder n;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                    new NotificationChannel("share", "Sharing", NotificationManager.IMPORTANCE_LOW));
            n = new Notification.Builder(this, "share");
        } else n = new Notification.Builder(this);
        startForeground(1, n.setContentTitle("WiFi Share is running")
                .setSmallIcon(android.R.drawable.stat_sys_upload)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class), 0)).build());

        cpu = ((PowerManager) getSystemService(POWER_SERVICE))
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "wifishare:cpu");
        cpu.acquire();
        radio = ((WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE))
                .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "wifishare");
        radio.acquire();

        message = "Starting...";
        p2p = (WifiP2pManager) getSystemService(WIFI_P2P_SERVICE);
        channel = p2p == null ? null : p2p.initialize(this, getMainLooper(), null);
        if (channel == null) { fail("Wi-Fi Direct is unavailable"); return START_NOT_STICKY; }
        // Clear any old group first, then create a new one.
        p2p.removeGroup(channel, new WifiP2pManager.ActionListener() {
            public void onSuccess() { handler.postDelayed(ShareService.this::createGroup, 1000); }
            public void onFailure(int r) { createGroup(); }
        });
        return START_NOT_STICKY;
    }

    private void createGroup() {
        if (!running) return;
        p2p.createGroup(channel, new WifiP2pManager.ActionListener() {
            public void onSuccess() { handler.postDelayed(poll, 1500); }
            public void onFailure(int r){
                fail("Android could not create the hotspot (error " + r + "). Turn Wi-Fi and "
                        + "Location ON, restart the phone, retry. If it still fails, this phone "
                        + "cannot do it: use a repeater or travel router.");
            }
        });
    }

    private final Runnable poll = new Runnable() {
        public void run() {
            if (!running) return;
            p2p.requestGroupInfo(channel, g -> {
                if (!running) return;
                if (g == null || !g.isGroupOwner()) {
                    info = "";
                    message = "Waiting for hotspot (keep Location ON; press Stop to retry)";
                    return;
                }
                boolean ok = proxy.start();
                message = ok ? "Sharing is ON" : "Hotspot is up, proxy starting...";
                StringBuilder s = new StringBuilder("\nOn the OTHER phone:\nWi-Fi name: "
                        + g.getNetworkName() + "\nPassword: " + g.getPassphrase()
                        + "\nProxy: Manual\nHost: " + ProxyServer.HOST + "\nPort: " + ProxyServer.PORT
                        + "\n\nConnected (Wi-Fi Direct list):");
                for (WifiP2pDevice d : g.getClientList())
                    s.append("\n- ").append(d.deviceName).append(' ').append(d.deviceAddress);
                s.append("\nSessions using proxy (last 2 min):").append(proxy.recentClients());
                info = s.toString();
            });
            handler.postDelayed(this, 3000);
        }
    };

    private void fail(String why) {
        error = why;
        message = why;
        stopSelf();
    }

    @Override public void onDestroy() {
        running = false;
        handler.removeCallbacksAndMessages(null);
        proxy.stop();
        if (channel != null) p2p.removeGroup(channel, null);
        if (cpu != null && cpu.isHeld()) cpu.release();
        if (radio != null && radio.isHeld()) radio.release();
        info = "";
        message = error != null ? error : "Sharing is OFF";
        super.onDestroy();
    }
}