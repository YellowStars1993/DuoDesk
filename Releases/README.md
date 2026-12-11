# DuoDesk 发布产物

本目录用于汇总实际构建的汉化发行包及 SHA-256。源代码和构建说明不是已编译的安装包。

仓库自带原生打包工作流：
- [Android](../.github/workflows/build-android.yml)：标准版与完整版 APK。未配置上游相同的 `ANDROID_KEYSTORE` 时，构建不能覆盖安装其他签名的版本。
- [Windows](../.github/workflows/build-windows.yml)：Windows 安装包，工作流按支持的 CPU 架构构建。
- [macOS](../.github/workflows/build-mac.yml)：macOS DMG。
- [Linux](../.github/workflows/build-linux.yml)：DEB、AppImage。
- [Arch Linux](../.github/workflows/build-aur.yml)：Arch 软件包。

在 GitHub Actions 手动运行相应工作流，选择包含汉化改动的分支。将 `tag` 留空时，构建结果保存在 Actions 的 artifacts，不会对外发布；明确要发到 Releases 时，再用对应标签或工作流的 `tag` 输入。不要用旧版上游安装包冒充汉化版本。
