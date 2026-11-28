# CrossDesk 移动端体验升级实施计划（对标 UU 远程 & Snug）

> **代码基线**：`HMuSeaB/crossdesk` 分支 `custom-mobile`（基于 commit `488a01c` / b17+：已完成长按微震拖拽/松手右键、双指瞬发右键、绝对模式单指滚轮翻页，以及设置页口令加密配置导入/导出）  
> **目标场景**：`OPPO Find X8s+ (2760×1256 · 19.5:9)` → `Windows 11` 桌面  
> **对标参考**：网易 UU 远程三态交互 & 黑边排布 · macOS [`zephyr4123/snug`](https://github.com/zephyr4123/snug) · Windows 虚拟屏开源生态（`MttVDD` / `Apollo` / `SetDPI` / `Artemis`）  
> **关联调研**：[remote_ux_research.md](file:///d:/PortableTools/crossdesk/.antigravity_docs/guides/remote_ux_research.md)

---

## 整体演进路线图

```mermaid
flowchart LR
    P0["Phase 0 · Windows 11 零代码配置<br/>MttVDD 三档虚拟屏 + SetDPI 脚本"] --> P1["Phase 1 · Android 虚拟鼠标三态化<br/>极简双拇指左右键球 + 贴边滚轮胶囊<br/>放行左键按住时另一指滑屏移动"]
    P1 --> P2["Phase 2 · 黑边自适应 + 手感引擎<br/>RemoteViewport 黑边零遮挡排布<br/>惯性滚动 + 相对指针加速度"]
    P2 --> P3["Phase 3 · 端到端协议与桌面协同<br/>client_display_profile 自动建屏<br/>应用快捷启动台 + 单窗铺满"]
```

---

## 总进度任务看板

### Phase 0 · Windows 11 端零代码虚拟屏（当天生效）
- [ ] 安装 `VirtualDrivers/Virtual-Display-Driver (MttVDD)` 并写入三档分辨率（`2200×1000@120Hz`、`1920×1080@120Hz`、`1080×2376@60Hz`）
- [ ] 配置 `SetDPI` + `MultiMonitorTool` 一键切屏脚本（切换手机专享虚拟屏 / 恢复物理主屏）
- [ ] 在 CrossDesk 会话中验证「画面偏好：画质优先 + 60 fps + 隐私屏」联动

### Phase 1 · Android 端虚拟鼠标三态化（复刻 UU 极简双拇指态）
- [x] 在 `MainActivity` / `SessionControls` 新增三态枚举与持久化偏好 `virtualMouseMode`（`EXPANDED` / `THUMB_SPLIT` / `MINI`）
- [x] 在 `VirtualMouseBar` 优化展开态：扩大左右键区面积、解耦顶部拖柄与远端指针强制定位
- [x] 在 `SessionControls` 新增 `THUMB_SPLIT` 极简双拇指悬浮层（左下 `54dp` 左键圆球、右下 `54dp` 右键圆球、右侧 `32×128dp` 竖条滚轮胶囊、右上 `40dp` 迷你球）及自由拖动记忆坐标
- [x] 改造 `RemoteVideoView.suppressPointerGesture()` 与触摸派发：虚拟键按住时放行单指移动光标，打通「左手按住左键球 + 右手滑屏框选/拖窗」

### Phase 2 · 黑边零遮挡排布 + 惯性滚动 + 指针加速度
- [x] 在 `RemoteVideoView.applyViewport()` 回调视口矩形至 `SessionControls`，实现黑边充足态（`leftGap >= 56dp && rightGap >= 56dp && !isZoomed()`）下左右黑边零遮挡排布
- [x] 升级 `statsHud` 窄列等宽 HUD，接入会话连接时长 `HH:MM:SS`
- [x] 新增 `ScrollInertiaHelper.java`（基于 `Choreographer` 指数阻尼惯性滚动，按下立即刹停），并接入绝对模式单指滚动、相对模式双指滚动与虚拟滚轮胶囊
- [x] 在 `RemoteVideoView.moveRelative()` 增加相对指针速度加速度曲线，并在 `MainActivity.settings()` 新增「自然指针加速」开关

### Phase 3 · 端到端协议与 Windows 服务端联动（中长期）
- [ ] 协议扩展 `client_display_profile` 上报手机安全区尺寸、刷新率与建议 DPI
- [ ] Windows 服务端集成 IddCx 虚拟屏按需创建/断连销毁及 Per-Monitor DPI 自动设定
- [ ] 新增远端「应用快捷启动台（App 资源库）」与单窗自动最大化

---

## Phase 0：Windows 11 端零代码配置（Windows 版 Snug 体验）

无需等待客户端发版，先在 Windows 11 被控端用开源工具搭建专属手机虚拟屏，配合 CrossDesk 现有的「显示器切换」与 `RemoteResolutionStore` 记忆能力即可立刻改善字体过小和比例黑边问题。

### 1. `MttVDD` 三档分辨率配置（`C:\VirtualDisplayDriver\vdd_settings.xml`）

```xml
<!-- 档位 1：OPPO Find X8s+ 横屏铺满办公（19.5:9 近零黑边，建议 Windows 设 175%~200% DPI） -->
<resolution><width>2200</width><height>1000</height><refresh_rate>120</refresh_rate></resolution>
<!-- 档位 2：16:9 横屏黑边控屏模式（左右各留 ~88dp 黑边给监控/侧栏，建议 150% DPI） -->
<resolution><width>1920</width><height>1080</height><refresh_rate>120</refresh_rate></resolution>
<!-- 档位 3：单手竖屏阅读/终端模式（配合 CrossDesk 方案 B 单指滚轮翻页，建议 200%~225% DPI） -->
<resolution><width>1080</width><height>2376</height><refresh_rate>60</refresh_rate></resolution>
```

### 2. `SetDPI` + `MultiMonitorTool` 一键切换/还原脚本（`.bat` 示例）

- **切换到手机专享虚拟屏（`phone_mode.bat`）**：
  ```bat
  @echo off
  MultiMonitorTool.exe /Enable "\\.\DISPLAY2"
  MultiMonitorTool.exe /SetPrimary "\\.\DISPLAY2"
  MultiMonitorTool.exe /Disable "\\.\DISPLAY1"
  SetDPI.exe 175 1
  ```
- **断开后恢复电脑物理主屏（`desktop_mode.bat`）**：
  ```bat
  @echo off
  MultiMonitorTool.exe /Enable "\\.\DISPLAY1"
  MultiMonitorTool.exe /SetPrimary "\\.\DISPLAY1"
  MultiMonitorTool.exe /Disable "\\.\DISPLAY2"
  ```
- **配合 CrossDesk 隐私屏**：若不希望停用物理屏，可在 CrossDesk 连接后切到虚拟副屏，并开启控制菜单中的「隐私屏」（需被控端启用 CrossDesk 系统服务）或使用 `Win + P` 切至「仅第二屏幕」。

---

## Phase 1：Android 端虚拟鼠标三态化（复刻 UU 极简双拇指态）

### 1. 涉及文件与职责边界
- [VirtualMouseBar.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/VirtualMouseBar.java)：优化展开态布局与大小，提供三态切换回调。
- [SessionControls.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/SessionControls.java)：管理 `EXPANDED` / `THUMB_SPLIT` / `MINI` 三态切换、挂载极简双拇指独立浮层及坐标持久化。
- [RemoteVideoView.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteVideoView.java)：细化 `suppressPointerGesture()` 与 `touch()` 拦截规则，允许虚拟按键按下期间另一根手指在画面上移动指针。
- [RemoteMouseInput.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteMouseInput.java)：复核 `virtualButton()` 与 `move()` / `relativeMotion` 的协同，确保双指分工无键位冲突。
- [MainActivity.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/MainActivity.java)：读写 `virtualMouseMode` 与浮球位置偏好并同步给 `SessionControls`。

### 2. 详细改动规格

1. **三态枚举与持久化 (`virtualMouseMode`)**
   - 在 `SessionControls` 定义三态常量/枚举：
     - `EXPANDED`（展开大面板）
     - `THUMB_SPLIT`（极简双拇指悬浮态）
     - `MINI`（40dp 迷你鼠标圆球）
   - 在 `MainActivity` 通过 `SharedPreferences("settings")` 持久化 `virtualMouseMode`（默认保持现有行为或 `EXPANDED`），并新增 `Actions` 回调供 `SessionControls` 保存模式切换；侧边栏或控制菜单「虚拟鼠标」按钮支持循环切换或弹出三态选择。
2. **`THUMB_SPLIT` 极简双拇指独立悬浮层（复用同一个 `RemoteMouseInput`）**
   - 在 `SessionControls` 中与 `mouseBar` 互斥显示，包含 4 个独立可拖动的轻量浮件（支持记住拖动后的屏幕归一化坐标 `xFrac, yFrac`）：
     - **左下「左键圆球」**（`52×52 dp`，磨砂暗底 + 细描边 + 左键高亮图示）：按下触发 `mouseInput.virtualButton(true, true)` + 轻微触觉反馈，抬起触发 `virtualButton(true, false)`，支持同指直接拖拽。
     - **右下「右键圆球」**（`52×52 dp`）：对应 `mouseInput.virtualButton(false, true/false)`，轻触瞬发右键，按住拖动支持右键拖拽。
     - **右侧贴边竖条「滚轮胶囊」**（`28×128 dp`）：复用 `VirtualMouseBar.WheelKey` 的履带刻度渲染，上下滑动连续发送 `mouseInput.scroll(...)`。
     - **右上「迷你切换球」**（`40×40 dp`）：复用 `MiniMouseOrb` 外观，单击切换回 `EXPANDED` 或关闭虚拟鼠标。
3. **关键联动：放行虚拟键按住期间的单指光标移动（`RemoteVideoView.java`）**
   - **现状卡点**：当前 `RemoteVideoView.suppressPointerGesture()` 在 `mouseInput.hasVirtualButton()` 为 `true` 时返回 `true`，且 `onDown` / `onScroll` / `touch()` 在虚拟键按住时仍可能干扰手势或被拦截，无法流畅做到「左手按住左键圆球不放 + 右手直接在画面滑屏框选/拖窗口」。
   - **改法**：
     - 区分「点击/长按/双指右键拦截」与「光标移动放行」：当 `mouseInput.hasVirtualButton()` 为 `true` 时，**仅屏蔽** `onSingleTapUp`（左键点击）、`onLongPress`（长按右键/拖拽）与双指瞬发右键，**放行**单指 `ACTION_DOWN`（设置 `lastX`/`lastY` 起点）和 `onScroll` / `ACTION_MOVE` 调用 `point(e)`（相对模式走 `moveRelative()`，绝对模式更新绝对光标位置）。
     - 确保 `RemoteMouseInput.virtualButton(true, true)` 按下左键后，另一根手指在 `RemoteVideoView` 移动指针时只发移动帧（`flag=0`），不重复发 `gestureLeft(true/false)`，直到左键圆球抬起才发左键松开（`flag=2`）。
4. **展开态微调（`VirtualMouseBar.java`）**
   - 适当放宽面板尺寸（如 `164×74 dp`）增大左右键可点面积，顶部保留滚轮区与中间 `=` 拖动把手、右侧独立 `×` 收起按钮、左侧增加「切到双拇指极简态」图标按钮；
   - 解耦「拖动面板顶栏把手」与「`MainActivity.moveCursorTo()` 强行同步光标」的耦合（或提供清晰分离），避免用户只是想把挡住按钮的面板挪开时把远端光标也带偏。

### 3. Phase 1 验收清单
1. 可在 `展开大面板`、`极简双拇指态`、`40dp 迷你球` 三态间稳定切换，重连后恢复上次模式。
2. 极简态下左下左键球、右下右键球、右侧竖条滚轮均支持独立多指触控，拖动位置后可记住摆放坐标。
3. **核心验证**：相对模式下，左手拇指按住左下「左键圆球」不松，右手拇指在画面区域滑动，远端 Windows 能流畅完成框选文本或拖拽窗口，左手松开后立即结束拖拽。
4. 右下「右键圆球」单点即发远端右键菜单，右侧竖条滚轮连续滑动不卡顿。
5. 切换至「仅观看」或进入 PiP 画中画时，极简双拇指浮层与迷你球自动隐藏并释放所有按住的虚拟按键。
6. `git diff --check` 无异常，GitHub Actions `Build Android` 一次编译通过。

---

## Phase 2：黑边零遮挡排布 + 惯性滚动 + 相对指针加速度

### 1. 涉及文件与职责边界
- [RemoteViewport.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteViewport.java)：提供只读视口边界与安全区留白查询方法（如 `containerWidth()`、`containerHeight()`）。
- [RemoteVideoView.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteVideoView.java)：在 `applyViewport()` 中回调视口矩形；接入 `ScrollInertiaHelper` 与指针加速度曲线。
- [SessionControls.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/SessionControls.java)：实现黑边充足态与黑边不足态的 `statsHud` / `sideBar` 自适应停靠，补充会话连接时长显示。
- [VirtualMouseBar.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/VirtualMouseBar.java)：滚轮键与极简竖条滚轮共用 `ScrollInertiaHelper`。
- [NativeSession.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/NativeSession.java) & [MainActivity.java](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/MainActivity.java)：记录会话连通时间戳，在设置页增加「指针加速」开关。
- **新增**：`ScrollInertiaHelper.java`（基于 `VelocityTracker` 与 `Choreographer` 的通用滚动惯性引擎）。

### 2. 详细改动规格

1. **黑边零遮挡自适应布局（Letterbox-Aware Layout）**
   - 在 `RemoteVideoView.applyViewport()` 计算有效画面矩形 `left, top, right, bottom` 及容器宽高，通过接口通知 `SessionControls.onViewportRectChanged(...)`。
   - 定义黑边充足阈值 `MIN_LETTERBOX_DP = 56`：
     - 当 `leftGap >= 56dp && rightGap >= 56dp && !isZoomed()`（例如 Find X8s+ 横屏投 16:9 时左右各有 `~88dp`）：
       - `statsHud` 自动停靠左侧黑边（最大宽度 `leftGap - 4dp`，去厚重背景框，改用 UU 风格极简竖向窄列等宽数字 `tnum`），展示：`时长 MM:SS`、`P2P/TURN`、`FPS`、`码率`、`延时`、`丢包`、`分辨率`；
       - `sideBar` 自动停靠右侧黑边居中（宽度约束在 `rightGap - 4dp` 内），若开启 `THUMB_SPLIT` 极简态则错开纵向空间，确保 **16:9 主画面 0 像素遮挡**。
     - 当黑边不足（如 `2200×1000` 铺满、竖屏或双指放大后）：平滑回退为半透明悬浮胶囊。
2. **滚动惯性引擎（`ScrollInertiaHelper.java`）**
   - `onDown()` 时清空并重建 `VelocityTracker` 并立即 `stop()` 正在滑行的惯性动画（手指一碰屏幕即刹停）。
   - `onMove(event)` 喂入事件；`onUp()` 计算垂直速度 `vy`（px/s），若 `Math.abs(vy) > minFlingVelocity`（如 `300 * density`），通过 `Choreographer.postFrameCallback` 按指数阻尼模型 `v *= Math.exp(-dt / 0.25)` 衰减位移，持续累加到步长阈值并触发滚轮事件；视图销毁、断连或切入后台时自动停止。
   - 同时接入：① 绝对模式单指滑屏滚轮；② 相对模式双指上下滚动；③ 虚拟滚轮胶囊（含展开态滚轮与极简态竖条滚轮）。
3. **相对光标速度加速度曲线（`RemoteVideoView.moveRelative()`）**
   - 计算每帧指针位移瞬时速度 `speedDpPerSec = hypot(dx, dy) / (density * dt)`（限幅 `dt` 防止切后台首帧跳变）：
     - 低速微操（`< 80 dp/s`）：增益 `0.65x`（精细点选关闭按钮/菜单）；
     - 常规移动（`80 ~ 400 dp/s`）：平滑过渡 `1.0x ~ 1.4x`；
     - 快速甩动（`> 400 dp/s`）：平滑拉升至 `2.2x ~ 2.6x`（单指轻甩跨屏）。
   - 在 `MainActivity.settings()` 鼠标控制卡片新增「指针加速：自然加速（推荐）/ 标准线性」选项（键名 `pointerAcceleration`，默认开启）。

### 3. Phase 2 验收清单
1. Find X8s+ 横屏连接 `1920×1080` 桌面时，监控 HUD 自动进入左黑边且显示连接时长，侧边栏进入右黑边，桌面四角无任何图标遮挡；双指放大或切换到 `2200×1000` 时自动切回悬浮胶囊。
2. 网页/代码编辑器内快速上滑或下滑后松手，画面继续丝滑惯性滚动约 0.5~1s；手指轻触屏幕即刻刹停。
3. 相对模式下慢速微调指针稳准、快速甩动单次可横穿屏幕，且可在设置页切回标准线性模式。

---

## Phase 3：端到端协议与 Windows 服务端联动（中长期）

1. **连接即匹配虚拟屏（`client_display_profile`）**：在 `NativeSession` 就绪握手携带手机安全区像素（横/竖屏）、刷新率与建议 DPI，由 CrossDesk Windows 服务端通过 IddCx 虚拟屏驱动动态生成对应比例副屏并调用系统 DPI 接口（需同步修改 `libs/wire` 与 `apps/desktop`）。
2. **远端应用快捷启动台（App 资源库）与单窗铺满**：桌面端通过 DataChannel 下发常用软件与当前窗口列表，Android 端侧边栏增加「应用」九宫格抽屉，点击一键前置并最大化当前窗口，对位 `snug` 核心体验。
3. **隐私屏自定义壁纸与防掉线增强（Windows 桌面端 + 手机端联动）**：
   - **背景与稳定性修复**：当前 Windows 桌面端在切换分辨率、显示器重选或 DXGI 采集短暂重建时会触发 `CaptureChanged(false)`，导致 `PrivacyController::FailLocked` 立即报 `Capture changed; privacy screen is being turned off` 并退出隐私屏。后续需在桌面端为采集重建增加 2~3 秒宽限防抖（非真实断开时自动重挂遮罩）。
   - **自定义壁纸（Windows 桌面端优先）**：在桌面端 `ConfigCenter` 增加 `privacy_wallpaper_path` 与缩放模式（铺满裁剪 Cover / 居中适应 Contain / 纯色兜底），由 `privacy_backend_win.cpp` 的遮罩窗口（保持 `WDA_EXCLUDEFROMCAPTURE` 防采集属性）绘制自定义图片及半透明解锁提示角标。
   - **手机端遥控换壁纸（协议扩展）**：在 Android 端设置/控制菜单中支持选择本地图片，通过 DataChannel 下发至桌面端缓存目录并切换隐私屏壁纸。

---

## 开干速查区（可直接复制给下一轮执行）

- **开工 Phase 1（极简双拇指鼠标，推荐先做）**：
  > 按 `uu_snug_ux_upgrade_plan.md` 的 Phase 1 规格开始开发：实现 `VirtualMouseBar` / `SessionControls` 虚拟鼠标三态化（展开面板 / 极简双拇指左右键球+贴边竖条滚轮 / 40dp 迷你球），并修改 `RemoteVideoView` 放行虚拟按键按住时的单指移动光标，完成后检查并推送 `custom-mobile` 触发 Build Android。
- **开工 Phase 2（黑边自适应 + 惯性滚动 + 指针加速）**：
  > 按 `uu_snug_ux_upgrade_plan.md` 的 Phase 2 规格开始开发：实现 `RemoteViewport` 黑边零遮挡排布 + 监控连接时长、`ScrollInertiaHelper` 惯性滚动与相对指针加速度开关，完成后检查并推送 `custom-mobile` 触发 Build Android。
