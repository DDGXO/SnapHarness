package com.dgxohq.snapharness;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;

import org.json.JSONObject;

import java.util.List;

/** Membuka aplikasi dan pencarian Play Store lewat intent. */
public final class AppLauncher {
    private final SnapshotService service;
    private final ActionRunner runner;
    private final ScreenState screen;
    private final ResponseFactory responses;

    public AppLauncher(SnapshotService service, ActionRunner runner,
                       ScreenState screen, ResponseFactory responses) {
        this.service = service;
        this.runner = runner;
        this.screen = screen;
        this.responses = responses;
    }

    public String packageFor(String target) {
        if ("whatsapp".equalsIgnoreCase(target)) {
            return "com.whatsapp";
        }
        if ("playstore".equalsIgnoreCase(target)
                || "play store".equalsIgnoreCase(target)) {
            return "com.android.vending";
        }
        switch (target.trim().toLowerCase()) {
            case "chrome":
            case "browser":
                return "com.android.chrome";
            case "settings":
            case "pengaturan":
                return "com.android.settings";
            case "gallery":
            case "galeri":
                return "com.gallery20";
            case "camera":
            case "kamera":
                return "com.transsion.camera";
            case "files":
            case "file":
                return "com.transsion.filemanagerx";
            case "contacts":
            case "kontak":
            case "dialer":
            case "telepon":
            case "phone":
                return "com.sh.smart.caller";
            case "messages":
            case "pesan":
                return "com.google.android.apps.messaging";
            default:
                return target;
        }
    }

    public boolean openApp(String pkg) {
        PackageManager pm = service.getPackageManager();
        Intent probe = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(pkg);
        List<ResolveInfo> activities = pm.queryIntentActivities(probe, 0);
        ResolveInfo chosen = null;
        for (ResolveInfo info : activities) {
            if (info.activityInfo != null
                    && pkg.equals(info.activityInfo.packageName)) {
                if (chosen == null
                        || info.activityInfo.name.endsWith(".Main")) {
                    chosen = info;
                }
                if (info.activityInfo.name.endsWith(".Main")) {
                    break;
                }
            }
        }
        Intent intent;
        if (chosen != null) {
            intent = new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(new ComponentName(
                            pkg, chosen.activityInfo.name));
        } else {
            intent = pm.getLaunchIntentForPackage(pkg);
            if (intent == null) {
                return false;
            }
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        service.startActivity(intent);
        return true;
    }

    public JSONObject afterOpenApp(Object id, JSONObject request, String pkg)
            throws Exception {
        String appLabel = "";
        try {
            PackageManager pm = service.getPackageManager();
            appLabel = pm.getApplicationLabel(
                    pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Exception ignored) {
        }
        JSONObject wait = request.optJSONObject("wait");
        long deadline = System.currentTimeMillis() + 8000;
        boolean resolverTapped = false;
        List<ElementData> last = screen.freshOrEmpty();
        while (true) {
            Thread.sleep(200);
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            String currentPackage = screen.packageOf(elements);
            if (!resolverTapped && "android".equals(currentPackage)
                    && !appLabel.isEmpty()) {
                for (ElementData element : elements) {
                    boolean sameApp = appLabel.equalsIgnoreCase(element.label())
                            || appLabel.equalsIgnoreCase(
                                    element.subtitle == null
                                            ? "" : element.subtitle.trim());
                    if (element.clickable && sameApp) {
                        // Resolver profil ganda: entri pertama profil utama.
                        resolverTapped = runner.tap(element);
                        break;
                    }
                }
                if (resolverTapped) {
                    continue;
                }
            }
            boolean arrived = pkg.equals(currentPackage) && !elements.isEmpty();
            if (arrived && (wait == null || screen.conditionMet(elements, wait))) {
                return responses.ok(id, elements, screen.capture(elements), request.optBoolean("redacted", false));
            }
            if (System.currentTimeMillis() >= deadline) {
                return responses.error(id, "timeout",
                        "aplikasi tidak tiba sebelum deadline",
                        last, screen.capture(last), request.optBoolean("redacted", false));
            }
        }
    }

    /**
     * Buka URL http/https lewat intent VIEW; ok hanya bila host
     * terbukti di snapshot atau package target tiba.
     */
    public JSONObject openUrl(Object id, JSONObject request, String url)
            throws Exception {
        String target = request.optString("target", "");
        String pkg = target.isEmpty() ? "" : packageFor(target);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (!pkg.isEmpty()) {
            intent.setPackage(pkg);
        }
        try {
            service.startActivity(intent);
        } catch (Exception error) {
            List<ElementData> elements = screen.freshOrEmpty();
            return responses.error(id, "action_failed",
                    "open_url gagal: " + error.getMessage(),
                    elements, screen.capture(elements),
                    request.optBoolean("redacted", false));
        }
        String host = Uri.parse(url).getHost();
        String wantedHost = host == null ? "" : host.toLowerCase();
        JSONObject wait = request.optJSONObject("wait");
        long deadline = System.currentTimeMillis() + 10000;
        List<ElementData> last = screen.freshOrEmpty();
        while (true) {
            Thread.sleep(250);
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            boolean hostSeen = false;
            for (ElementData element : elements) {
                if (ElementData.lower(element.label()).contains(wantedHost)
                        || ElementData.lower(element.subtitle).contains(wantedHost)) {
                    hostSeen = true;
                    break;
                }
            }
            boolean arrived = !elements.isEmpty()
                    && (hostSeen || (!pkg.isEmpty()
                    && pkg.equals(screen.packageOf(elements))));
            if (arrived && (wait == null || screen.conditionMet(elements, wait))) {
                return responses.ok(id, elements, screen.capture(elements),
                        request.optBoolean("redacted", false));
            }
            if (System.currentTimeMillis() >= deadline) {
                return responses.error(id, "timeout",
                        "URL tidak terbukti terbuka sebelum deadline",
                        last, screen.capture(last),
                        request.optBoolean("redacted", false));
            }
        }
    }

    /**
     * Pencarian Play Store lewat intent market://search; ok hanya
     * bila package vending, konteks hasil, dan query cocok.
     */
    public JSONObject openSearch(Object id, JSONObject request, String text)
            throws Exception {
        // market://search live tidak konsisten (kadang beranda);
        // URL https Play Store jalur utama, market jadi retry.
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://play.google.com/store/search?q="
                        + Uri.encode(text) + "&c=apps"))
                .setPackage("com.android.vending")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            service.startActivity(intent);
        } catch (Exception error) {
            List<ElementData> elements = screen.freshOrEmpty();
            return responses.error(id, "action_failed",
                    "open_search gagal: " + error.getMessage(),
                    elements, screen.capture(elements), request.optBoolean("redacted", false));
        }
        JSONObject wait = request.optJSONObject("wait");
        long deadline = System.currentTimeMillis() + 12000;
        long retryAt = System.currentTimeMillis() + 5000;
        boolean retried = false;
        List<ElementData> last = screen.freshOrEmpty();
        while (true) {
            Thread.sleep(200);
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            if (!retried && System.currentTimeMillis() >= retryAt
                    && !screen.playSearchArrived(elements, text)) {
                retried = true;
                try {
                    service.startActivity(new Intent(Intent.ACTION_VIEW,
                            Uri.parse("market://search?q=" + Uri.encode(text)))
                            .setPackage("com.android.vending")
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                } catch (Exception ignored) {
                }
            }
            if (screen.playSearchArrived(elements, text)
                    && (wait == null || screen.conditionMet(elements, wait))) {
                return responses.ok(id, elements, screen.capture(elements), request.optBoolean("redacted", false));
            }
            if (System.currentTimeMillis() >= deadline) {
                return responses.error(id, "timeout",
                        "hasil pencarian tidak tiba sebelum deadline",
                        last, screen.capture(last), request.optBoolean("redacted", false));
            }
        }
    }
}
