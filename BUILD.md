# Building Lost

Run commands from the repository root unless indicated otherwise. The source includes the app icon. No audio files are required.

## Windows

Install the .NET Framework 4.8 Developer Pack on 64-bit Windows and run `windows\build.cmd`. The result is `windows\build\Lost.exe`.

To run the storage and layout checks in Command Prompt, use the following commands.

```bat
set CSC=%SystemRoot%\Microsoft.NET\Framework\v4.0.30319\csc.exe
"%CSC%" /out:windows\build\storage.exe windows\Catalog.cs tests\Empty.cs
windows\build\storage.exe
"%CSC%" /out:windows\build\layout.exe windows\Fit.cs tests\CheckFit.cs
windows\build\layout.exe
```

## Android

On Linux, install JDK 21, zip, Android SDK Platform 34 and Android SDK Build Tools 35.0.0. Set ANDROID_HOME to the SDK directory.

```sh
bash android/build.sh
mkdir -p android/build/test
javac -d android/build/test android/src/Queue.java tests/Empty.java
java -cp android/build/test app.lost.offline.Empty
```

The script produces `android/build/Lost.apk`. Local builds use a temporary debug key. For repeat installations, set LOST_KEYSTORE and LOST_PASSWORD_FILE to absolute paths outside the project for a single-key keystore and its matching password file. Use the same key for every update. Never commit these files.

## Before publishing

Run both sets of tests, check a clean launch, import a local track, exercise the controls and restart the app. Verify that the APK contains no bundled music and run `apksigner verify`. Publish only the release binaries and their SHA-256 checksums.
