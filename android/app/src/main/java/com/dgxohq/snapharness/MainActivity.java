package com.dgxohq.snapharness;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Layar status dan setting transport. Pilihan ADB/Tailscale tersimpan
 * persisten dan langsung diterapkan daemon tanpa install ulang.
 * Pengaktifan service dan pemberian izin background tetap keputusan
 * manusia, per kelompok, tidak diminta sekaligus saat aplikasi dibuka.
 */
public final class MainActivity extends Activity {
    private TextView transportStatus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            showTransportStatus();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, padding, padding, padding);

        TextView status = new TextView(this);
        status.setText("SnapHarness\n\n"
                + "Aktifkan layanan aksesibilitas SnapHarness, "
                + "lalu daemon mendengarkan sesuai transport di bawah.\n\n"
                + "Izin background di bawah ini per kelompok. "
                + "Perintah yang izinnya mati berhenti dengan error, "
                + "tidak membuka aplikasi di layarmu.");
        layout.addView(status);

        TextView transportLabel = new TextView(this);
        transportLabel.setText("\nTransport daemon:");
        layout.addView(transportLabel);

        RadioGroup transport = new RadioGroup(this);
        RadioButton adb = new RadioButton(this);
        adb.setId(1);
        adb.setText("ADB (127.0.0.1:" + DaemonServer.PORT
                + ", diteruskan adb forward)");
        RadioButton tailscale = new RadioButton(this);
        tailscale.setId(2);
        tailscale.setText("Tailscale (alamat Tailscale HP ini:"
                + DaemonServer.PORT + ")");
        transport.addView(adb);
        transport.addView(tailscale);
        transport.check(TransportSetting.isTailscale(this) ? 2 : 1);
        transport.setOnCheckedChangeListener((group, checkedId) -> {
            TransportSetting.setMode(this, checkedId == 2
                    ? TransportSetting.MODE_TAILSCALE
                    : TransportSetting.MODE_ADB);
            showTransportStatus();
        });
        layout.addView(transport);

        transportStatus = new TextView(this);
        layout.addView(transportStatus);
        showTransportStatus();

        addButton(layout, "Buka pengaturan aksesibilitas", view ->
                startActivity(new Intent(
                        Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        addButton(layout, "Izin kalender dan kontak", view ->
                requestPermissions(new String[]{
                        Manifest.permission.READ_CALENDAR,
                        Manifest.permission.WRITE_CALENDAR,
                        Manifest.permission.READ_CONTACTS,
                        Manifest.permission.WRITE_CONTACTS}, 1));
        addButton(layout, "Izin pesan SMS", view ->
                requestPermissions(new String[]{
                        Manifest.permission.READ_SMS,
                        Manifest.permission.SEND_SMS}, 2));
        addButton(layout, "Izin telepon dan catatan telepon", view ->
                requestPermissions(new String[]{
                        Manifest.permission.CALL_PHONE,
                        Manifest.permission.READ_CALL_LOG,
                        Manifest.permission.WRITE_CALL_LOG}, 3));
        addButton(layout, "Izin notifikasi timer", view ->
                requestPermissions(new String[]{
                        "android.permission.POST_NOTIFICATIONS"}, 4));
        addButton(layout, "Izin alarm tepat waktu", view ->
                startActivity(new Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)));
        addButton(layout, "Akses notifikasi", view ->
                startActivity(new Intent(
                        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(layout);
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.post(refresh);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(refresh);
        super.onPause();
    }

    private void showTransportStatus() {
        if (transportStatus == null) {
            return;
        }
        String mode = TransportSetting.isTailscale(this)
                ? "Tailscale" : "ADB";
        transportStatus.setText("Mode aktif: " + mode
                + "\nDaemon mendengar di: " + DaemonServer.activeBind()
                + "\n");
    }

    private void addButton(LinearLayout layout, String label,
                           android.view.View.OnClickListener listener) {
        Button button = new Button(this);
        button.setText(label);
        button.setOnClickListener(listener);
        layout.addView(button);
    }
}
