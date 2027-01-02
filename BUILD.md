# Building Lost

Run these commands from the repository root. The project contains the icon and all app sources. No audio is needed.

## Windows

On Windows with the .NET Framework 4.8 Developer Pack, run `windows\build.cmd`. Open `windows\build\Lost.exe`.

For the standalone tests, use Command Prompt after building.

```bat
set CSC=%SystemRoot%\Microsoft.NET\Framework\v4.0.30319\csc.exe
for %T in (Empty PlaylistsCheck CheckFit GlassCheck KineticsCheck) do ("%CSC%" /out:windows\build\%T.exe windows\Catalog.cs windows\Playlists.cs windows\Fit.cs windows\Glass.cs windows\Kinetics.cs tests\%T.cs && windows\build\%T.exe)
```

## Android

On Linux, install JDK 21, zip, Android SDK Platform 34 and Android SDK Build Tools 35.0.0. Set ANDROID_HOME to the SDK directory.

```sh
bash android/build.sh
mkdir -p android/build/test
javac -d android/build/test android/src/{Queue,Playlists,Glass,Kinetics}.java tests/*.java
for test in Empty PlaylistsCheck GlassCheck KineticsCheck; do
  java -cp android/build/test app.lost.offline.$test || exit 1
done
```

The script writes `android/build/Lost.apk`. By default it creates a temporary debug key for a local build. For repeat installations, set LOST_KEYSTORE and LOST_PASSWORD_FILE to absolute paths outside the project, using a single-key keystore and its matching password file. Use the original signing key for public updates. Keep both files out of source control.

The optional UI tests in `tests/ui` use JUnit 4.13.2 and Robolectric 4.14.1 with Android 15 native graphics. Supply the compiled resources, manifest and generated R class from the app build. On Java 21, pass `--add-opens=java.base/java.io=ALL-UNNAMED` to the test JVM. The tests use simulated media. FirstRunTest checks the empty app and first import. UpdateTest and MotionTest create temporary data in the test process.

## Release checks

Check both sets of tests, confirm that a clean installation has no songs, and verify playback and upgrades on each target platform. Inspect the release package for unintended assets. Verify the APK signature and compare it with the previous public certificate. Publish Lost.exe, Lost.apk and SHA256SUMS.txt from the same source revision.
