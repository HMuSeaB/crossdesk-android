package cn.crossdesk.mobile;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.net.ssl.HttpsURLConnection;

/** Main-thread local-app checks triggered by visits, session endings and manual requests. */
final class AppUpdateChecker {
    private static final String PRO_RELEASE_API = "https://api.github.com/repos/HMuSeaB/crossdesk-android/releases/latest";
    private static final Pattern TAG_PATTERN = Pattern.compile("^v?([0-9]+\\.[0-9]+\\.[0-9]+)(?:-b([0-9]+))?.*$");

    enum Status { IDLE, CHECKING, UP_TO_DATE, AVAILABLE, FAILED }
    private final String currentVersion;
    private final RemoteVersionCheck.Fetcher fetcher;
    private final BiFunction<String, byte[], String> compare;
    private final Runnable changed;
    private RemoteVersionCheck.Cancellation request;
    private boolean enabled;
    private long generation;
    Status status = Status.IDLE;
    String availableVersion = "";

    AppUpdateChecker(String currentVersion, long currentVersionCode, Runnable changed) {
        this(currentVersion, ProReleaseRequest::start,
                (version, data) -> compareProRelease(version, currentVersionCode, data), changed);
    }

    AppUpdateChecker(String currentVersion, Runnable changed) {
        this(currentVersion, 0L, changed);
    }

    AppUpdateChecker(String currentVersion, RemoteVersionCheck.Fetcher fetcher,
                     BiFunction<String, byte[], String> compare, Runnable changed) {
        this.currentVersion = currentVersion; this.fetcher = fetcher;
        this.compare = compare;
        this.changed = changed;
    }

    boolean updateAvailable() { return !availableVersion.isEmpty(); }

    void setEnabled(boolean value) {
        if (enabled == value) return;
        enabled = value;
        if (enabled) { checkNow(); return; }
        ++generation;
        if (request != null) request.cancel();
        request = null;
        if (status == Status.CHECKING) {
            status = updateAvailable() ? Status.AVAILABLE : Status.IDLE;
        }
        changed.run();
    }

    void checkNow() {
        if (!enabled || status == Status.CHECKING) return;
        status = Status.CHECKING;
        changed.run();
        long token = ++generation;
        request = fetcher.fetch(data -> {
            if (!enabled || token != generation) return;
            request = null;
            String result = data == null ? null : compare.apply(currentVersion, data);
            if (result == null) {
                status = Status.FAILED;
            } else {
                availableVersion = result;
                status = updateAvailable() ? Status.AVAILABLE : Status.UP_TO_DATE;
            }
            changed.run();
        });
    }

    static String compareProRelease(String currentVersion, long currentBuildCode, byte[] data) {
        try {
            JSONObject json = new JSONObject(new String(data, StandardCharsets.UTF_8));
            String tag = json.optString("tag_name", "").trim();
            if (tag.isEmpty() || "latest".equals(tag)) return "";
            Matcher matcher = TAG_PATTERN.matcher(tag);
            if (!matcher.matches()) return "";
            String remoteVer = matcher.group(1);
            String remoteBuildStr = matcher.group(2);
            long remoteBuild = remoteBuildStr == null ? 0L : Long.parseLong(remoteBuildStr);
            int cmp = compareSemVer(remoteVer, currentVersion);
            if (cmp > 0 || (cmp == 0 && currentBuildCode > 0 && remoteBuild > currentBuildCode)) {
                return tag.startsWith("v") ? tag.substring(1) : tag;
            }
            return "";
        } catch (Exception ignored) {
            return null;
        }
    }

    private static int compareSemVer(String a, String b) {
        String[] pa = (a == null ? "" : a).split("\\.");
        String[] pb = (b == null ? "" : b).split("\\.");
        int len = Math.max(pa.length, pb.length);
        for (int i = 0; i < len; i++) {
            int va = i < pa.length ? parseIntSafe(pa[i]) : 0;
            int vb = i < pb.length ? parseIntSafe(pb[i]) : 0;
            if (va != vb) return Integer.compare(va, vb);
        }
        return 0;
    }

    private static int parseIntSafe(String text) {
        try { return Integer.parseInt(text.replaceAll("[^0-9]", "")); }
        catch (Exception ignored) { return 0; }
    }

    private static final class ProReleaseRequest implements RemoteVersionCheck.Cancellation, Runnable {
        private static final int MAX_BYTES = 256 * 1024;
        private final Handler main = new Handler(Looper.getMainLooper());
        private final Consumer<byte[]> completion;
        private final Runnable timeout = () -> finish(null);
        private volatile boolean cancelled;
        private HttpsURLConnection connection;

        private ProReleaseRequest(Consumer<byte[]> completion) { this.completion = completion; }

        static RemoteVersionCheck.Cancellation start(Consumer<byte[]> completion) {
            ProReleaseRequest req = new ProReleaseRequest(completion);
            req.main.postDelayed(req.timeout, 15000);
            Thread worker = new Thread(req, "CrossDesk Pro update");
            worker.setDaemon(true);
            worker.start();
            return req;
        }

        @Override public void run() {
            byte[] result = null;
            HttpsURLConnection opened = null;
            try {
                opened = (HttpsURLConnection) new URL(PRO_RELEASE_API).openConnection();
                synchronized (this) {
                    if (cancelled) return;
                    connection = opened;
                }
                opened.setRequestProperty("Accept", "application/vnd.github+json");
                opened.setRequestProperty("User-Agent", "CrossDesk-Pro-Android");
                opened.setConnectTimeout(5000);
                opened.setReadTimeout(10000);
                opened.setUseCaches(false);
                if (opened.getResponseCode() == 200 && opened.getContentLengthLong() <= MAX_BYTES) {
                    try (InputStream input = opened.getInputStream();
                         ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                        byte[] buffer = new byte[4096];
                        int count;
                        while (!cancelled && (count = input.read(buffer)) != -1) {
                            if (output.size() + count > MAX_BYTES) return;
                            output.write(buffer, 0, count);
                        }
                        if (!cancelled) result = output.toByteArray();
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (opened != null) opened.disconnect();
                byte[] response = result;
                main.post(() -> finish(response));
            }
        }

        private void finish(byte[] response) {
            if (cancelled) return;
            cancel();
            completion.accept(response);
        }

        @Override public void cancel() {
            cancelled = true;
            main.removeCallbacks(timeout);
            HttpsURLConnection active;
            synchronized (this) { active = connection; connection = null; }
            if (active != null) active.disconnect();
        }
    }
}
