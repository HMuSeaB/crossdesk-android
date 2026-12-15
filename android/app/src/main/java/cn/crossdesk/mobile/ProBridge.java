package cn.crossdesk.mobile;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import cn.crossdesk.mobile.pro.ProPluginRegistry;

/** Minimal package-private bridge exposing MobileUi/L10n/SecretStore to cn.crossdesk.mobile.pro. */
public final class ProBridge {
    public interface ViewportGapListener {
        void onGap(boolean docked, int leftGapPx, int rightGapPx);
    }
    public interface SessionHost {
        void openControlsMenu();
        void toggleKeyboard();
        void toggleVirtualMouse();
        void toggleThumbMouseEdit();
        void toggleMicrophone();
        void openFiles();
        void showDesktop();
        void showAllWindows();
        void triggerUnlock();
        void disconnect();
        boolean isMicrophoneSharing();
        boolean isMicrophonePending();
        boolean isViewOnly();
        void scrollWheel(int steps);
    }

    public static final class StatsSnapshot {
        public final int fps;
        public final double rtt;
        public final String mode;
        public final String resolution;
        public final double inboundBytes;
        public final double lossRate;

        public StatsSnapshot(int fps, double rtt, String mode, String resolution, double inboundBytes, double lossRate) {
            this.fps = fps;
            this.rtt = rtt;
            this.mode = mode;
            this.resolution = resolution;
            this.inboundBytes = inboundBytes;
            this.lossRate = lossRate;
        }
    }

    public static boolean isPluginEnabled(Context context, String key) {
        return new ProPluginRegistry(context).isEnabled(key);
    }

    public static String tr(String key) {
        return L10n.tr(key);
    }
    public static String format(String key, Object... args) {
        return L10n.format(key, args);
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable background(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static GradientDrawable strokeBackground(Context context, int color, float radiusDp, float strokeDp, int strokeColor) {
        GradientDrawable drawable = background(context, color, radiusDp);
        drawable.setStroke(Math.max(1, dp(context, strokeDp)), strokeColor);
        return drawable;
    }

    public static View icon(Context context, String name, int color) {
        return new MobileUi(context).icon(name, color);
    }

    public static TextView text(Context context, String label, int sizeSp, boolean bold) {
        TextView view = new TextView(context);
        view.setText(label);
        view.setTextSize(sizeSp);
        view.setTypeface(null, bold ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
        return view;
    }

    public static TextView actionText(Context context, String label, int color, Runnable click) {
        return new MobileUi(context).action(label, color, click);
    }

    public static View segmentedControl(Context context, String[] labels, int selected, java.util.function.IntConsumer onSelect) {
        return new SegmentedControl(new MobileUi(context), labels, selected, true, onSelect);
    }

    public static LinearLayout card(Context context, int radiusDp) {
        MobileUi ui = new MobileUi(context);
        LinearLayout card = ui.column();
        ui.card(card, radiusDp);
        return card;
    }

    public static boolean isDark(Context context) { return new MobileUi(context).dark; }
    public static int colorInk(Context context) { return new MobileUi(context).ink; }
    public static int colorBlue(Context context) { return new MobileUi(context).blue; }
    public static int colorControl(Context context) { return new MobileUi(context).control; }

    public static void divider(Context context, LinearLayout parent) {
        new MobileUi(context).divider(parent);
    }

    public static void addSettingToggle(Context context, LinearLayout section, String title, String subtitle,
                                        boolean checked, java.util.function.Consumer<Boolean> onChanged) {
        MobileUi ui = new MobileUi(context);
        LinearLayout row = ui.row();
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(context, 16), dp(context, 12), dp(context, 16), dp(context, 12));
        LinearLayout textCol = ui.column();
        TextView titleView = ui.text(title, 15, false);
        textCol.addView(titleView);
        if (subtitle != null && !subtitle.isEmpty()) {
            ui.gap(textCol, 2);
            TextView subView = ui.text(subtitle, 12, false);
            subView.setTextColor(ui.secondary);
            textCol.addView(subView);
        }
        row.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1));
        Switch toggle = new Switch(context);
        toggle.setChecked(checked);
        toggle.setOnCheckedChangeListener((btn, isChecked) -> onChanged.accept(isChecked));
        row.addView(toggle);
        section.addView(row);
    }

    public static String formatLatency(double rtt) {
        return RemoteNetworkStatistics.latency(rtt);
    }

    public static String formatBitrate(double bytesPerSec) {
        return RemoteNetworkStatistics.bitrate(bytesPerSec < 0 ? -1L : Math.round(bytesPerSec));
    }

    public static String formatLoss(double ratio) {
        return RemoteNetworkStatistics.loss(ratio);
    }

    public static StatsSnapshot toProStats(RemoteNetworkStatistics.Snapshot s) {
        if (s == null) return new StatsSnapshot(0, Double.NaN, "--", "--", -1, Double.NaN);
        RemoteNetworkStatistics.Traffic video = s.report == null ? null : s.report.traffic[0];
        return new StatsSnapshot(
                s.fps,
                s.rtt,
                s.mode(),
                s.resolution(),
                video == null ? -1 : video.inbound,
                video == null ? Double.NaN : video.loss
        );
    }

    public static String secretGet(Context context, String key) throws Exception {
        return new SecretStore(context).get(key);
    }

    public static void secretPut(Context context, String key, String value) throws Exception {
        new SecretStore(context).put(key, value);
    }

    public static void secretRemove(Context context, String key) {
        new SecretStore(context).remove(key);
    }
}
