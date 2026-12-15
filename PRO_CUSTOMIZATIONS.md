# CrossDesk Pro 魔改配置与外置插件清单

本文档记录 `HMuSeaB/crossdesk-android` 相对上游 `kunkundi/crossdesk` 的所有定制功能、配置开关、外置插件架构及上游 Hook 位置，避免后续同步上游或跨版本升级时遗忘或重复造轮子。

---

## 一、外置插件化架构与上游同步隔离

为了在跟进上游更新（如 `v1.7.11` -> `v1.7.12`+）时不覆盖定制功能，所有新增 Pro 模块均放在独立源码目录中，仅通过极少行数的 Hook 接入上游代码：

- **外置插件目录**：`android/app/src/pro/java/cn/crossdesk/mobile/pro/`
- **Gradle 源码集配置**（`android/app/build.gradle`）：
  `sourceSets.main.java.srcDirs = ['src/main/java', 'src/pro/java']`
  `applicationId = 'cn.crossdesk.mobile.pro'`
- **唯一公开桥接类**（`android/app/src/main/java/cn/crossdesk/mobile/ProBridge.java`）：
  向 `cn.crossdesk.mobile.pro` 暴露 `L10n`、`MobileUi`、`SecretStore`、`RemoteNetworkStatistics` 及插件开关查询能力（`isPluginEnabled`）。
- **同步脚本保护**（`scripts/sync_upstream.py`）：
  - `map_upstream_path()` 显式忽略 `android/app/src/pro/` 与 `android/app/debug.keystore`，上游同步绝不覆盖外置插件目录。
  - `rewrite_content()` 自动保留 `sourceSets.main.java.srcDirs`、`cn.crossdesk.mobile.pro` 包名、`PRIVACY.md` 路径深度（`parents[2]`）、`xmake.lua` 相对路径与 `-Wl,--no-undefined` 链接校验。

---

## 二、Pro 扩展插件与开关清单

所有开关统一持久化在 `SharedPreferences("settings")`，键名为 `pro_plugin_<key>`，由 `ProPluginRegistry.java` 管理，并在设置页通过 `ProSettingsPlugin.appendSettingsSection(...)` 渲染开关卡片。

| 开关 Key (`ProPluginRegistry`) | 设置项名称 | 默认值 | 对应实现 | 核心功能与行为 |
| :--- | :--- | :---: | :--- | :--- |
| `stats_hud` | 左上角状态数字 | `true` | `ProStatsHudPlugin.java` | 左上角显示耗时、连接模式（P2P/中继）、FPS、带宽、RTT 延时、丢包率与分辨率；点按切换 3 种显示模式（精简/完整/隐藏），支持随黑边自动停靠 |
| `side_bar` | 右侧边栏功能区 | `true` | `ProSideBarPlugin.java` | 右侧可折叠竖向快捷栏（展开/收起、操作、键盘、鼠标、麦克风、文件、桌面、窗口、解锁）；开启时自动隐藏右上角重复的 CD 悬浮球 |
| `back_gesture` | 横屏侧滑退出确认 | `true` | `MainActivity.back()` + `SessionControls.dismissPanelOnBack()` | 全屏远控时返回手势/左边缘右滑：若面板或键盘打开则先关闭，无面板时弹出断开确认弹窗防误触退出 |
| `scroll_inertia` | 双指惯性滚动 | `true` | `ProScrollInertiaPlugin.java` | 双指快速滑动松手后继续平滑惯性滚动 |
| `classic_mouse` | 经典拟物虚拟鼠标 | `true` | `ProClassicMousePlugin.java` | 屏幕触控模式下的深黑风格经典虚拟鼠标（左/右键、可滑动滚轮条与上下微调箭头、可拖动底部手柄联动光标与边缘平移、`×` 收起为迷你悬浮球） |
| `thumb_mouse` | 拇指分屏鼠标 | `true` | `ProThumbSplitMousePlugin.java` | 鼠标指针模式下的双拇指左右键球与边缘滚轮条 |
| `long_press_right_click` | 单指长按右键 | `true` | `RemoteVideoView.java` (`longPressArmed`) | 单指触控模式下：长按到达阈值且震动反馈后，原地松手触发右键；若长按后继续拖动，则自动转为左键按住拖拽，松手释放左键 |
| `pointer_accel` | 自然指针加速 | `true` | `RemoteVideoView.java` (`moveRelative`) | 鼠标指针模式下快速滑动自动提高相对移动速度，慢速移动保持精确 |
| `show_local_cursor` | 显示远程指针 | `true` | `RemoteVideoView.java` (`Cursor`) | 在本地画面叠加渲染电脑端光标图标 |
| `legacy_file_browser` | 旧版文件浏览弹窗 | `true` | `ProFileBrowserPlugin.java` | 使用带书签与快捷目录（桌面/下载/文档等）的弹窗浏览远端文件 |
| `biometric_unlock` | 本地生物识别锁 | `true` | `ProBiometricUnlockPlugin.java` | 使用本机指纹/面容快速解锁已保存的电脑锁屏密码 |

> **双模式虚拟鼠标切换说明**：
> - **屏幕触控模式**（`!relative`）：当 `classic_mouse` 开启时显示深黑经典虚拟鼠标（否则回退上游 `VirtualMouseBar`）。
> - **鼠标指针模式**（`relative`）：当 `thumb_mouse` 开启时显示拇指分屏鼠标（否则回退上游 `VirtualMouseBar`）。

---

## 三、上游核心文件最小 Hook 与增强清单

同步上游发生三方合并冲突时，重点核对以下文件即可快速恢复全部定制体验：

1. **`MainActivity.java`**
   - `settings()` & `proSettingsPage()`：仅保留一行「Pro 扩展插件 -> 扩展功能与手势（分类管理）」入口，点击进入 `ProSettingsPlugin.renderPage(...)` 独立 3-Tab 分类页面（界面与交互 / 鼠标与手势 / 文件与安全）。
   - `back()`：接入 `BACK_GESTURE` 横屏侧滑退出确认与 `dismissPanelOnBack()`。
   - `sessionScreen()` / `toggleFillScreen()` / `isFillScreen()`：提供画面「铺满全屏 / 适应屏幕」状态与回调。
   - `ensureSignaling()` / `ProBridge` 生命周期：初始化插件与统计桥接。
   - **免开桌面直接浏览电脑文件**（`fileBrowserOnlyMode` + `proDirectFileBrowser`）：
     - 首页连接卡片按钮「直接浏览电脑文件（免开桌面）」与最近设备长按菜单项「直接浏览电脑文件」触发 `promptFileBrowser(id)`；
     - `connected()` 判断 `fileBrowserOnlyMode` 时跳过 `sessionScreen()`，直接调用 `openDirectProFileBrowser()` 弹出 `ProFileBrowserPlugin`；
     - `fileBrowserChanged()` / `filesChanged()` 转发给 `proDirectFileBrowser`，关闭弹窗 `onClosed()` 自动 `end("")` 断开。

2. **`SessionControls.java`**
   - 挂载 `proStatsHud`、`proSideBar`、`proClassicMouse`、`proThumbMouse`、`proFileBrowser`。
   - `positionMouse()`：按当前交互模式自动选择（鼠标指针模式 `relative && THUMB_MOUSE` 显示拇指分屏；屏幕触控模式 `!relative && CLASSIC_MOUSE` 显示深黑经典虚拟鼠标；否则回退 `VirtualMouseBar`），并在面板打开时保持 `proSideBar` 可见、隐藏冗余 CD 悬浮球；支持 `attachProClassicDrag(...)` 拖动并重新约束横竖屏边界。
   - `openMenu("controls")`：增加「屏幕触控 | 鼠标指针」双模式切换栏、「铺满全屏 / 适应屏幕」、「手势指南」弹窗及「浏览电脑文件」按钮，隐藏已收进侧边栏的重复瓷砖。
   - `cancelMouseInput()`：统一释放 `gameVideo`、`mouseBar`、`proThumbMouse`、`proClassicMouse`、`gamePad`。

3. **`RemoteVideoView.java`**
   - `proViewportGap` 回调：将画面上下/左右黑边间隙实时通知 `ProStatsHudPlugin` 与 `ProSideBarPlugin` 实现不挡画面的黑边停靠。
   - `proThumbMouseSink()` + `moveCursorAtViewCoords(...)` + `moveVirtualMouse(...)`：分别支持按键拖拽与底部拖动直接移动远程光标。
   - `scrollInertia`：接入 `ProScrollInertiaPlugin`。
   - 触控增强：接入 `LONG_PRESS_RIGHT_CLICK`、`POINTER_ACCEL`、`SHOW_LOCAL_CURSOR` 与 `fillScreen`。

4. **`RemoteKeyboard.java` & `RemoteShortcutPanel.java`**
   - `RemoteKeyboard.java` 显式恢复 3 页签切换栏：`手机输入法 | 电脑键盘 | 快捷键`（`proImeTab` / `proCompTab` / `proShortTab`）。
   - `RemoteShortcutPanel.java` 去掉每页 6 个的翻页限制，改为竖屏 4 列 / 横屏 5 列全量平铺滚动展示。

5. **`RemoteViewport.java`**
   - `fit(...)` 增加 `fillScreen` 模式（铺满屏幕裁剪 vs 适应屏幕留黑边）与 `panForVirtualMouse(...)`（虚拟鼠标推到边缘时反向平移桌面）。

6. **`android/native/xmake.lua`**
   - `add_mobile_direct_connection("../..")`
   - 显式引入 `../../apps/desktop/src/gui/runtime/cursor_image_decode.cpp` 等桌面端共享源码，并保留 `"-Wl,--no-undefined"` 在链接期暴露缺失符号。

---

## 四、已知待办与同步备忘

- **待评估补充**：原 `v1.7.8` 中的「三指呼出/收起键盘手势」（`dd8cce3`）尚未移植；如需恢复，可在 `RemoteVideoView.java` 多指手势分支中接入 `SessionControls.toggleKeyboard()`。
- **同步上游命令**：
  ```bash
  python scripts/sync_upstream.py --upstream-url https://github.com/kunkundi/crossdesk.git --tag <上游tag>
  ```
- **Windows 推送注意**：若直连 GitHub 出现 `Connection was reset`，可显式指定本地代理推送：
  ```bash
  git -c http.proxy=http://127.0.0.1:7890 -c https.proxy=http://127.0.0.1:7890 push origin main
  ```
