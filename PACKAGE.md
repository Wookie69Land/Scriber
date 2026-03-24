# Packaging Guide

This project now prepares installer input files for `jpackage`.

## Current Packaging Direction

The chosen standalone-distribution approach is native packaging with `jpackage`.

That means:

- Windows builds should be produced on Windows
- Linux builds should be produced on Linux
- macOS builds should be produced on macOS

Each target platform should generate its own native package.

## Prerequisites

- JDK 17 or newer
- Maven
- a JDK distribution that includes `jpackage`

Check availability:

```powershell
jpackage --help
```

If that command fails, install a full JDK and ensure `JAVA_HOME` points to it.

## Prepared Build Inputs

Running:

```powershell
mvn -DskipTests clean package
```

now prepares:

- the main application jar in `target/`
- runtime dependency jars in `target/installer/input/`

The packaging scripts then copy the main jar into the same input folder and call `jpackage`.

The launcher is configured to:

- use the packaged `app/` directory as the JavaFX module path
- add `javafx.controls` and `javafx.fxml`
- enable native access for JavaFX graphics and SQLite native loading

## Windows

Windows installer builds need one extra tool in addition to `jpackage`:

- WiX Toolset

`app-image` does not require WiX, but `msi` does.

You need one of these on `PATH`:

- WiX v3: `candle.exe` and `light.exe`
- WiX v4/v5: `wix.exe`

If you use WiX v6, `jpackage` also expects the Util extension to be installed:

```powershell
wix.exe extension add -g WixToolset.Util.wixext/6.0.2
```

More generally, match the extension version to your installed WiX version:

```powershell
wix.exe --version
wix.exe extension add -g WixToolset.Util.wixext/<matching-version>
```

If WiX is missing, `jpackage` reports errors such as:

- `Can not find WiX tools`
- `Invalid or unsupported type: [msi]`

If WiX is present but the extension is missing, the verbose MSI build usually fails with:

- `error WIX0144: The extension 'WixToolset.Util.wixext' could not be found`

Create an application image:

```powershell
.\build-installer.ps1
```

Create an MSI installer:

```powershell
.\build-installer.ps1 -Type msi
```

The generated MSI is configured to create:

- a Start Menu entry under `SafeP2P`
- a desktop shortcut

If you need to install WiX first, use the official installer from:

- https://wixtoolset.org/

Output is written to `target/installer/`.

## Linux / macOS

Create an application image:

```bash
./build-installer.sh
```

Create a native package by passing a supported type for that platform:

```bash
./build-installer.sh deb
./build-installer.sh rpm
./build-installer.sh pkg
./build-installer.sh dmg
```

Use the package type that matches the target OS:

- Linux: `deb` or `rpm`
- macOS: `dmg` or `pkg`

Recommended defaults:

- on macOS, use `./build-installer.sh dmg` for the most typical end-user distribution format
- on macOS, use `./build-installer.sh pkg` only if you specifically want an installer package
- on Linux, use whichever of `deb` or `rpm` matches the target distribution

Do not use Linux package types on macOS, and do not use macOS package types on Linux.

The exact supported types still depend on the operating system running `jpackage`.

## Runtime Data

The app now stores mutable data in a user-specific app-data directory, which is required for installed applications.

- Windows: `%LOCALAPPDATA%/SafeP2P`
- macOS: `~/Library/Application Support/SafeP2P`
- Linux: `~/.local/share/SafeP2P`

This includes:

- SQLite databases
- persisted RSA key pairs
- received files

## Notes

- Windows MSI creation requires WiX Toolset in addition to `jpackage`.
- macOS installer creation must be done on macOS.