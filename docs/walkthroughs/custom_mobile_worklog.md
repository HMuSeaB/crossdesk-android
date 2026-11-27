# CrossDesk Android 客户端魔改工作日志

> **仓库地址**：`https://github.com/HMuSeaB/crossdesk-android`（独立精简版，基于 `kunkundi/crossdesk`）
> **工作分支**：`main`
> **包名 / 应用名**：`cn.crossdesk.mobile.pro` / `CrossDesk Pro`（可与官方版共存）
> **构建方式**：GitHub Actions 云端自动编译（`.github/workflows/build-android.yml`）并自动发布到 `latest` Release
> **兼容性**：仅修改 Android 客户端 Java/资源层，**100% 兼容电脑端官方 `v1.7.7` 服务端**

---

## 一、 已完成提交记录（Git Commits）

| 提交哈希 | 提交说明 | 主要改动 |
| :--- | :--- | :--- |
| `adc7d1b` | `feat: initialize standalone CrossDesk Pro Android repository` | 剥离桌面/iOS/CLI/Docker 杂项建独立干净仓库；改独立包名 `cn.crossdesk.mobile.pro`；修复 `ThumbSplitMouseOverlay` 编译报错，云端首次绿标过包 |
| `7cc8dfa` | `feat(android): 1:1复刻UU实体虚拟大鼠标拖动光标联动、默认使用系统原生光标并自动发布GitHub Release` | 1:1 复刻 UU 冰白+天蓝实体虚拟大鼠标，拖动下半区带动光标直达四角；CI 自动发布 `latest` Release |
| `(最新)` | `fix(android): 恢复默认显示远程指针并接入cursor_state实时同步系统光标形态与自动避重影` | 解析桌面端下发的 `cursor_state`，实时绘制箭头/小手/输入条/缩放双向箭头等系统形态，并在视频自带光标时自动避重影 |
| `8a19aea` | `feat(android): 添加夜间深色主题、侧边快捷栏、实时状态浮层及指纹解锁` | 深色主题、右侧常驻快捷栏、左上角性能浮层、Keystore+指纹解锁 |
| `05af513` | `fix(android): 移除原生 BiometricPrompt 不存在的常量引用` | 修复原生 SDK 编译报错，Cloud CI 一次通过 |
| `2fbe761` | `feat(android): 复刻 UU 远程三模式键盘（输入法/快捷键/两页电脑键盘及组合键模式）` | 1:1 复刻三段式顶部标签栏、5 列快捷键网格、两页电脑键盘 |
| `d4f47ea` | `feat(android): 添加剪贴板无感双向自动同步、断线自动重连及一键锁屏` | 切回前台自动同步剪贴板、断网指数退避重连 3 次、菜单新增一键锁屏 |
| `5a4ddca` | `feat(android): 固定调试签名与自增版本号，新增可折叠迷你鼠标、触控/指针双模与仅观看模式` | 缓存固定 debug.keystore + 自增 versionCode；悬浮鼠标支持收起成 40dp 小圆球；新增屏幕触控/鼠标指针双模与仅观看防误触 |
| `e982a20` | `fix(android): 改用高亮双模切换按钮、界面显示构建号并区分 APK 产物文件名` | 控制栏显示构建号，双模切换改蓝白高亮按钮，APK 文件名带 `-b<versionCode>` |
| `5ee09a5` | `fix(android): 修复屏幕触控滑动误选文字并支持拖动虚拟鼠标同步定位指针` | 屏幕触控单指滑动改滚轮翻页（双击拖动才拖拽）、拖动虚拟鼠标顶部同步移动远端光标 |
| `488a01c` | `feat(android): 重构手势状态机(长按拖拽/松手右键/双指右键)并新增设置页加密配置导入导出` | 长按微震后拖动左键拖拽/原地松手右键、双指轻点瞬发右键、绝对模式保留滚轮翻页；新增 `ConfigBackupManager.java` 口令加密备份/恢复 |
| `a500a53` | `feat(android): 虚拟鼠标三态化(新增UU风格极简双拇指左右键球与贴边滚轮)并支持左键按住拖屏` | 新增 `ThumbSplitMouseOverlay.java`，虚拟鼠标支持「展开面板 / 双拇指极简 / 迷你球」三态，放行左键圆球按住时另一指划屏拖选 |
| `4b6d116` | `feat(android): 新增黑边零遮挡排布、监控时长、惯性滚动与自然指针加速，并修复CI apt源403` | 黑边充足时自动将带 `HH:MM:SS` 时长的监控与侧边栏停靠左右黑边；新增 `ScrollInertiaHelper.java` 惯性滚动与「自然指针加速」开关；修复 CI apt 源 403 |

---

## 二、 改动文件清单与模块说明（便于后续二次修改）

### 1. 纯黑夜间深色主题
* [styles.xml](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/res/values/styles.xml)
  * 切换为 `Theme.Material.NoActionBar`，背景设为 `#0D0D0F`，状态栏文字保持浅色。
* [MobileUi.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/MobileUi.java)
  * 全局色板替换为暗黑体系：`BACKGROUND = 0xFF0D0D0F`、`SURFACE = 0xFF1A1A1E`、`SURFACE_ELEVATED = 0xFF26262C`、`INK = 0xFFF5F5F7`、`SECONDARY = 0xFF98989F`、`LINE = 0xFF2C2C32`。
  * 新增自绘矢量图标：`windows`（展示所有窗口）、`chevron_right` / `chevron_left`（侧边栏折叠箭头）。
* [SegmentedControl.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/SegmentedControl.java)
  * 分段选择器底色与高亮滑块切换为 `SURFACE` / `SURFACE_ELEVATED`。
* [MainActivity.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/MainActivity.java#L168-L183)
  * `applySystemBars()` 统一保持浅色系统状态栏/导航栏图标，避免深色背景黑字看不清。

### 2. 右侧常驻快捷栏 & 左上角实时监控浮层
* [SessionControls.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/SessionControls.java)
  * **左侧监控浮层 (`statsHud`)**：复用 `RemoteNetworkStatistics.Snapshot`，显示 `P2P直连/TURN中继`、`FPS`、`码率`、`延时`、`丢包`、`分辨率`；点击可在「完整 / 精简 / 隐藏」三态间切换。
  * **右侧快捷栏 (`sideBar`)**：顶部箭头可一键折叠，内置 5 个按钮：
    * `操作`：打开控制菜单（**长按**切换相对/绝对鼠标）；
    * `键盘`：呼出/收起三模式键盘；
    * `桌面`：一键 `Win + D`；
    * `窗口`：一键 `Win + Tab`；
    * `解锁`：点击触发指纹解锁（**长按**设置或清除保存的锁屏密码）。

### 3. 手机指纹一键解锁电脑锁屏
* [AndroidManifest.xml](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/AndroidManifest.xml#L9)
  * 新增 `<uses-permission android:name="android.permission.USE_BIOMETRIC" />`。
* [BiometricUnlockManager.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/BiometricUnlockManager.java) *(新增)*
  * 复用 `SecretStore`（AndroidKeyStore AES-GCM）以 `"win_lock_<设备ID>"` 为键加密存储对应电脑的 Windows 锁屏密码。
  * 调用系统原生 `android.hardware.biometrics.BiometricPrompt`（无需 AndroidX 外部依赖）弹出指纹验证。
* [MainActivity.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/MainActivity.java#L708-L734)
  * 验证通过后执行 `sendUnlockSequence()`：发送空格键（唤醒息屏）→ 延时 450ms → 通过 `session.textEdit()` / ASCII 按键注入密码 → 延时 120ms → 发送回车登录。

### 4. 三模式键盘（输入法 / 快捷键 / 电脑键盘）
* [RemoteKeyboard.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteKeyboard.java)
  * 顶部三段式标签栏：`输入法` | `快捷键` | `电脑键盘` + 右侧圆形关闭按钮 `×`。
  * `电脑键盘` 模式：顶部常驻 **`[ ] 组合键模式` 复选框**（勾选后可连续组合按键，不勾选则单次自动释放）+ `Ctrl / Shift / Alt / Win`；下方两页 10 列键盘（主字母数字页 + 符号/`F1~F12`/`PrtScr`/`ScrLK`/`Pause`/方向键页），底部横条指示器可点击翻页。
* [RemoteShortcutPanel.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteShortcutPanel.java) & [RemoteShortcuts.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteShortcuts.java)
  * 改为 5 列（横屏）/ 3 列（竖屏）暗黑卡片网格，首格为「编辑」入口；补充 `Win+E 文件资源`、`Win+Shift+S 截图`、`Win+V 剪贴板历史`、`Win+L 锁定屏幕`、`Win 开始`、`Caps Lock`、`Win+Tab 切换窗口` 等常用快捷键。

---

## 三、 后续可扩展功能记录（待办清单）

1. **剪贴板自动静默同步**
   * **现状**：CrossDesk 目前已在 [MainActivity.java](file:///D:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/MainActivity.java#L781) 实现了双向剪贴板通道，但采用「菜单 → 剪贴板」弹窗手动确认模式。
   * **后续改法**：在 `MainActivity.onWindowFocusChanged(true)` 时自动读取手机剪贴板变化并调用 `session.setClipboard(...)` 发送给电脑；收到电脑端新剪贴板回调时自动写入手机 `ClipboardManager`，即可实现与 UU 远程一致的无感自动同步。
2. **公网 P2P 打洞 + 阿里云中继兜底**
   * **做法**：出门脱离宿舍 Wi-Fi 后，在阿里云轻量服务器部署 CrossDesk 服务端信令与 TURN 中继，并在手机/电脑端设置里填入自建服务器地址即可。
3. **日常发包命令备忘**
   ```powershell
   git add -A && git commit -m "你的修改说明" && git push mine HEAD:custom-mobile
   gh workflow run build-android.yml -R HMuSeaB/crossdesk --ref custom-mobile
   ```
