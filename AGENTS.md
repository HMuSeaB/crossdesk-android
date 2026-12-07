# CrossDesk Pro Android 项目规范

## 构建与交付（云端构建优先）
- **本地快速校验**：修改 Java 代码后，优先使用本机 `javac --release 17` 配合 Android 36 SDK（`android.jar`）完成快速编译与逻辑断言，不在 Windows 本地强跑完整 Gradle / NDK 原生构建。
- **自动触发云端构建**：校验通过且需要打包/发版时，按 Conventional Commits 规范（英文 commit message）提交改动并推送至 `origin/main`（`git push origin main`），自动触发 `.github/workflows/build-android.yml`（`Build Android`）在 GitHub Actions 云端构建 arm64 Debug / Release APK 并发布版本化 GitHub Release。
- **手动触发云端构建**：若需在不产生新提交的情况下重新构建，执行：
  ```powershell
  gh workflow run build-android.yml --ref main
  ```
- **状态核验与交付信息**：触发后执行以下命令确认工作流已启动，并向用户提供 Actions 运行链接与最新 Release 直链：
  ```powershell
  gh run list --workflow build-android.yml --limit 3 --json databaseId,status,conclusion,headSha,url,displayTitle
  ```
  - Release 页：`https://github.com/HMuSeaB/crossdesk-android/releases/latest`
  - 最新 Debug APK 直链：`https://github.com/HMuSeaB/crossdesk-android/releases/latest/download/crossdesk-pro-latest-debug.apk`

## 仓库边界
- 不随意修改 `android/gradle/wrapper/gradle-wrapper.properties` 与签名配置（`android/app/debug.keystore`）。
- 不向 `docs/` 目录写入临时辅助文档。
