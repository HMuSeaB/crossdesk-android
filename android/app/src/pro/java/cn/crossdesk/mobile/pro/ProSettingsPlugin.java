package cn.crossdesk.mobile.pro;

import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import cn.crossdesk.mobile.ProBridge;

/** Renders the dedicated categorized Pro plugin settings page with top tabs. */
public final class ProSettingsPlugin {
    private static int lastTab = 0;

    private ProSettingsPlugin() {}

    public static void renderPage(Context context, LinearLayout content) {
        ProPluginRegistry registry = new ProPluginRegistry(context);
        String[] tabs = new String[] {
                ProBridge.tr("界面与交互"),
                ProBridge.tr("鼠标与手势"),
                ProBridge.tr("文件与安全")
        };

        LinearLayout tabWrap = ProBridge.card(context, 12);
        int pad = ProBridge.dp(context, 8);
        tabWrap.setPadding(pad, pad, pad, pad);
        content.addView(tabWrap, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(-1, -2);
        bodyLp.topMargin = ProBridge.dp(context, 14);
        content.addView(body, bodyLp);

        Runnable renderBody = () -> {
            body.removeAllViews();
            LinearLayout card = ProBridge.card(context, 12);
            body.addView(card, new LinearLayout.LayoutParams(-1, -2));
            if (lastTab == 0) {
                addItem(context, card, registry, ProPluginRegistry.STATS_HUD,
                        ProBridge.tr("左上角状态数字"), ProBridge.tr("显示帧率、延迟与速率浮窗（点按切换模式）"), false);
                addItem(context, card, registry, ProPluginRegistry.SIDE_BAR,
                        ProBridge.tr("右侧边栏功能区"), ProBridge.tr("快捷访问麦克风、键盘、鼠标、文件与解锁"), true);
                addItem(context, card, registry, ProPluginRegistry.BACK_GESTURE,
                        ProBridge.tr("横屏侧滑退出确认"), ProBridge.tr("全屏远控时从左边缘右滑弹出退出确认"), true);
                addItem(context, card, registry, ProPluginRegistry.FORCE_LANDSCAPE,
                        ProBridge.tr("连接即强制横屏"), ProBridge.tr("手机连入远程桌面时强制保持横屏（忽略自动旋转）"), true);
            } else if (lastTab == 1) {
                addItem(context, card, registry, ProPluginRegistry.CLASSIC_MOUSE,
                        ProBridge.tr("经典拟物虚拟鼠标"), ProBridge.tr("屏幕触控模式下显示（左/右键、滚轮与可拖动底部）"), false);
                addItem(context, card, registry, ProPluginRegistry.THUMB_MOUSE,
                        ProBridge.tr("拇指分屏鼠标"), ProBridge.tr("鼠标指针模式下显示（左右拇指键球与边缘滚轮条）"), true);
                addItem(context, card, registry, ProPluginRegistry.LONG_PRESS_RIGHT_CLICK,
                        ProBridge.tr("单指长按右键"), ProBridge.tr("长按原地松手触发右键，长按后拖动自动转为左键拖拽"), true);
                addItem(context, card, registry, ProPluginRegistry.POINTER_ACCEL,
                        ProBridge.tr("自然指针加速"), ProBridge.tr("快速滑动指针时自动提高移动速度，慢速保持精确"), true);
                addItem(context, card, registry, ProPluginRegistry.SHOW_LOCAL_CURSOR,
                        ProBridge.tr("显示远程指针"), ProBridge.tr("在本地画面叠加显示电脑光标图标"), true);
                addItem(context, card, registry, ProPluginRegistry.SCROLL_INERTIA,
                        ProBridge.tr("双指惯性滚动"), ProBridge.tr("双指快速滑动松手后继续平滑滚动"), true);
            } else {
                addItem(context, card, registry, ProPluginRegistry.LEGACY_FILE_BROWSER,
                        ProBridge.tr("旧版文件浏览弹窗"), ProBridge.tr("使用带书签与快捷目录的弹窗浏览远端文件"), false);
                addItem(context, card, registry, ProPluginRegistry.BIOMETRIC_UNLOCK,
                        ProBridge.tr("本地生物识别锁"), ProBridge.tr("使用本机指纹/面容快速解锁已存电脑密码"), true);
            }
        };

        View seg = ProBridge.segmentedControl(context, tabs, lastTab, idx -> {
            lastTab = idx;
            renderBody.run();
        });
        tabWrap.addView(seg, new LinearLayout.LayoutParams(-1, ProBridge.dp(context, 38)));
        renderBody.run();
    }

    private static void addItem(Context context, LinearLayout section, ProPluginRegistry registry,
                                String key, String title, String subtitle, boolean divider) {
        if (divider) ProBridge.divider(context, section);
        ProBridge.addSettingToggle(context, section, title, subtitle, registry.isEnabled(key),
                checked -> registry.setEnabled(key, checked));
    }
}
