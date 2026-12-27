package com.tclkey.mapper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.util.Log;

/**
 * One-shot boot receiver that restores Wireless Debugging (adb_wifi_enabled=1)
 * once Wi-Fi or Ethernet connects on TV boot, then exits immediately.
 */
public class BootAdbReceiver extends BroadcastReceiver {

    private static final String TAG = "TclKeyBootAdb";

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }
        final BootPolicy policy = DeviceSettings.BOOT;
        final int ticket = policy.ticket();
        if (!DeviceSettings.bootAllowed(context)) {
            return;
        }
        final PendingResult pr = goAsync();
        final Context appCtx = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    boolean ok = policy.run(ticket, () -> DeviceSettings.bootAllowed(appCtx),
                            () -> isNetworkReady(appCtx), Thread::sleep,
                            () -> DeviceSettings.restoreWirelessSetting(appCtx));
                    Log.i(TAG, "Boot preference applied: " + ok);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                } catch (RuntimeException t) {
                    Log.w(TAG, "BootAdbReceiver error", t);
                } finally {
                    pr.finish();
                }
            }
        }, "tclkey-boot-adb").start();
    }

    private static boolean isNetworkReady(Context ctx) {
        try {
            ConnectivityManager cm = (ConnectivityManager) ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            Network active = cm.getActiveNetwork();
            if (active == null) return false;
            NetworkCapabilities caps = cm.getNetworkCapabilities(active);
            if (caps == null) return false;
            return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET);
        } catch (Exception e) {
            return false;
        }
    }
}
