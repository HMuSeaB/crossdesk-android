# CrossDesk Pro (Android)

独立精简的 Android 远程桌面控制端仓库，基于 [kunkundi/crossdesk](https://github.com/kunkundi/crossdesk) 移动端与 MiniRTC 协议深度定制，**100% 兼容官方 Windows / macOS / Linux `v1.7.7` 桌面被控端**。

> 本仓库仅保留 Android 客户端、原生 JNI 桥接与最小协议依赖子集，移除了桌面端、iOS、CLI、MCP 与 Docker 等无关组件；使用独立包名 `cn.crossdesk.mobile.pro`（应用名 `CrossDesk Pro`），可与官方版同机共存。

## 核心增强特性

- **深色沉浸 UI**：纯黑夜视主题、右侧可折叠常驻快捷栏、左上角实时性能监控（支持黑边零遮挡排布与会话时长 `HH:MM:SS`）。
- **丝滑手势状态机**：
  - 相对模式单指滑动移动光标，绝对模式（屏幕触控）单指滑动映射为滚轮翻页；
  - **长按微震后拖动** = 左键按住拖拽 / 框选文字，**原地松手** = 发送右键；
  - **双指轻点** = 瞬发右键，双指捏合缩放 / 平移 / 滚轮均接入指数阻尼**惯性滚动**；
  - 相对模式支持可开关的**自然指针加速曲线**（慢滑微操精准、快甩跨屏直达）。
- **UU 风格三态虚拟鼠标**：支持 **展开大面板** / **极简双拇指态**（左下左键圆球 + 右下右键圆球 + 右侧贴边滚轮条，支持按住左键球同时另一指划屏框选与自由调位）/ **40dp 迷你圆球**。
- **三模式电脑键盘**：系统输入法 / 5 列快捷键网格 / 两页完整电脑键盘（带组合键锁定模式）。
- **指纹解锁 & 加密备份**：Android Keystore + BiometricPrompt 一键指纹输入电脑锁屏密码；设置页支持口令加密导出/导入 `.cdbak` 配置（服务器、近期设备、连接密码、锁屏密码与快捷键）。
- **无感体验闭环**：前后台切换双向自动同步剪贴板、断线指数退避自动重连、一键锁屏。

## 目录结构

```text
crossdesk-android/
├── .github/workflows/build-android.yml   # 唯一 CI：仅编译 Android arm64 APK
├── android/                              # Android Gradle 工程、Java 源码与 JNI 桥接
├── core/                                 # 精简后的 C++ 协议、信任鉴权与直连核心
├── deps/minirtc/                         # MiniRTC git submodule
└── docs/                                 # 改造计划、体验调研与工作日志
```

## 云端编译与文档

- 推送到 `main` 分支或手动触发 `Build Android` workflow 即可自动编译带固定调试签名与自增构建号（`-b<N>`）的 APK 产物。
- 详细指南与后续路线图见 [docs/plans/uu_snug_ux_upgrade_plan.md](docs/plans/uu_snug_ux_upgrade_plan.md) 与 [docs/guides/remote_ux_research.md](docs/guides/remote_ux_research.md)。
