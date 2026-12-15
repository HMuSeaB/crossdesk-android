package cn.crossdesk.mobile.pro;

import android.content.Context;
import android.widget.LinearLayout;
import cn.crossdesk.mobile.ProBridge;

/** Renders the external Pro plugin toggle card inside the Settings page. */
public final class ProSettingsPlugin {
    private ProSettingsPlugin() {}

    public static void appendSettingsSection(Context context, LinearLayout section) {
        ProPluginRegistry registry = new ProPluginRegistry(context);
        addItem(context, section, registry, ProPluginRegistry.STATS_HUD,
                ProBridge.tr("左上角状态数字"), ProBridge.tr("显示帧率、延迟与速率浮窗（点按切换模式）"), false);
        addItem(context, section, registry, ProPluginRegistry.SIDE_BAR,
                ProBridge.tr("右侧边栏功能区"), ProBridge.tr("快捷访问麦克风、键盘、鼠标、文件与解锁"), true);
        addItem(context, section, registry, ProPluginRegistry.BACK_GESTURE,
                ProBridge.tr("横屏侧滑退出确认"), ProBridge.tr("全屏远控时从左边缘右滑弹出退出确认"), true);
        addItem(context, section, registry, ProPluginRegistry.SCROLL_INERTIA,
                ProBridge.tr("双指惯性滚动"), ProBridge.tr("双指快速滑动松手后继续平滑滚动"), true);
        addItem(context, section, registry, ProPluginRegistry.CLASSIC_MOUSE,
                ProBridge.tr("经典拟物虚拟鼠标"), ProBridge.tr("屏幕触控模式下显示（左/右键、滚轮与可拖动底部）"), true);
        addItem(context, section, registry, ProPluginRegistry.LONG_PRESS_RIGHT_CLICK,
                ProBridge.tr("单指长按右键"), ProBridge.tr("长按原地松手触发右键，长按后拖动自动转为左键拖拽"), true);
        addItem(context, section, registry, ProPluginRegistry.POINTER_ACCEL,
                ProBridge.tr("自然指针加速"), ProBridge.tr("快速滑动指针时自动提高移动速度，慢速保持精确"), true);
        addItem(context, section, registry, ProPluginRegistry.SHOW_LOCAL_CURSOR,
                ProBridge.tr("显示远程指针"), ProBridge.tr("叠加显示本地辅助光标（默认关闭，使用系统原生光标）"), true);
        addItem(context, section, registry, ProPluginRegistry.THUMB_MOUSE,
                ProBridge.tr("拇指分屏鼠标"), ProBridge.tr("鼠标指针模式下显示（左右拇指键球与边缘滚轮条）"), true);
        addItem(context, section, registry, ProPluginRegistry.LEGACY_FILE_BROWSER,
                ProBridge.tr("旧版文件浏览弹窗"), ProBridge.tr("使用带书签与快捷目录的弹窗浏览远端文件"), true);
        addItem(context, section, registry, ProPluginRegistry.BIOMETRIC_UNLOCK,
                ProBridge.tr("本地生物识别锁"), ProBridge.tr("使用本机指纹/面容快速解锁已存电脑密码"), true);
    }

    private static void addItem(Context context, LinearLayout section, ProPluginRegistry registry,
                                String key, String title, String subtitle, boolean divider) {
        if (divider) ProBridge.divider(context, section);
        ProBridge.addSettingToggle(context, section, title, subtitle, registry.isEnabled(key),
                checked -> registry.setEnabled(key, checked));
    }
}
