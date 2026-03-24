param(
    [ValidateSet("app-image", "msi")]
    [string]$Type = "app-image"
)

$ErrorActionPreference = "Stop"

function Get-WixVersion {
    param(
        [string]$WixPath
    )

    $versionOutput = & $WixPath --version 2>$null
    if (-not $versionOutput) {
        return $null
    }

    if ($versionOutput -match '(\d+\.\d+\.\d+)') {
        return $Matches[1]
    }

    return $null
}

function Test-WixExtensionInstalled {
    param(
        [string]$WixPath,
        [string]$ExtensionId
    )

    $listOutput = & $WixPath extension list -g 2>$null
    if (-not $listOutput) {
        return $false
    }

    return $listOutput | Select-String -SimpleMatch $ExtensionId -Quiet
}

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $projectRoot

$appName = "SafeP2P"
$appVersion = "1.0.0"
$mainJar = "p2p-chat-1.0-SNAPSHOT.jar"
$installerInput = Join-Path $projectRoot "target\installer\input"
$installerOutput = Join-Path $projectRoot "target\installer"
$appImageOutput = Join-Path $installerOutput $appName

$jpackageCommand = if ($env:JAVA_HOME) {
    Join-Path $env:JAVA_HOME "bin\jpackage.exe"
} else {
    "jpackage"
}

if ($jpackageCommand -ne "jpackage" -and -not (Test-Path $jpackageCommand)) {
    throw "jpackage was not found under JAVA_HOME. Install a full JDK 17+ or update JAVA_HOME."
}

if ($jpackageCommand -eq "jpackage") {
    $commandLookup = Get-Command jpackage -ErrorAction SilentlyContinue
    if (-not $commandLookup) {
        throw "jpackage is not available on PATH. Install a full JDK 17+ that includes jpackage or set JAVA_HOME correctly."
    }
}

if ($Type -eq "msi") {
    $hasWixV3 = (Get-Command candle.exe -ErrorAction SilentlyContinue) -and (Get-Command light.exe -ErrorAction SilentlyContinue)
    $hasWixModern = Get-Command wix.exe -ErrorAction SilentlyContinue
    if (-not $hasWixV3 -and -not $hasWixModern) {
        throw "MSI packaging requires WiX Toolset. Install WiX v3 (candle.exe + light.exe) or WiX v4/v5 (wix.exe), add it to PATH, then rerun the command."
    }

    if ($hasWixModern) {
        $wixVersion = Get-WixVersion -WixPath $hasWixModern.Source
        if ($wixVersion -and -not (Test-WixExtensionInstalled -WixPath $hasWixModern.Source -ExtensionId "WixToolset.Util.wixext")) {
            throw "This WiX installation is missing the WixToolset.Util.wixext extension required by jpackage MSI builds. Run 'wix.exe extension add -g WixToolset.Util.wixext/$wixVersion' and rerun the command."
        }
    }
}

mvn -DskipTests package

New-Item -ItemType Directory -Force -Path $installerInput | Out-Null
Copy-Item (Join-Path $projectRoot "target\$mainJar") $installerInput -Force

if (Test-Path $appImageOutput) {
    Remove-Item $appImageOutput -Recurse -Force
}

$arguments = @(
    "--type", $Type,
    "--name", $appName,
    "--app-version", $appVersion,
    "--vendor", "SafeP2P Project",
    "--input", $installerInput,
    "--dest", $installerOutput,
    "--main-jar", $mainJar,
    "--main-class", "p2p.chat.Main",
    "--java-options", "-Dfile.encoding=UTF-8",
    "--java-options", "--module-path=`$APPDIR",
    "--java-options", "--add-modules=javafx.controls,javafx.fxml",
    "--java-options", "--enable-native-access=javafx.graphics,org.xerial.sqlitejdbc"
)

if ($Type -eq "msi") {
    $arguments += @(
        "--win-menu",
        "--win-menu-group", $appName,
        "--win-shortcut"
    )
}

& $jpackageCommand @arguments

if ($LASTEXITCODE -ne 0) {
    throw "jpackage failed with exit code $LASTEXITCODE"
}

Write-Host "Installer output created in $installerOutput"