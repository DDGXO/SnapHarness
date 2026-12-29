package com.dgxohq.snapharness;

import android.content.Context;
import android.content.SharedPreferences;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.Enumeration;

/**
 * Pilihan transport daemon: ADB (127.0.0.1, diteruskan adb forward)
 * atau Tailscale (alamat CGNAT 100.64.0.0/10 milik HP ini).
 * Default ADB seperti perilaku lama. Alamat Tailscale dideteksi dari
 * interface HP, tidak pernah di-hardcode.
 */
public final class TransportSetting {
    public static final String MODE_ADB = "adb";
    public static final String MODE_TAILSCALE = "tailscale";

    private static final String PREFS = "snapharness_transport";
    private static final String KEY_MODE = "mode";

    private TransportSetting() {
    }

    public static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String mode(Context context) {
        String value = prefs(context).getString(KEY_MODE, MODE_ADB);
        return MODE_TAILSCALE.equals(value) ? MODE_TAILSCALE : MODE_ADB;
    }

    public static boolean isTailscale(Context context) {
        return MODE_TAILSCALE.equals(mode(context));
    }

    public static void setMode(Context context, String mode) {
        prefs(context).edit()
                .putString(KEY_MODE,
                        MODE_TAILSCALE.equals(mode) ? MODE_TAILSCALE : MODE_ADB)
                .apply();
    }

    /**
     * Alamat IPv4 Tailscale HP ini (100.64.0.0/10) dari interface yang
     * sedang up, atau null kalau Tailscale tidak terhubung.
     */
    public static InetAddress tailscaleAddress() {
        try {
            Enumeration<NetworkInterface> interfaces =
                    NetworkInterface.getNetworkInterfaces();
            while (interfaces.hasMoreElements()) {
                NetworkInterface iface = interfaces.nextElement();
                if (!iface.isUp() || iface.isLoopback()) {
                    continue;
                }
                Enumeration<InetAddress> addresses = iface.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress address = addresses.nextElement();
                    if (address instanceof Inet4Address
                            && isCgnat(address.getAddress())) {
                        return address;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    /** 100.64.0.0/10: oktet pertama 100, oktet kedua 64..127. */
    static boolean isCgnat(byte[] octets) {
        return octets.length == 4
                && (octets[0] & 0xFF) == 100
                && (octets[1] & 0xC0) == 64;
    }
}
