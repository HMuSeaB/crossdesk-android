package cn.crossdesk.mobile.pro;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.widget.LinearLayout;
import android.widget.TextView;
import cn.crossdesk.mobile.ProBridge;
import java.util.function.BooleanSupplier;

/** Builds Pro controls panel widgets (touch/pointer switcher, fill screen, gesture guide). */
public final class ProControlsEnhancer {
    private ProControlsEnhancer() {}

    public static void appendControlsFooter(
            Context context,
            LinearLayout body,
            boolean relative,
            boolean fillScreen,
            Runnable onToggleMouseMode,
            BooleanSupplier onToggleFillScreen,
            Runnable onBeforeOpenGuide) {
        boolean dark = ProBridge.isDark(context);
        int ink = ProBridge.colorInk(context);
        int blue = ProBridge.colorBlue(context);
        int surface = dark ? ProBridge.colorControl(context) : 0xFFF0F0F2;

        LinearLayout modeBar = new LinearLayout(context);
        modeBar.setOrientation(LinearLayout.HORIZONTAL);
        modeBar.setBackground(ProBridge.background(context, surface, 10));
        int p3 = ProBridge.dp(context, 3);
        modeBar.setPadding(p3, p3, p3, p3);

        TextView touchBtn = ProBridge.actionText(context, ProBridge.tr("屏幕触控"), !relative ? Color.WHITE : ink,
                () -> { if (relative) onToggleMouseMode.run(); });
        touchBtn.setTextSize(13);
        touchBtn.setMinHeight(ProBridge.dp(context, 34));
        if (!relative) touchBtn.setBackground(ProBridge.background(context, blue, 8));

        TextView cursorBtn = ProBridge.actionText(context, ProBridge.tr("鼠标指针"), relative ? Color.WHITE : ink,
                () -> { if (!relative) onToggleMouseMode.run(); });
        cursorBtn.setTextSize(13);
        cursorBtn.setMinHeight(ProBridge.dp(context, 34));
        if (relative) cursorBtn.setBackground(ProBridge.background(context, blue, 8));

        modeBar.addView(touchBtn, new LinearLayout.LayoutParams(0, ProBridge.dp(context, 34), 1));
        modeBar.addView(cursorBtn, new LinearLayout.LayoutParams(0, ProBridge.dp(context, 34), 1));
        LinearLayout.LayoutParams modeLp = new LinearLayout.LayoutParams(-1, -2);
        modeLp.topMargin = ProBridge.dp(context, 7);
        body.addView(modeBar, modeLp);

        LinearLayout quickRow = new LinearLayout(context);
        quickRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView fillBtn = ProBridge.actionText(context,
                ProBridge.tr(fillScreen ? "适应屏幕" : "铺满全屏"), ink, null);
        fillBtn.setTextSize(12);
        fillBtn.setMinHeight(ProBridge.dp(context, 34));
        fillBtn.setBackground(ProBridge.background(context, surface, 8));
        fillBtn.setOnClickListener(v -> {
            boolean next = onToggleFillScreen.getAsBoolean();
            fillBtn.setText(ProBridge.tr(next ? "适应屏幕" : "铺满全屏"));
        });
        quickRow.addView(fillBtn, new LinearLayout.LayoutParams(0, ProBridge.dp(context, 34), 1));

        TextView guideBtn = ProBridge.actionText(context, ProBridge.tr("手势指南"), ink, () -> {
            if (onBeforeOpenGuide != null) onBeforeOpenGuide.run();
            showGestureGuide(context);
        });
        guideBtn.setTextSize(12);
        guideBtn.setMinHeight(ProBridge.dp(context, 34));
        guideBtn.setBackground(ProBridge.background(context, surface, 8));
        LinearLayout.LayoutParams gLp = new LinearLayout.LayoutParams(0, ProBridge.dp(context, 34), 1);
        gLp.setMarginStart(ProBridge.dp(context, 6));
        quickRow.addView(guideBtn, gLp);

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(-1, -2);
        rowLp.topMargin = ProBridge.dp(context, 7);
        body.addView(quickRow, rowLp);
    }

    public static void showGestureGuide(Context context) {
        String guide = ProBridge.tr(
                "• 单指轻触：鼠标左键点击\n"
                + "• 单指滑动：触控模式下滚动或拖拽，指针模式下移动光标\n"
                + "• 单指长按后拖动：左键拖拽选中/移动窗口\n"
                + "• 双指轻触：鼠标右键点击\n"
                + "• 双指上下滑动：平滑滚轮滚动（支持惯性）\n"
                + "• 双指捏合：缩放远程画面\n"
                + "• 放大后三指滑动：平移画面\n"
                + "• 横屏左侧边缘向右滑：确认退出远程控制"
        );
        new AlertDialog.Builder(context)
                .setTitle(ProBridge.tr("手势指南"))
                .setMessage(guide)
                .setPositiveButton(ProBridge.tr("知道了"), null)
                .show();
    }
}
