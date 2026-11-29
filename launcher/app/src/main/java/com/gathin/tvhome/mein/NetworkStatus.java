package com.gathin.tvhome.mein;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;

import com.gathin.tvhome.R;

/**
 * Text und Icon der Netzwerk-Pille, nach MainActivity#updateWifiLabel des Originals: alle Netze ansehen (bei einem
 * VPN ist das aktive Netz das VPN selbst), LAN vor WLAN, den WLAN-Namen nur, wenn Android ihn herausgibt
 * (dazu braucht die App die Standortberechtigung; ohne sie heißt es „WLAN verbunden“).
 */
final class NetworkStatus {
    final String label;
    final int icon;
    final boolean online;

    private NetworkStatus(String label, int icon, boolean online) {
        this.label = label;
        this.icon = icon;
        this.online = online;
    }

    static NetworkStatus read(Context ctx) {
        Context app = ctx.getApplicationContext();
        boolean online = false, validated = false, wifi = false, ethernet = false;
        try {
            ConnectivityManager cm = app.getSystemService(ConnectivityManager.class);
            for (Network net : cm != null ? cm.getAllNetworks() : new Network[0]) {
                NetworkCapabilities caps = cm.getNetworkCapabilities(net);
                if (caps == null || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue;
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) continue;
                online = true;
                if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) validated = true;
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) ethernet = true;
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true;
            }
        } catch (RuntimeException ignored) {
        }
        if (!online) return new NetworkStatus(ctx.getString(R.string.mein_offline), R.drawable.ic_wifi, false);
        if (ethernet) {
            return new NetworkStatus(ctx.getString(validated ? R.string.mein_lan : R.string.mein_no_internet),
                    R.drawable.ic_ethernet, true);
        }
        String text = ctx.getString(validated ? R.string.mein_wifi : R.string.mein_no_internet);
        if (wifi && validated) {
            try {
                WifiManager wm = app.getSystemService(WifiManager.class);
                WifiInfo info = wm != null ? wm.getConnectionInfo() : null;
                String ssid = info != null ? info.getSSID() : null;
                if (ssid != null) {
                    ssid = ssid.replace("\"", "").trim();
                    if (!ssid.isEmpty() && !ssid.contains("unknown") && !ssid.equals("0x")) text = ssid;
                }
            } catch (RuntimeException ignored) {
            }
        }
        return new NetworkStatus(text, R.drawable.ic_wifi, true);
    }
}
