# CrossDesk Pro 魔改配置与外置插件维护手册

> 当前同步基线：上游 `kunkundi/crossdesk` `v1.7.12`（`7c6cdb853e8e` / `minirtc` `ff248d3724b8`），已验证通过 CI 构建 `v1.7.12-b61-20261215`。

本文档记录 `HMuSeaB/crossdesk-android` 的外置插件架构、开关清单、上游最小 Hook 锚点、自动化守卫脚本与同步工作流，作为后续升级与维护的唯一参考源。

---

## 一、外置插件目录与同步隔离架构

所有定制 UI 与业务辅助类均收拢在独立源码目录 `android/app/src/pro/java/cn/crossdesk/mobile/pro/`，仅通过极简 Hook 与 `ProBridge` 接入上游：

- **Gradle 源码集配置**（`android/app/build.gradle`）：
  `sourceSets.main.java.srcDirs = ['src/main/java', 'src/pro/java']`
  `applicationId = 'cn.crossdesk.mobile.pro'`
- **唯一公开桥接类**（`android/app/src/main/java/cn/crossdesk/mobile/ProBridge.java`）：
  向 `cn.crossdesk.mobile.pro` 暴露 `L10n`、`MobileUi`、`SegmentedControl`、主题颜色、`RemoteNetworkStatistics` 与 `isPluginEnabled(...)`。
- **`src/pro/` 外置模块清单（11 个文件）**：
  - `ProPluginRegistry.java`：开关持久化（`SharedPreferences("settings")`，前缀 `pro_plugin_`）与平滑迁移。
  - `ProSettingsPlugin.java`：独立 3-Tab 分类设置页（`界面与交互 | 鼠标与手势 | 文件与安全`）。
  - `ProStatsHudPlugin.java`：左上角状态数字 HUD（3 模式切换 + 黑边自动停靠）。
  - `ProSideBarPlugin.java`：右侧可折叠功能区（操作、键盘、鼠标、麦克风、文件、桌面、窗口、解锁）。
  - `ProClassicMousePlugin.java`：触控模式下的深黑经典虚拟鼠标（左/右键、可滑动滚轮条、底部拖动联动光标与边缘平移、`×` 收起迷你球）。
  - `ProThumbSplitMousePlugin.java`：指针模式下的双拇指左右键球与边缘滚轮条。
  - `ProScrollInertiaPlugin.java`：双指与滚轮惯性滚动引擎。
  - `ProFileBrowserPlugin.java`：带书签与快捷目录的旧版远端文件浏览弹窗。
  - `ProDirectFileHelper.java`：免开桌面直接浏览电脑文件会话管理器（从 `MainActivity` 抽离）。
  - `ProControlsEnhancer.java`：操作面板「屏幕触控 | 鼠标指针」切换条、「铺满全屏 / 适应屏幕」与「手势指南」弹窗（从 `SessionControls` 抽离）。
  - `ProBiometricUnlockPlugin.java`：本机指纹/面容快速解锁已存电脑锁屏密码。

---

## 二、Pro 扩展开关清单

| 开关 Key (`ProPluginRegistry`) | 设置分类 | 设置项名称 | 默认值 | 核心行为 |
| :--- | :---: | :--- | :---: | :--- |
| `stats_hud` | 界面与交互 | 左上角状态数字 | `true` | 显示帧率、延迟、速率、模式与分辨率，点按切换模式 |
| `side_bar` | 界面与交互 | 右侧边栏功能区 | `true` | 右侧竖向快捷栏；开启时自动隐藏右上角重复 CD 悬浮球 |
| `back_gesture` | 界面与交互 | 横屏侧滑退出确认 | `true` | 无打开面板时左边缘右滑弹出断开确认防误触 |
| `force_landscape` | 界面与交互 | 连接即强制横屏 | `false` | 手机连入远程桌面时强制保持横屏（忽略自动旋转） |
| `classic_mouse` | 鼠标与手势 | 经典拟物虚拟鼠标 | `true` | **屏幕触控模式**下显示深黑经典鼠标；关闭回退原版 `VirtualMouseBar` |
| `thumb_mouse` | 鼠标与手势 | 拇指分屏鼠标 | `true` | **鼠标指针模式**下显示拇指分屏鼠标；关闭回退原版 `VirtualMouseBar` |
| `long_press_right_click` | 鼠标与手势 | 单指长按右键 | `true` | 长按原地松手触发右键；长按后拖动自动转为左键拖拽 |
| `pointer_accel` | 鼠标与手势 | 自然指针加速 | `true` | 快速滑动指针自动提高速度，慢速保持精确 |
| `show_local_cursor` | 鼠标与手势 | 显示远程指针 | `true` | 在本地画面叠加渲染电脑光标图标 |
| `scroll_inertia` | 鼠标与手势 | 双指惯性滚动 | `true` | 双指快速滑动松手后继续平滑滚动 |
| `legacy_file_browser` | 文件与安全 | 旧版文件浏览弹窗 | `true` | 使用带书签与快捷目录的弹窗浏览远端文件 |
| `biometric_unlock` | 文件与安全 | 本地生物识别锁 | `true` | 使用本机指纹/面容解锁已存 Windows 锁屏密码 |

---

## 三、上游核心文件最小 Hook 锚点（已纳入静态守卫）

1. **`MainActivity.java`**
   - `settings()` & `proSettingsPage()`：仅保留一行入口进入 `ProSettingsPlugin.renderPage(...)`。
   - `SessionControls.Actions`：委托 `isFillScreen()` / `toggleFillScreen()` 与 `BACK_GESTURE` 侧滑退出确认。
   - 首页/长按菜单：`promptFileBrowser(id)` 与 `openDirectProFileBrowser()` 委托 `ProDirectFileHelper`。
2. **`SessionControls.java`**
   - 挂载 `proStatsHud`、`proSideBar`、`proClassicMouse`、`proThumbMouse`、`proFileBrowser` 与 `dismissPanelOnBack()`。
   - `positionMouse()`：按 `relative` 状态自动切换经典鼠标 / 拇指分屏，支持 `attachProClassicDrag(...)` 与横竖屏边界约束。
   - `openMenu("controls")`：通过 `ProControlsEnhancer.appendControlsFooter(...)` 注入模式条、铺满全屏与手势指南。
3. **`RemoteVideoView.java`**
   - `proViewportGap`、`proThumbMouseSink()`、`moveCursorAtViewCoords(...)`、`moveVirtualMouse(...)`。
   - `LONG_PRESS_RIGHT_CLICK`、`POINTER_ACCEL`、`SHOW_LOCAL_CURSOR` 与 `ProScrollInertiaPlugin`。
4. **`RemoteKeyboard.java` & `RemoteShortcutPanel.java`**
   - `proImeTab | proCompTab | proShortTab` 三页签；快捷键网格竖屏 4 列 / 横屏 5 列全量滚动展示。
5. **`RemoteViewport.java`**
   - `fillScreen` 铺满全屏与 `panForVirtualMouse(...)` 边缘反向平移桌面。
6. **`android/native/xmake.lua`**
   - `add_mobile_direct_connection("../..")`、`cursor_image_decode.cpp` 等共享桌面源码引入、`-Wl,--no-undefined` 链接校验。

---

## 四、自动化同步、门禁与日常维护命令

1. **Hook 静态守卫（`scripts/verify_pro_hooks.py`）**：
   - 每次 `Build Android` 与 `Upstream Watch` 编译前自动检查 8 个核心文件的全部 Hook 锚点，防止解冲突误删。
   - 本地手动检查：
     ```bash
     python scripts/verify_pro_hooks.py
     ```
2. **上游同步脚本（`scripts/sync_upstream.py`）**：
   - 保护 `android/app/src/pro/` 与 `android/app/debug.keystore`，自动保留 `build.gradle`、`xmake.lua` 与 `PRIVACY.md` 适配规则。
   - 使用单次 `--depth=1` 打包拉取，避免 `--filter=blob:none` 逐文件下载超时：
     ```bash
     python scripts/sync_upstream.py --to-ref <上游tag> --upstream-url https://github.com/kunkundi/crossdesk.git
     ```
3. **自动同步工作流（`.github/workflows/upstream-watch.yml`）**：
   - 定时检查仅当上游变更命中 `apps/android/`、`libs/`、`deps/`、`PRIVACY.md`、`cursor_image_decode.cpp` 等路径时才发起同步 PR。
   - 自动运行 `verify_pro_hooks.py` 与 `:app:compileDebugJavaWithJavac` 预检并将结果评论到 PR；无冲突且门禁通过时自动合并到 `main` 并触发 `Build Android` 打包发布。
4. **已知待办**：
   - 原 `v1.7.8` 中的「三指呼出/收起键盘手势」（`dd8cce3`）如后续需要，可在 `RemoteVideoView.java` 多指手势分支中接入 `SessionControls.toggleKeyboard()`。

---

## 五、本地目录与维护路径索引

| 类别 | 本地路径 | 用途与说明 |
| :--- | :--- | :--- |
| **Android 魔改主仓库** | `D:\PortableTools\crossdesk-android` | 当前唯一主力开发/同步仓库（已对齐 `main`，关联远程 `HMuSeaB/crossdesk-android`） |
| **上游桌面端参考仓库** | `D:\PortableTools\crossdesk` | `kunkundi/crossdesk` 源码参考（用于核对桌面端/协议实现，约 29 MB） |
| **Antigravity 对话主记录** | `C:\Users\36230\.gemini\antigravity\conversations` | 全部历史会话记录（约 1.19 GB，请勿整目录删除） |
| **Antigravity 会话工件** | `C:\Users\36230\.gemini\antigravity\brain` | 各会话计划、截图、临时 `scratch/` 目录（约 407 MB；`b4eb7577...\scratch\` 临时仓库已清空） |
| **Antigravity 历史备份** | `C:\Users\36230\.gemini\antigravity\backups` | 工具或主题历史备份目录（约 165 MB，可按需定期清理） |
| **Antigravity 归档媒体** | `C:\Users\36230\.gemini\antigravity\_archived_media` | 已归档历史图片/媒体缓存（约 40.7 MB，可按需清理） |
| **Antigravity 主题补丁** | `C:\Users\36230\.gemini\antigravity\theme-patch` & `theme-patch-upstream` | 界面主题与汉化补丁目录（约 35.3 MB） |
