@echo off
setlocal
cd /d "%~dp0"
set "FX=%ProgramFiles(x86)%\Reference Assemblies\Microsoft\Framework\.NETFramework\v4.8"
set "CSC=%SystemRoot%\Microsoft.NET\Framework\v4.0.30319\csc.exe"
if not exist "%FX%\PresentationCore.dll" (
  echo Install the .NET Framework 4.8 Developer Pack.
  exit /b 1
)
if not exist build mkdir build
"%CSC%" /nologo /target:winexe /optimize+ /noconfig /nostdlib /lib:"%FX%" /r:mscorlib.dll,System.dll,System.Core.dll,System.Xml.dll,WindowsBase.dll,PresentationCore.dll,PresentationFramework.dll,System.Xaml.dll /win32icon:lost.ico /resource:..\android\res\drawable-nodpi\icon.png,icon /out:build\Lost.exe Lost.cs Catalog.cs Playlists.cs Fit.cs Glass.cs Kinetics.cs Motion.cs
