# WindowFix

[English](README.md) | [简体中文](README_ZH_CN.md)

WindowFix 让 Minecraft 客户端在 Windows 和 macOS 的原生窗口交互期间继续更新。

## 窗口行为

- **Windows** 当操作窗口时，游戏主循环会继续运行。
- **macOS** 使用 Cocoa 库在系统跟踪窗口交互期间更新游戏帧。
- Minecraft `1.20.x ~ 26.x`

## 配置

首次启动游戏后会生成配置文件。

- Fabric 使用 `config/windowfix.json`，配置示例为 `{"blockTitleBarSystemMenu": false}`。
- Forge 和 NeoForge 使用 `config/windowfix-client.toml`，配置示例为 `blockTitleBarSystemMenu = false`。

`blockTitleBarSystemMenu` 适用于 Windows 系统菜单。设为 `true` 会阻止标题栏系统菜单。默认值 `false` 会保留菜单和原有样式，并启用 `MNS_MODELESS`。修改后请重启游戏。

## 构建

在 Windows 上运行以下命令。

```powershell
.\gradlew.bat buildAndCollect
```

在 macOS 上安装 Xcode Command Line Tools，再运行以下命令。

```sh
./gradlew buildAndCollect
```

在 macOS 上构建的 JAR 包含适用于 Apple Silicon 和 Intel 的 Cocoa 库。汇总的 JAR 位于 `build/libs/`。

## 使用

1. 将对应 Minecraft 版本和模组加载器的 JAR 放入客户端的 `mods` 目录。使用 Fabric 时还需安装 Fabric API。
2. 启动游戏，按需调整上面的配置。

## 日志关键字

可在 `latest.log` 中搜索以下日志。

- `Installed Win32 window hook for system menu freeze workaround.`
- `Enabled MNS_MODELESS on system menu.`
- `Enabled Cocoa tracking frame driver (30 FPS).`
- `Enabled experimental macOS event wakeup`
- `macOS client tick has stalled`（包含客户端线程栈）

## 已知限制

- 部分 Windows 环境下，打开原生系统菜单仍可能短暂卡顿。如果系统菜单持续引发卡顿，可设为 `blockTitleBarSystemMenu = true`。
