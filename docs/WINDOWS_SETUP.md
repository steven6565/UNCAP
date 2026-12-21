# UNCAP Windows Setup Guide (v1.2.0)

## Requirements
- Windows 10 (64-bit) or Windows 11 (64-bit)
- **Microsoft Edge WebView2 Runtime** (pre-installed on Windows 11 and most Windows 10 PCs; if missing, install from Microsoft's official WebView2 Runtime download page).

## Direct Downloads (`v1.2.0-beta.1`)
- Installer EXE: https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Windows-Setup.exe
- Portable ZIP: https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/UNCAP-v1.2.0-Windows-Portable.zip
- Checksums: https://github.com/steven6565/UNCAP/releases/download/v1.2.0-beta.1/SHA256SUMS.txt

## Installation Options
1. **Installer EXE (`UNCAP-v1.2.0-Windows-Setup.exe`):** Standard per-user Inno Setup installer (no admin required) with Desktop and Start Menu shortcuts plus uninstaller.
2. **Portable ZIP (`UNCAP-v1.2.0-Windows-Portable.zip`):** Extract to any folder and run `UNCAP.exe`. Built as self-contained `win-x64` (.NET 8 runtime included).

## Unsigned Binary Notice
Release builds compiled on GitHub Actions do **not** currently carry a commercial EV/OV code-signing certificate. Windows SmartScreen may show *"Windows protected your PC"*. Verify the file's SHA-256 hash against `SHA256SUMS.txt` on the GitHub release before clicking **More info → Run anyway**.

## Gemini AI Configuration on Windows
Android Firebase SDKs do not run natively on Windows WPF. No API key is embedded in the binary. To enable Gemini diagnostics on Windows, set `GEMINI_API_KEY` as an OS environment variable before launching `UNCAP.exe`:
```powershell
setx GEMINI_API_KEY "your-key-here"
```
Never share or commit API keys to source control.

## Keyboard Shortcuts
- `Ctrl+T` — New persistent tab
- `Ctrl+W` — Close active tab
- `Ctrl+R` / `F5` — Reload active tab
- `Ctrl+L` — Focus address bar

## Building From Source (Windows)
```powershell
dotnet test windows\Uncap.Tests\Uncap.Tests.csproj -c Release
dotnet publish windows\Uncap.Desktop\Uncap.Desktop.csproj -c Release -r win-x64 --self-contained true -o windows\publish
```
