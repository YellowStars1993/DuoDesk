<p align="center"><img src=".github/assets/icon.png" width="112" alt="DuoDesk 图标"></p>

# DuoDesk

**让多台电脑和手机像一张工作台一样协作。** 在 macOS、Windows、Linux 和 Android 上共享屏幕、应用、文件、剪贴板、声音、摄像头、鼠标与键盘，无需注册账户。

[English README](README.en.md) · [本 fork 的 Releases](https://github.com/YellowStars1993/DuoDesk/releases) · [上游项目](https://github.com/0xCodez/DuoDesk) · [许可证](LICENSE)

<p align="center"><img src=".github/assets/hero.jpg" alt="DuoDesk 概览页和跨设备连接" width="100%"></p>

## 下载

中文构建以[本 fork 的 Releases](https://github.com/YellowStars1993/DuoDesk/releases) 页面上实际发布的文件为准；[上游 Releases](https://github.com/0xCodez/DuoDesk/releases) 提供原版，不包含本 fork 的汉化。

| 平台 | 系统要求 | 构建文件 |
| --- | --- | --- |
| macOS | macOS 13 Ventura 及以上，Apple 芯片 | `.dmg` |
| Windows | Windows 10 / 11，x64 或 ARM64 | 安装版 `.exe` |
| Linux | x86_64，X11 或 Wayland | `.deb`、`.AppImage`、Arch 软件包 |
| Android | Android 10 及以上（无线调试需 Android 11 及以上） | 标准版 `.apk`、完整版 `-full.apk` |

Android 完整版增加通知读取、消息和辅助功能；桌面端也可通过无线调试安装完整版。两个版本必须使用相同签名才能覆盖安装。Mac 和 Windows 自构建版本没有商业代码签名；只运行你验证过来源的构建文件。

## 快速上手

1. 在要连接的电脑或手机上安装并打开 DuoDesk。
2. 打开**连接**，选择附近设备、使用二维码配对手机，或手动输入可访问的地址。
3. 在两端核对配对码并确认。之后只打开需要的共享功能。
4. 在**概览**检查连接状态，在具体功能页管理屏幕、键盘、文件或音频。

可使用同一 Wi-Fi、有线连接；不在同一网络时，设备支持的情况下可借助蓝牙、Wi-Fi 直连或热点建立连接。部分功能需要两端具备相应设备、权限或驱动。

## 界面语言

在桌面或 Android 的 **通用 → 语言** 选 **简体中文**、**English** 或**跟随系统**。选择保存在当前设备上，不会修改系统语言或配对设置。桌面更改语言时刷新当前界面。英文为未翻译界面文字的回退。设备名、文件名、远端消息和诊断内容保持原文。

## 主要功能

- **电脑互联**：跨设备使用鼠标和键盘、镜像或扩展屏幕、在窗口中打开远端应用、共享文件夹、剪贴板、音频和终端。
- **手机和平板**：浏览照片与文件、查看通知、处理电话和短信、共享手机屏幕与摄像头，或把平板用作第二块屏幕。部分控制功能需要无线调试或辅助功能。
- **多设备组网**：多台设备之间安排屏幕边界、共享输入与内容。
- **隐私**：设备之间建立加密连接；不要求账户和云同步。按需启用所需功能并只与信任的设备配对。

各个平台支持功能不同。配置细节、权限说明、常见问题和完整架构见[英文文档](README.en.md)。

## 构建

下列命令从仓库根目录执行。使用对应系统以及该系统的本机构建依赖；发布所需的额外条件见 [Releases 构建说明](Releases/README.md)。

```sh
# Linux（需 X11 开发头文件与本地编译器）
(cd linux && npm ci && npm run dist)

# Android（需 JDK 21 与上游指定的 Android SDK）
(cd android && ./gradlew assembleRelease)

# Windows（原生 Windows，按工作流准备辅助程序）
(cd windows && npm ci && npm run dist)

# macOS（原生 macOS）
(cd mac && npm ci && ./build-app.sh && ./build-dmg.sh)

# 更新术语表后重新生成 Electron 与 Android 资源
python3 localization/generate.py
```

## 贡献与许可

DuoDesk 是由 **0xCodez** 维护的 TwinDesk 分支，基于 **Inuka Asith** 和 TwinDesk 贡献者的工作。原有版权说明保留，项目使用 [GNU GPL v3.0](LICENSE)；第三方许可见 [THIRD_PARTY_NOTICES](THIRD_PARTY_NOTICES)。请参阅[贡献指南](CONTRIBUTING.md)。
