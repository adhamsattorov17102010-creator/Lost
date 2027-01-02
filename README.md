<p align="center"><img src="android/res/drawable-nodpi/icon.png" alt="Lost" width="88"></p>
<h1 align="center">Lost</h1>
<p align="center">An offline music player for Windows and Android.</p>

Start with an empty playlist and choose **Add songs** to import music from your device. Lost keeps a local copy of each import in its original format. There are no bundled songs, accounts, ads or streaming services.

## Download

| Platform | Download | Requirements |
| --- | --- | --- |
| Windows | [Lost.exe](https://github.com/adhamsattorov17102010-creator/Lost/releases/latest/download/Lost.exe) | Windows 10 or 11 with .NET Framework 4.8. The portable executable is unsigned. |
| Android | [Lost.apk](https://github.com/adhamsattorov17102010-creator/Lost/releases/latest/download/Lost.apk) | Android 8 or later. The floating player needs permission to display over other apps. |

[Latest release and checksums](https://github.com/adhamsattorov17102010-creator/Lost/releases/latest) · [Release notes](RELEASE.md) · [Build and test](BUILD.md)

Close Lost before replacing the executable on Windows. On Android, install the APK over your existing copy to preserve local data.

## Playlists

Press **+** to create a playlist. Use **Add songs** to import files or select several tracks from other playlists. Reusing a song shares the original local copy while each playlist has its own names and order.

Switch tabs while a song plays. Playback stays with its playlist until you choose a different song. Select the current song title to return to the playing track. Turn on **Loop** to repeat the playing playlist in order.

| Action | Windows | Android |
| --- | --- | --- |
| Switch playlists | Click a tab or press Ctrl+Tab | Swipe across the tabs and tap one |
| Rename or archive a playlist | Right-click a tab | Hold a tab |
| Restore an archived playlist | **••• → Playlists** | **••• → Playlists** |
| Play or pause | Click the current song or press Space | Tap the current song or the play button |
| Reorder, rename, remove or add to another playlist | Right-click or hold a song | Hold a song |
| Restore a removed song | **••• → Removed songs** | **••• → Removed songs** |
| Open the floating player | **Mini** or Esc | **Mini** |
| Minimize normally | Minus button | Back or **••• → Minimize to background** |
| Toggle compact view | Ctrl+M | Use the floating player |

## Controls and appearance

- Drag the timeline grip to seek. The wave shows elapsed time and stops moving when paused. It is decorative and does not measure audio amplitude.
- Use the Windows scrollbar thumb to position the list or click the track to jump.
- The three-dot menu includes themes, transparency and motion settings. **Reduce motion** follows the system or can be kept on. It removes extra animation while preserving tap feedback.
- Drag the floating player to move it. Tap when still to restore Lost. On Windows, drag an edge to resize and right-click to reset. On Android, hold and drag to resize, or hold and release to reset.

## Storage and privacy

Windows stores playlists and music in `%LOCALAPPDATA%\LostPublic`. Android uses private app storage. Data stays on the device. Removing a song or archiving a playlist keeps the local files available for restoration. Keep your original music backed up separately.

Playback uses the operating system's audio support. The Android app requests no internet permission. Its media service and wake lock support background playback.
