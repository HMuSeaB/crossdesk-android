package cn.crossdesk.mobile.pro;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import cn.crossdesk.mobile.ProBridge;

/** Right-edge collapsible quick-action sidebar plugin. */
public final class ProSideBarPlugin {
    private final Context context;
    private final ProBridge.SessionHost host;
    private final LinearLayout bar, items, micBtn, unlockBtn;
    private final TextView collapseArrow;
    private boolean expanded = true;
    private boolean sessionReady, keyboardOpen, menuOpen, pictureInPicture;

    public ProSideBarPlugin(Context context, FrameLayout parent, ProBridge.SessionHost host) {
        this.context = context;
        this.host = host;

        bar = new LinearLayout(context);
        bar.setOrientation(LinearLayout.VERTICAL);
        bar.setGravity(Gravity.CENTER_HORIZONTAL);
        bar.setPadding(ProBridge.dp(context, 4), ProBridge.dp(context, 6), ProBridge.dp(context, 4), ProBridge.dp(context, 6));
        bar.setBackground(ProBridge.strokeBackground(context, 0xCC16161B, 14, 0.5f, 0x33FFFFFF));
        bar.setElevation(ProBridge.dp(context, 6));

        FrameLayout collapseBtn = new FrameLayout(context);
        collapseBtn.setClickable(true);
        collapseBtn.setFocusable(true);
        collapseArrow = ProBridge.text(context, "›", 16, true);
        collapseArrow.setTextColor(0xFFAEAEB2);
        collapseArrow.setGravity(Gravity.CENTER);
        collapseBtn.addView(collapseArrow, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        collapseBtn.setOnClickListener(v -> {
            expanded = !expanded;
            updateExpandState();
        });
        bar.addView(collapseBtn, new LinearLayout.LayoutParams(ProBridge.dp(context, 44), ProBridge.dp(context, 24)));

        items = new LinearLayout(context);
        items.setOrientation(LinearLayout.VERTICAL);
        items.setGravity(Gravity.CENTER_HORIZONTAL);

        addBtn("sliders", ProBridge.tr("操作"), host::openControlsMenu, null);
        addBtn("keyboard", ProBridge.tr("键盘"), host::toggleKeyboard, null);
        addBtn("mouse", ProBridge.tr("鼠标"), host::toggleVirtualMouse, host::toggleThumbMouseEdit);
        micBtn = addBtn("microphone", ProBridge.tr("麦克风"), host::toggleMicrophone, null);
        addBtn("folder", ProBridge.tr("文件"), host::openFiles, null);
        addBtn("display", ProBridge.tr("桌面"), host::showDesktop, null);
        unlockBtn = addBtn("unlock", ProBridge.tr("解锁"), host::triggerUnlock, null);

        bar.addView(items, new LinearLayout.LayoutParams(-2, -2));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL);
        lp.rightMargin = ProBridge.dp(context, 8);
        parent.addView(bar, lp);
        bar.setVisibility(View.GONE);
    }

    private LinearLayout addBtn(String iconName, String label, Runnable click, Runnable longClick) {
        LinearLayout btn = new LinearLayout(context);
        btn.setOrientation(LinearLayout.VERTICAL);
        btn.setGravity(Gravity.CENTER);
        btn.setPadding(ProBridge.dp(context, 4), ProBridge.dp(context, 4), ProBridge.dp(context, 4), ProBridge.dp(context, 4));
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setBackground(ProBridge.background(context, 0x00000000, 10));
        btn.addView(ProBridge.icon(context, iconName, Color.WHITE),
                new LinearLayout.LayoutParams(ProBridge.dp(context, 18), ProBridge.dp(context, 18)));
        TextView text = ProBridge.text(context, label, 9, false);
        text.setTextColor(0xFFE5E5EA);
        text.setGravity(Gravity.CENTER);
        text.setSingleLine();
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(-2, -2);
        tlp.topMargin = ProBridge.dp(context, 2);
        btn.addView(text, tlp);
        btn.setOnClickListener(v -> click.run());
        if (longClick != null) btn.setOnLongClickListener(v -> { longClick.run(); return true; });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ProBridge.dp(context, 44), -2);
        lp.topMargin = ProBridge.dp(context, 2);
        items.addView(btn, lp);
        return btn;
    }

    private void updateExpandState() {
        items.setVisibility(expanded ? View.VISIBLE : View.GONE);
        collapseArrow.setText(expanded ? "›" : "‹");
    }

    public void refreshMicState() {
        boolean sharing = host.isMicrophoneSharing();
        boolean pending = host.isMicrophonePending();
        int bg = sharing ? 0xFF0A84FF : (pending ? 0x550A84FF : 0x00000000);
        micBtn.setBackground(ProBridge.background(context, bg, 10));
    }

    public void setState(boolean ready, boolean keyboardOpen, boolean menuOpen, boolean pip) {
        this.sessionReady = ready;
        this.keyboardOpen = keyboardOpen;
        this.menuOpen = menuOpen;
        this.pictureInPicture = pip;
        refreshVisibility();
    }

    public void onViewportGap(boolean docked, int rightGapPx) {
        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) bar.getLayoutParams();
        int targetRight = docked ? Math.max(ProBridge.dp(context, 4), (rightGapPx - ProBridge.dp(context, 52)) / 2)
                : ProBridge.dp(context, 8);
        if (lp.rightMargin != targetRight) {
            lp.rightMargin = targetRight;
            bar.setLayoutParams(lp);
        }
        bar.setBackground(docked
                ? ProBridge.background(context, 0x66121216, 14)
                : ProBridge.strokeBackground(context, 0xCC16161B, 14, 0.5f, 0x33FFFFFF));
    }

    public void bringToFront() { bar.bringToFront(); }

    public void refreshVisibility() {
        boolean enabled = ProBridge.isPluginEnabled(context, ProPluginRegistry.SIDE_BAR);
        boolean show = enabled && sessionReady && !pictureInPicture && !keyboardOpen;
        bar.setVisibility(show ? View.VISIBLE : View.GONE);
        if (show) refreshMicState();
    }
}
