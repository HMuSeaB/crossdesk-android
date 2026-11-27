# 远程控屏舒适度与开源生态优化深度调研报告

> **适用场景**：OPPO Find X8s+（Android） × CrossDesk（魔改版） → Windows 11 桌面  
> **对标对象**：网易 UU 远程交互形态、macOS 开源项目 [`zephyr4123/snug`](https://github.com/zephyr4123/snug)、Windows 虚拟屏与串流生态（Apollo / Sunshine / Virtual-Display-Driver / Artemis 等）  
> **文档性质**：调研分析与落地方案（未改动任何源代码或 `docs/` 目录）

---

## 0. 调研背景与设备视口几何剖析

手机远程控制 Windows 11 桌面之所以「用着累」，核心矛盾在于**物理屏幕尺幅与桌面信息密度的错位**，以及**鼠标悬停/微操语义与双拇指触控姿势的冲突**。

先看你手头设备的真实几何基线（OPPO Find X8s+ 官方参数）：
- **屏幕尺寸与分辨率**：6.59 英寸 AMOLED 直屏，**2760 × 1256**（约 **19.5:9**，精确宽高比约 `1.978:0.9` ≈ `2.197:1`），像素密度 **460 PPI**，支持 120Hz 刷新率。
- **场景一：横屏看传统 16:9 桌面（如 `1920×1080` 或 `2560×1440`）**
  - 按 `RemoteViewport.fit()` 的等比居中算法（`fitScale = min(width / videoWidth, height / videoHeight)`）：
  - 在 2760 × 1256 的容器内，16:9 画面有效宽高为 **`2233 × 1256`**（扣除状态栏/挖孔安全区后约 `2150 × 1210`）。
  - **左右两侧各天然多出约 `263 px`（按 3x 密度折算约 `88 dp`）的纯黑留白区**。
  - 这正是 UU 远程「画面左右黑边零遮挡排布」能成立的物理基础：把监控 HUD 和快捷栏塞进这左右各 `~88 dp` 的黑边里，**16:9 桌面画面可以做到 0 像素遮挡**。
- **场景二：100% 缩放直投 2K/4K 桌面**
  - 在 6.59 英寸屏幕上显示 1920×1080（100% DPI），等效物理字高往往只有 **1mm 左右**；若不配合 DPI 放大或虚拟屏裁剪，只能靠反复双指捏合放大和拖屏阅读，肩颈和手指都会迅速疲劳。
- **场景三：对比网易 UU 远程的三态交互亮点**
  1. **展开态虚拟大鼠标**：左/右大片按键区 + 顶部滚轮胶囊 + 中间 `=` 拖动把手 + 右侧独立 `×` 收起按钮；
  2. **极简悬浮快捷键态（舒适度核心）**：左下「悬浮左键圆球」、右下「悬浮右键圆球」（横屏双拇指天然落点，可左手按住左键拖拽、右手同时滑屏或滚轮），右侧贴边竖条「滚轮胶囊」，右上角折叠为迷你鼠标圆球；
  3. **黑边零遮挡排布**：16:9 居中，左黑边放置极简等宽性能监控（时长/UDP/FPS/码率/延迟/丢包/分辨率），右黑边放置快捷操作栏。

---

## 1. 开源生态深度拆解：`snug` 与 Windows 对位组合拳

### 1.1 `zephyr4123/snug`（macOS）机制与设计哲学

`zephyr4123/snug` 是一个专为 UU 远程、CrossDesk、向日葵等远控工具打造的 macOS（14 Sonoma+）菜单栏增强伴侣。它不重新发明音视频串流协议，而是通过 **「系统级显示虚拟化 + 窗口/辅助功能适配 + 触控物理翻译」** 解决移动端控桌面的根本痛点：

| 核心模块 | 底层机制 | 解决什么痛点 |
| :--- | :--- | :--- |
| **每设备专属虚拟屏** | 调用 macOS `CGVirtualDisplay` API，在远控接入时按终端类型（手机竖屏/横屏、平板、电脑）生成独立虚拟显示器 | 告别「把 27 寸桌面硬缩到 6.5 寸手机」；物理显示器保持干净，不同设备拥有各自记忆的分辨率与缩放 |
| **窗口铺满与字号放大** | 通过 macOS Accessibility（`AXUIElement`）接管目标应用窗口尺寸，并对 Terminal / Ghostty / iTerm2 / VS Code / Cursor / Zed 等高频工具按应用记忆放大字号 | 手机竖屏/小横屏下无需双指频繁放大，单应用直接以移动端阅读尺度铺满视口 |
| **原生触屏与惯性滚动** | 借助 `CGEvent` 事件拦截与转换层，将移动端滑动、长按拖拽、右键、文本选择翻译为符合直觉的桌面输入，并补齐**类 iOS 惯性滚动（Momentum/Kinetic Scroll）** | 彻底消除桌面软件"手一停画面就立刻刹死"的机械顿挫感 |
| **App 资源库与小横条** | 在移动端专属虚拟屏上叠加类手机风格的 App 资源库与底部小横条，集中进行应用启动、切换与退出 | 替代手机端极难点击的 macOS Dock / Finder / Cmd+Tab |

> **Snug 的核心设计哲学**：**不是让手机去迁就桌面交互，而是让被控端临时长出一块「手机尺寸的桌面」，并把连续触控物理还给远控链路。**

---

### 1.2 Windows 11 被控端对位开源生态

macOS 靠 `CGVirtualDisplay` + `AXUIElement`，而 Windows 11 生态下已经存在一套非常成熟、甚至在虚拟屏自动化上更强的开源工具链（主要起源于 Sunshine/Moonlight 高刷串流社区）：

1. **虚拟显示器驱动层（IddCx 架构）**
   - **[`VirtualDrivers/Virtual-Display-Driver`](https://github.com/VirtualDrivers/Virtual-Display-Driver)（原 MikeTheTech MttVDD）**：基于 Microsoft Indirect Display Driver（IddCx）框架，支持 Win10/11 无物理显示器（Headless）纯软件生成虚拟屏。通过 `C:\VirtualDisplayDriver\vdd_settings.xml` 或图形化的 Virtual Driver Control，可注入任意非标分辨率（如手机原生比例 `2760×1256`、`2520×1148`、竖屏 `1256×2760`）以及 60/120/144Hz 刷新率。
   - **[`SudoMaker/SudoVDA`](https://github.com/SudoMaker/SudoVDA)**：专为动态串流优化的 IddCx 虚拟屏驱动（被 Apollo 内置采用），强项在于**支持为不同连接端分配固定的显示器身份（Persistent Display Identity）**，从而让 Windows 原生记住每个终端独立的屏幕方向（横/竖）和 DPI 缩放比例。

2. **自动分辨率/虚拟屏调度标杆**
   - **[`ClassicOldSong/Apollo`](https://github.com/ClassicOldSong/Apollo)**（Sunshine 增强分支）：内置 SudoVDA 与 **Headless Mode**。客户端连入时携带分辨率与刷新率，Apollo 自动生成/激活该客户端专属虚拟屏；支持只用虚拟屏而关闭主机物理显示器，断开后自动销毁虚拟屏并恢复主机原貌。
   - **官方 `Sunshine`**：通过 `sunshine.conf` 中的 `dd_configuration_option = ensure_only_display`、`dd_resolution_option = auto` 配合 `global_prep_cmd` 钩子脚本也可实现类似闭环。

3. **Windows DPI 与多屏 Profile CLI 工具链**
   - **[`imniko/SetDPI`](https://github.com/imniko/SetDPI)**：极简 C++ 命令行工具，`SetDPI.exe 175 2` 即可瞬间把第 2 块显示器（虚拟副屏）切到 175% DPI 缩放，无需重启或注销。
   - **NirSoft `MultiMonitorTool`**：支持 `/SetScale`、`/SetPrimary`、`/Disable`、`/Enable`、`/MoveWindow` 等完整 CLI 参数。
   - **`DisplayMagician`**：GUI + CLI 配置文件管理工具，可把「仅启用虚拟副屏 + 1920×1080 / 2520×1148 + 175% DPI + 音频路由」录成一键切换的 Profile。
   - **`QRes`**：轻量 CLI 分辨率/刷新率切换工具（`QRes.exe /x:2200 /y:1000 /r:120`）。

4. **移动端触控与指针手感标杆**
   - **[`ClassicOldSong/Artemis`](https://github.com/ClassicOldSong/Artemis)**（Moonlight Android 分支）：内置 **Natural Trackpad Mode**，支持基于滑动速度的指针加速度曲线与指针惯性滑行（慢滑精确定位、快甩跨屏直达）。
   - **RustDesk / Parsec / NoMachine / UU远程（+ `uuhelper` / `uu-lightslide`）**：主流远控大多缺少原生触控惯性滚轮，UU 远程则通过丰富的浮动热键、双拇指分工与黑边布局在移动操控舒适度上拉开了明显差距。

### 1.3 三端生态能力对比图

```mermaid
flowchart LR
    subgraph SNUG["macOS: zephyr4123/snug 生态"]
        S1["CGVirtualDisplay<br/>按终端建专属虚拟屏"] --> S2["AXUIElement<br/>单窗铺满 + 按应用记字号"]
        S2 --> S3["CGEvent 物理翻译<br/>类 iOS 惯性滚动"]
        S3 --> S4["App 资源库 + 小横条"]
    end

    subgraph WIN["Windows 11: Apollo / VDD 开源组合"]
        W1["MttVDD / SudoVDA<br/>IddCx 自定义比例虚拟屏"] --> W2["SetDPI / DisplayMagician<br/>Per-Monitor 175%~200% 缩放"]
        W2 --> W3["Apollo / Sunshine<br/>连接自动建屏 / 断开销毁"]
        W3 --> W4["Artemis 移动端<br/>Natural Trackpad 加速度"]
    end

    subgraph CD["CrossDesk 现状 (代码核实)"]
        C1["RemoteDisplayResolutions<br/>仅选主机已有预设分辨率<br/>无 DPI 控制 / 无动态建屏"] --> C2["RemoteViewport<br/>等比居中 + 黑边填充<br/>HUD/SideBar 未避让画面"]
        C2 --> C3["VirtualMouseBar<br/>展开 140x68dp / 迷你球<br/>缺双拇指分体模式"]
        C3 --> C4["RemoteVideoView<br/>固定步长滚轮 / 1:1 相对指针<br/>无惯性滚动与加速度"]
    end
```

---

## 2. 第一部分：立刻就能用的「舒适度配置与端侧联动技巧」

无需等待代码开发，结合你当前的 **OPPO Find X8s+ + 魔改 CrossDesk + Windows 11**，今天就能配出接近 `snug` + UU 远程 80% 舒适度的组合方案。

### 2.1 Windows 11 端：MttVDD 虚拟副屏 + 一键 DPI 切换方案

利用 CrossDesk 已经自带的「多显示器切换（`SessionControls` -> 显示器）」和「分辨率记忆（`RemoteResolutionStore`）」，在 Windows 11 上配合开源的 **Virtual-Display-Driver (MttVDD)** + **SetDPI**，可以零成本获得三块「手机专享屏幕预设」：

1. **安装并配置 `Virtual-Display-Driver`（`C:\VirtualDisplayDriver\vdd_settings.xml`）**  
   在 `<resolutions>` 中为 OPPO Find X8s+（2760×1256）注入三档实用分辨率：
   ```xml
   <!-- 档位 1：横屏全铺满办公（贴近 19.5:9 零黑边，配合 175%~200% DPI 字大不费眼） -->
   <resolution><width>2200</width><height>1000</height><refresh_rate>120</refresh_rate></resolution>
   <!-- 档位 2：横屏 16:9 兼顾黑边外置区（配合 150%~175% DPI，给左右侧栏留黑边） -->
   <resolution><width>1920</width><height>1080</height><refresh_rate>120</refresh_rate></resolution>
   <!-- 档位 3：单手竖屏阅读/终端模式（配合 200%~225% DPI，对位 snug 竖屏体验） -->
   <resolution><width>1080</width><height>2376</height><refresh_rate>60</refresh_rate></resolution>
   ```
   > **为什么横屏办公选 `2200×1000` 而不是原生 `2760×1256`？**  
   > 手机远控编码 1080p 档位下，`2200×1000` 与解码带宽高度匹配、边缘锐度比超采样更清晰，且配合 Windows **175% DPI**（等效逻辑分辨率 `1257×571`），按钮与代码字体在 6.59 寸屏上刚好无需双指缩放即可直接看清、点准。

2. **用 `SetDPI` + `MultiMonitorTool` 做一键切屏脚本（放在桌面或 Win+R 快捷启动）**  
   - **远控切手机专享模式**（停用物理主屏防止外漏/省电 + 启用虚拟屏为主屏 + 设为 175% DPI）：
     ```bat
     MultiMonitorTool.exe /Disable "\\.\DISPLAY1"
     MultiMonitorTool.exe /Enable "\\.\DISPLAY2"
     MultiMonitorTool.exe /SetPrimary "\\.\DISPLAY2"
     SetDPI.exe 175 1
     ```
   - **断开还原物理屏**：
     ```bat
     MultiMonitorTool.exe /Enable "\\.\DISPLAY1"
     MultiMonitorTool.exe /SetPrimary "\\.\DISPLAY1"
     MultiMonitorTool.exe /Disable "\\.\DISPLAY2"
     ```
   - *注*：如果不方便停用物理屏，也可以直接用 `Win + P` 选「仅第二屏幕」，并把 CrossDesk 切到虚拟副屏后**开启 CrossDesk「隐私屏」**（代码核实位于 `SessionControls` -> `隐私屏`，需 Windows 端启用 CrossDesk 系统服务）。

### 2.2 手机端：横竖屏与 CrossDesk 现有参数最佳搭配

结合已阅读的 `MainActivity.java`、`RemoteVideoSettings.java`、`RemoteOrientation.java`、`RemoteVideoView.java` 实现逻辑：

| 使用场景 | 推荐配置组合 | 源码依据与原因 |
| :--- | :--- | :--- |
| **横屏精细办公 / 修代码** | Windows 虚拟屏 `2200×1000` @175% DPI + CrossDesk「连接建立后锁定横屏」开启 + 画面偏好「画质优先」+ 帧率 `60 fps` | `RemoteVideoSettings` 对长边 >1280 的设备默认起跳 `1080p / 30fps / 画质优先`；手动切到 `60fps` 可明显降低相对光标跟手延迟 |
| **横屏看图 / 挂游戏 / 黑边控屏** | Windows 虚拟屏 `1920×1080` @150% DPI + 相对模式（鼠标指针） | 16:9 画面在 Find X8s+ 上天然留出左右各 ~88dp 黑边，将悬浮球与虚拟鼠标条拖入黑边可暂避遮挡 |
| **单手竖屏刷文档 / 盯终端** | Windows 虚拟屏 `1080×2376` @200% DPI + 关闭「锁定横屏」+ 切换为「屏幕触控（绝对模式）」 | 竖屏配高 DPI 后网页与终端可直接全屏竖向阅读；绝对模式下单指滑动直接映射为滚轮翻页（`RemoteVideoView` 选 B 保留特性），单手拇指上下刷极其顺滑 |
| **ColorOS（Find X8s+）系统避坑** | 在手机「系统设置 → 便捷与辅助/手势体感」中关闭或避让与远控冲突的三指截屏；在 CrossDesk 内善用 `RemoteShortcutPanel` 顶部固定 8 个高频热键 | 避免多指手势被 ColorOS 系统截胡；`RemoteShortcuts` 已内置 `Win+D`/`Win+Tab`/`Win+E`/`Win+V`（剪贴板历史）等直接可用 |

---

## 3. 第二部分：从 UU 远程截图提炼出的 Android 端可落地 UI/交互优化

对照你提供的 UU 远程 3 张实拍交互与 CrossDesk 现有源码（`VirtualMouseBar.java`、`SessionControls.java`、`RemoteViewport.java`、`RemoteVideoView.java`），下面列出 **4 项高性价比、可直接对照源码落地的改进点**。

### 3.1 虚拟鼠标升级为「三态」：引入极简双拇指悬浮快捷键态

**现状差距分析（`VirtualMouseBar.java`）**：
- 目前 `VirtualMouseBar` 仅有两态：`expandedPanel`（固定 `140 × 68 dp`，`[左键 | 滚轮 | 右键]` 三格挤在一起，中间滚轮仅 ~44dp 宽）和 `miniOrb`（`40 × 40 dp` 折叠图标）。
- 手机横屏双手握持时，左/右键绑死在同一个 `140dp` 小方块里，**无法实现「左手拇指按住左键不放 + 右手拇指在屏幕右侧滑屏拖拽/滚动」的自然分工**。
- 好消息是，底层的 [`RemoteMouseInput.java`](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteMouseInput.java#L37-L45) 已经通过 `virtualLeft` / `virtualRight` / `revision` 和 `setMotionEventSplittingEnabled(true)` 完美支持左右键独立并发按压与跨组件拖拽。

**落地改造方案（三态切换：`展开大面板` → `极简双拇指态` → `迷你圆球态`）**：

```
[展开态 164×76dp] ──(点“极简”切换键)──▶ [极简双拇指态] ──(点右上角迷你球长按/菜单收起)──▶ [迷你圆球 40dp]
   ▲   顶栏: [≡ 拖动] [极简] [×]              ├─ 左下: 左键圆球 (52dp, 支持拖动位置)            │
   │   底栏: [左键大片] [滚轮] [右键大片]     ├─ 右下: 右键圆球 (52dp, 支持拖动位置)            │
   └──────────────────────────────────────────├─ 右侧贴边: 竖条滚轮胶囊 (28×124dp)              │
                                              └─ 右上: 迷你鼠标球 (40dp, 单击回到展开态) ◀───────┘
```

1. **展开态微调（对齐 UU 截图 1）**：
   - 将 `VirtualMouseBar` 从 `140×68dp` 适度放宽到 `164×74dp`（或顶部滚轮独立胶囊 + 下方左/右大按键区，中间居中 `=` 拖动把手，右侧独立 `×` 收起，左侧放「切换极简态」图标），让左/右键面积提升 60% 以上，同时消除现在「拖把手既移动面板又强制 `actions.moveCursorTo` 移动远程指针」带来的误触。
2. **极简双拇指悬浮态（对齐 UU 截图 2，核心推荐）**：
   - 在 `SessionControls` 中作为独立的 Overlay 控件组挂载（与 `mouseBar` 互斥显示，共享同一个 `RemoteMouseInput` 实例）：
     - **左下「左键圆球」**（`52×52 dp`，磨砂暗底 `0x991A1A1E` + `1dp` 微亮描边，中心 `L` 或鼠标左键高光图示）：按住触发 `mouseInput.virtualButton(true, true)` + 轻微触觉反馈，支持同指小幅拖动或配合另一只手在 `RemoteVideoView` 上移动指针完成选区/拖窗（注意：需确保 `RemoteVideoView.suppressPointerGesture()` 在极简左键按下时**允许另一根手指在画面上移动指针**！当前 [`RemoteVideoView.java`](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/RemoteVideoView.java#L57-L59) `hasVirtualButton()` 为 true 时会屏蔽所有屏幕指针移动，这里必须按「虚拟键按下时仍放行单指光标移动（`point(e)`），仅屏蔽手势左键/右键点击」来做精细放行，否则无法实现「左手按住左键球 + 右手划屏框选/拖文件」的极致爽感！）。
     - **右下「右键圆球」**（`52×52 dp`，对称落在右手拇指区）：`virtualButton(false, true/false)`，单点即右键，按住滑动亦可触发右键拖拽。
     - **右侧贴边竖条「滚轮胶囊」**（`28×128 dp`，贴右侧安全区边缘居中偏下）：复用 `WheelKey` 的履带刻度绘制，高度从 `42dp` 拉长到 `128dp`，行程扩大 3 倍，配合惯性滚动后单拇指上下拨动极其从容。
     - **右上角「迷你鼠标圆球」**（`40×40 dp`，复用 `MiniMouseOrb`）：单击切换回展开态或关闭极简态。

### 3.2 纯黑边零遮挡自适应布局（Letterbox-Aware Layout）

**现状差距分析（`RemoteViewport.java` vs `SessionControls.java`）**：
- `RemoteViewport` 已经精确计算出画面在安全区内的坐标：`left()`、`top()`、`width()`、`height()`，以及容器宽高 `containerWidth`、`containerHeight`；
- 但 [`SessionControls.java`](file:///d:/PortableTools/crossdesk/apps/android/app/src/main/java/cn/crossdesk/mobile/SessionControls.java#L93-L139) 的 `statsHud`（`Gravity.TOP|START`, `12dp` margin）、`sideBar`（`Gravity.END|CENTER_VERTICAL`, `8dp` margin）和 `orb`（`Gravity.TOP|END`）完全不知道画面边界在哪，全部硬贴容器边缘，一旦画面偏宽或缩放，就直接压在桌面内容上。

**落地改造方案**：
1. 在 `RemoteVideoView.applyViewport()` 中计算当前黑边与有效画面区域 `RectF(left, top, left + width, top + height)`，并通过回调通知 `SessionControls.onViewportRectChanged(videoRect, containerWidth, containerHeight)`。
2. 定义双模式自适应排布阈值（例如 `MIN_LETTERBOX_DP = 56`）：
   - **黑边充足态（`leftGap >= 56dp && rightGap >= 56dp && !viewport.isZoomed()`，Find X8s+ 横屏 16:9 实测左右各有 `~88dp`，完美命中）**：
     - **左侧黑边区（宽度锁定为 `leftGap - 4dp`）**：自动把 `statsHud` 切换为 UU 截图 3 风格的**竖向窄行等宽列表**（不带厚重边框，纯极简 `9.5sp` 等宽数字 `tnum`）：
       - 建议补充展示字段：`时长 12:34`（在 `NativeSession` 记录连接建立时间戳）、`P2P/UDP`、`60 FPS`、`8.4 Mbps`、`18 ms`、`0.0%`、`1920×1080`；
       - 支持点击切换「精简 / 详细 / 隐藏」，全盘落在黑边内，**桌面画面 0 遮挡**。
     - **右侧黑边区（宽度锁定为 `rightGap - 4dp`）**：将 `sideBar`（操作 / 键盘 / 鼠标三态切换 / 桌面 / 窗口 / 解锁）居中停靠在右侧黑边内，若同时开启「极简双拇指态」，贴边滚轮胶囊与右键球避让 `sideBar` 纵向分布，**同样 0 像素侵入 16:9 主画面**。
   - **黑边不足态（全屏铺满 `2200×1000` / 竖屏 / 捏合放大时）**：自动平滑回退为现有的半透明悬浮胶囊，并缩小边距防止压死内容。

### 3.3 手势与滚轮升级：惯性滚动（Fling Inertia）+ 指针加速度

**现状差距分析（`RemoteVideoView.java` & `VirtualMouseBar.java`）**：
- 当前无论 `WheelKey`（每 `10dp` 发一次 `input.scroll(±1)`）、绝对模式单指滚动（每 `16*density` 发一次 `session.pointer(x, y, 7, ±1)`）还是相对模式双指滚动，都是**纯同步离散步进**，没有速度采样（`VelocityTracker`），手指抬起即刻归零。
- `moveRelative(dx, dy)` 是纯 `1:1` 线性比例映射，在 `2200×1000` 屏幕上，拇指从屏幕一端滑到另一端指针往往刚走完大半，跨屏需反复搓两下。

**落地改造方案**：
1. **滚动惯性引擎（`ScrollInertiaHelper`，约 80 行独立辅助类）**：
   - 在 `ACTION_DOWN` 时初始化 `VelocityTracker.obtain()` 并立即 `stop()` 正在进行的惯性滑行；
   - `ACTION_MOVE` 中 `addMovement(event)`；
   - `ACTION_UP` 时 `computeCurrentVelocity(1000)` 获取 `vy`（px/s）。若 `|vy| > minFlingVelocity`（例如 `300 * density`）：
     - 启动 `OverScroller`（或基于 `Choreographer` 的指数衰减模型：`v *= exp(-dt / tau)`，推荐时间常数 `tau ≈ 0.22s ~ 0.28s`），每帧累加位移 `dy`，按步长 `step` 持续向 `session.pointer(x, y, 7, ±1)` 吐出滚轮刻度，直到速度衰减至阈值以下。
   - **同时赋能三处**：右侧贴边滚轮胶囊、绝对模式单指滑屏翻页、相对模式双指滑屏滚动。
2. **相对光标速度加速度曲线（`PointerAcceleration`，对齐 Artemis Natural Trackpad）**：
   - 计算瞬时速度 `speedDpPerSec = hypot(dx, dy) / (density * dt)`；
   - 使用平滑 Sigmoid / 幂律增益曲线：
     - 低速微操（`< 80 dp/s`）：增益 `0.65x`（指哪停哪，轻松点中 12px 关闭按钮）；
     - 常规移动（`80 ~ 400 dp/s`）：增益 `1.0x ~ 1.4x`；
     - 快速甩动（`> 400 dp/s`）：增益平滑拉升至 `2.2x ~ 2.6x`（单指轻甩半屏直接横穿桌面）。
   - 在设置页提供「指针加速：标准（线性）/ 自然（推荐）」开关，尊重不同用户习惯。

---

## 4. 第三部分：从 `snug` 与 `Apollo/VDD` 提炼出的 CrossDesk 中长期进阶改造思路

如果你打算在魔改版 CrossDesk 上继续深耕服务端与协议层，下面 3 个方向能把体验从「好用的远控工具」直接拉升到「类 `snug` + `Apollo` 原生移动工作台」：

### 4.1 连接即匹配：跨端显示自协商协议 + Windows 虚拟屏驱动闭环

**当前 CrossDesk 代码卡点（`RemoteDisplayResolutions.java` + `NativeSession.java`）**：
- 目前握手只通过 `type=3/16` 下发主机**现有**物理屏列表与预设分辨率列表，Android 端仅能「被动挑选」；无法按手机横竖屏尺寸**按需生成虚拟屏**，也无法联动调整 **Windows DPI 缩放**。

**演进架构设计**：
1. **信令/控制通道扩展 `client_display_profile`**：
   - Android 端在 `NativeSession.nReady()` 之后，携带本机物理安全区像素（如横屏 `2520×1148`、竖屏 `1256×2560`）、刷新率（`60/120`）、设备物理宽度（英寸）与期望模式（`匹配手机铺满` / `16:9 保留黑边控屏` / `保持主机原屏`）。
2. **Windows 被控端接入 IddCx 虚拟屏驱动（参考 `SudoVDA` / `MttVDD`）**：
   - 由 CrossDesk Windows 系统服务在连接建立时，按控制端设备指纹动态创建/激活独立虚拟副屏，支持按需启用「仅虚拟屏输出（自动熄灭主机物理屏防隐私泄露）」；断连时自动销毁虚拟屏恢复原物理多屏拓扑。
3. **Win32 分辨率 + Per-Monitor DPI 自动应用（参考 `SetDPI` 原理）**：
   - 通过 `ChangeDisplaySettingsEx` / `SetDisplayConfig` 切换分辨率后，依据手机物理英寸与逻辑像素自动设置虚拟屏 DPI（如 6.59" 手机默认映射 `175%` 或 `200%`），并利用固定 `display_key` 让 Windows 记住用户微调过的布局。
   - 当手机在会话中从横屏旋转到竖屏时，防抖 `600ms` 后自动重协商切换为竖屏分辨率（前提是开启了「自动适配手机横竖屏虚拟屏」）。

### 4.2 被控端「应用快捷启动台（App 资源库）」与单窗专注模式

借鉴 `snug` 最受好评的 **App Library + 单窗铺满** 体验，解决 Windows 开始菜单与任务栏在手机上太难点的痛点：
- **桌面端轻量索引**：Windows 被控端扫描 Start Menu `.lnk` 快捷方式、常用 UWP 应用及当前活跃顶层窗口（`EnumWindows` 获取窗口句柄、标题、进程名与图标缩略图缓存），通过 CrossDesk DataChannel 下发轻量 JSON 清单。
- **Android 端快捷抽屉**：在 `SessionControls` 侧边栏新增「应用（Apps）」图标，点开即呈现类手机桌面的大图标九宫格（支持搜素、置顶常用软件如 VS Code / Chrome / 终端 / 微信）。
- **一键拉起与单窗自适应**：点击某应用后，桌面端执行唤起/置前，并可选自动执行 `ShowWindow(SW_MAXIMIZE)` 把该窗口铺满当前虚拟屏——彻底告别在 6.5 寸屏幕上拖拽极细的窗口标题栏和最大化按钮。

### 4.3 面向开发者/文字重度用户的「应用级字号联动」

针对在手机上用终端（Windows Terminal / PowerShell）、IDE（VS Code / Cursor）和浏览器的高频场景：
- 参考 `snug` 的「按应用记忆缩放」机制：在 Android 端「画面与手势」快捷栏提供「文字放大 + / -」与「大字模式开关」，本质上向当前焦点窗口发送标准缩放快捷键（`Ctrl + =` / `Ctrl + -` / `Ctrl + 0`）或结合虚拟屏高 DPI；
- 配合前文所述的**纯竖屏虚拟副屏 + 200% DPI**，可以在通勤/躺床上单手握持 Find X8s+ 时，像刷手机原生 IDE/文档阅读器一样顺畅查看代码与日志。

---

## 5. CrossDesk 演进路线图（Mermaid）

```mermaid
flowchart TD
    P1["Phase 1: 零代码立即可用 (当天生效)<br/>• Win11 安装 MttVDD 注入 2200x1000 / 1920x1080 / 1080x2376<br/>• SetDPI + MultiMonitorTool 一键脚本切换 175%~200% DPI<br/>• CrossDesk 开启画质优先 + 60fps + 隐私屏联动"]
    P2["Phase 2: Android 端 UI 与触控重构 (1~2 周落地)<br/>• VirtualMouseBar 升级三态: 新增极简双拇指左右键球 + 贴边竖条滚轮<br/>• 放行虚拟左键按住时的单指滑屏拖拽 (优化 RemoteMouseInput 互斥)<br/>• SessionControls 接入 RemoteViewport 矩形实现黑边零遮挡排布<br/>• RemoteVideoView & WheelKey 接入 VelocityTracker 惯性滚动 + 指针加速"]
    P3["Phase 3: 端到端协议与桌面增强 (中长期演进)<br/>• 协议扩展 client_display_profile 上报手机安全区尺寸与建议 DPI<br/>• Windows 服务端集成 IddCx 虚拟屏按需建屏/断连销毁 + SetDPI API<br/>• 新增远端应用启动台 (App Library) 与单窗自动最大化"]

    P1 --> P2 --> P3
```

---

## 6. 改造优先级与验收检查清单（落地参考）

| 优先级 | 改造项 | 涉及模块 | 预期体感提升 |
| :---: | :--- | :--- | :--- |
| **P0** | MttVDD 虚拟屏 + `SetDPI` 脚本配置 | Windows 11 环境配置 | **极高**（立刻解决字太小、横竖屏比例不对） |
| **P0** | 极简双拇指态（左下左键球 + 右下右键球 + 右侧竖条滚轮）+ 放行按住左键时单指拖屏 | `VirtualMouseBar.java`、`SessionControls.java`、`RemoteVideoView.java` | **极高**（直接复刻 UU 远程最舒适的握持交互） |
| **P1** | `VelocityTracker` 惯性滚动 + 相对光标速度加速度 | `RemoteVideoView.java`、`VirtualMouseBar.java` | **高**（滑动浏览网页/代码告别干涩卡顿） |
| **P1** | 黑边零遮挡排布（监控 HUD 进左黑边、侧栏进右黑边、HUD 补齐连接时长） | `SessionControls.java`、`RemoteViewport.java`、`NativeSession.java` | **高**（16:9 横屏实现真正的 0 遮挡观感） |
| **P2** | `client_display_profile` 协议 + Windows 虚拟屏/DPI 自动协商 + 应用启动台 | Android + CrossDesk Desktop/Service | **质变**（达到 `snug` + `Apollo` 级别的无感体验） |
