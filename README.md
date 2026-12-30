<p align="center"><img src="android/res/drawable-nodpi/icon.png" alt="Lost" width="88"></p>
<h1 align="center">Lost</h1>
<p align="center">A small, offline music player for Windows and Android.</p>

Lost opens with an empty playlist. Choose **Add songs** to import local files, then play them in the order you choose. No music, accounts, ads or online services are included.

## Downloads

[See the latest release](https://github.com/adhamsattorov17102010-creator/Lost/releases/latest) for the Windows executable, Android APK and SHA-256 checksums.

| Platform | Getting started |
| --- | --- |
| Windows 10 or 11 with .NET Framework 4.8 | Download and open **Lost.exe**. The portable executable is unsigned. |
| Android 8 or later | Download **Lost.apk** and open it with the Android package installer. The optional floating circle requires permission to display over other apps. |

## Controls

| Action | Windows | Android |
| --- | --- | --- |
| Play or pause | Click a song or press Space | Tap a song |
| Rename, reorder or remove | Right-click or hold a song | Long-press a song |
| Restore a song | **••• → Removed songs** | **••• → Removed songs** |
| Change colors | **••• → Theme** | **••• → Theme** |
| Compact view | Ctrl+M | Use the floating player |
| Floating player | Minimize or press Esc | Tap the minus button |

Drag the floating circle to reposition it. Select it to return to the playlist.

## Floating player and playback

- **Windows** — Drag a rim or corner to change the floating player's width and height. Right-click it to reset to a 38 × 38 circle.
- **Android** — Hold the 44 dp circle until the rim lights up, then drag horizontally or vertically to resize it. Hold and release without dragging to reset.
- **Loop** — Select Loop beside the song title to replay the whole playlist. The check mark means repeat is on. A single song repeats on its own.
- **Timeline** — The brighter section of the wave shows elapsed time. Click, tap or drag to seek. The waveform is decorative and does not represent audio amplitude.

Lost remembers the floating player's dimensions and the repeat setting on each device.

## Storage and privacy

Lost copies imported audio into local app storage. Windows uses `%LOCALAPPDATA%\LostPublic`. Android uses the app's private files directory. The playlist stays on that device. Removing a song hides it and keeps the copy available for restoration. Keep your originals backed up separately.

Audio format support depends on the device. The Android app requests no internet permission. Background playback uses a media service and a wake lock.

## Build and test

See [BUILD.md](BUILD.md) for prerequisites and instructions. The Windows client uses C# and WPF. The Android client uses Java and Android's media APIs.
