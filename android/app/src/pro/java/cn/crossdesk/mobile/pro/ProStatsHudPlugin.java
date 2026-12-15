package cn.crossdesk.mobile.pro;

import android.content.Context;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import cn.crossdesk.mobile.ProBridge;
import java.util.Locale;

/** Top-left compact network/session HUD plugin (tap to cycle modes). */
public final class ProStatsHudPlugin {
    private final Context context;
    private final TextView hud;
    private int mode = 2; // 0=off, 1=compact, 2=full
    private long connectedAtElapsedMs;
    private ProBridge.StatsSnapshot snapshot = new ProBridge.StatsSnapshot(0, Double.NaN, "--", "--", -1, Double.NaN);
    private boolean letterboxDocked;
    private int letterboxLeftPx;
    private boolean sessionReady;
    private boolean pictureInPicture;
    private final Runnable ticker = this::render;

    public ProStatsHudPlugin(Context context, FrameLayout parent) {
        this.context = context;
        hud = new TextView(context);
        hud.setTextSize(10);
        hud.setTextColor(0xFFE5E5EA);
        hud.setTypeface(Typeface.MONOSPACE);
        hud.setFontFeatureSettings("tnum");
        hud.setPadding(ProBridge.dp(context, 8), ProBridge.dp(context, 5), ProBridge.dp(context, 8), ProBridge.dp(context, 5));
        hud.setBackground(ProBridge.strokeBackground(context, 0xAA121216, 8, 0.5f, 0x33FFFFFF));
        hud.setClickable(true);
        hud.setOnClickListener(v -> {
            mode = (mode + 1) % 3;
            render();
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        lp.leftMargin = ProBridge.dp(context, 12);
        lp.topMargin = ProBridge.dp(context, 12);
        parent.addView(hud, lp);
        hud.setVisibility(View.GONE);
    }

    public void setConnectedTime(long elapsedMs) {
        if (elapsedMs > 0) connectedAtElapsedMs = elapsedMs;
        render();
    }

    public void setSessionReady(boolean ready) {
        this.sessionReady = ready;
        if (ready && connectedAtElapsedMs == 0) connectedAtElapsedMs = SystemClock.elapsedRealtime();
        render();
    }

    public void setPictureInPicture(boolean pip) {
        this.pictureInPicture = pip;
        render();
    }

    public void updateSnapshot(ProBridge.StatsSnapshot value) {
        if (value != null) this.snapshot = value;
        render();
    }

    public void onViewportGap(boolean docked, int leftGapPx) {
        if (docked == letterboxDocked && leftGapPx == letterboxLeftPx) return;
        boolean changed = docked != letterboxDocked;
        letterboxDocked = docked;
        letterboxLeftPx = leftGapPx;
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) hud.getLayoutParams();
        int targetLeft = docked ? ProBridge.dp(context, 6) : ProBridge.dp(context, 12);
        int targetTop = docked ? ProBridge.dp(context, 14) : ProBridge.dp(context, 12);
        if (lp.leftMargin != targetLeft || lp.topMargin != targetTop) {
            lp.leftMargin = targetLeft;
            lp.topMargin = targetTop;
            hud.setLayoutParams(lp);
        }
        if (docked) {
            if (changed) {
                hud.setBackground(null);
                hud.setPadding(ProBridge.dp(context, 2), ProBridge.dp(context, 2), ProBridge.dp(context, 2), ProBridge.dp(context, 2));
                hud.setTextSize(9.5f);
            }
            hud.setMaxWidth(Math.max(ProBridge.dp(context, 44), leftGapPx - ProBridge.dp(context, 8)));
        } else if (changed) {
            hud.setBackground(ProBridge.strokeBackground(context, 0xAA121216, 8, 0.5f, 0x33FFFFFF));
            hud.setPadding(ProBridge.dp(context, 8), ProBridge.dp(context, 5), ProBridge.dp(context, 8), ProBridge.dp(context, 5));
            hud.setTextSize(10f);
            hud.setMaxWidth(Integer.MAX_VALUE);
        }
        render();
    }

    public void showFull() {
        mode = 2;
        render();
    }

    public void render() {
        hud.removeCallbacks(ticker);
        boolean enabled = ProBridge.isPluginEnabled(context, ProPluginRegistry.STATS_HUD);
        boolean show = enabled && !pictureInPicture && sessionReady && mode > 0;
        hud.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show) return;

        long elapsedSec = connectedAtElapsedMs > 0 ? Math.max(0L, (SystemClock.elapsedRealtime() - connectedAtElapsedMs) / 1000L) : 0L;
        String duration = String.format(Locale.US, "%02d:%02d:%02d", elapsedSec / 3600, (elapsedSec % 3600) / 60, elapsedSec % 60);
        if (letterboxDocked) {
            if (mode == 1) {
                hud.setText(duration + "\n" + snapshot.fps + " fps\n" + ProBridge.formatLatency(snapshot.rtt));
            } else {
                String in = ProBridge.formatBitrate(snapshot.inboundBytes);
                String loss = ProBridge.formatLoss(snapshot.lossRate);
                hud.setText(duration + "\n" + snapshot.mode + "\n" + snapshot.fps + " fps\n" + in + "\n"
                        + ProBridge.formatLatency(snapshot.rtt) + "\n" + loss + " loss\n" + snapshot.resolution);
            }
        } else {
            if (mode == 1) {
                hud.setText(duration + " · " + snapshot.fps + " FPS · " + ProBridge.formatLatency(snapshot.rtt));
            } else {
                String in = ProBridge.formatBitrate(snapshot.inboundBytes);
                String loss = ProBridge.formatLoss(snapshot.lossRate);
                hud.setText(duration + "  " + snapshot.mode + "  " + snapshot.fps + " FPS  " + in + "\n"
                        + ProBridge.tr("延时 ") + ProBridge.formatLatency(snapshot.rtt)
                        + "  " + ProBridge.tr("丢包 ") + loss + "  " + snapshot.resolution);
            }
        }
        if (connectedAtElapsedMs > 0) hud.postDelayed(ticker, 1000);
    }
}
