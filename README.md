# WindowFix

[English](README.md) | [简体中文](README_ZH_CN.md)

WindowFix keeps the Minecraft client updating during native window interactions on Windows and macOS.

## Window behavior

- **Windows** keeps the game loop running during window interactions.
- **macOS** uses a Cocoa library to update game frames during native window tracking.
- Minecraft `1.20.x ~ 26.x`

## Configuration

The config file is generated after first launch.

- Fabric uses `config/windowfix.json` with `{"blockTitleBarSystemMenu": false}`.
- Forge and NeoForge use `config/windowfix-client.toml` with `blockTitleBarSystemMenu = false`.

`blockTitleBarSystemMenu` applies to the Windows system menu. Set it to `true` to block the title-bar system menu, or leave it at the default `false` to keep the menu and enable `MNS_MODELESS` while preserving its existing styles. Restart the game after editing the file.

## Build

On Windows, run the following command.

```powershell
.\gradlew.bat buildAndCollect
```

On macOS, install the Xcode Command Line Tools and run the following command.

```sh
./gradlew buildAndCollect
```

JARs built on macOS include a Cocoa library for Apple Silicon and Intel. Find the collected JARs in `build/libs/`.

## Usage

1. Put the JAR for your Minecraft version and mod loader in the client's `mods` directory. Install Fabric API if you use Fabric.
2. Launch the game and adjust the configuration above as needed.

## Log Keywords

Search for these messages in `latest.log`.

- `Installed Win32 window hook for system menu freeze workaround.`
- `Enabled MNS_MODELESS on system menu.`
- `Enabled Cocoa tracking frame driver (30 FPS).`
- `Enabled experimental macOS event wakeup`
- `macOS client tick has stalled` (includes the client thread stack)

## Known Limitations

- The native Windows system menu can still cause brief hitching on some systems. Use `blockTitleBarSystemMenu = true` if the menu continues to cause stalls.
