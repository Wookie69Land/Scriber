param(
    [int]$Count = 2,
    [int]$StartPort = 12345,
    [string]$MavenCommand = "mvn"
)

if ($Count -lt 1) {
    throw "Count must be at least 1."
}

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path

for ($index = 0; $index -lt $Count; $index++) {
    $port = $StartPort + $index
    $windowTitle = "SafeP2P $port"
    $command = "Set-Location -LiteralPath '$projectRoot'; $MavenCommand exec:java `"-Dexec.args=$port`""

    Start-Process powershell -ArgumentList @(
        "-NoExit",
        "-Command",
        "$Host.UI.RawUI.WindowTitle = '$windowTitle'; $command"
    ) | Out-Null
}

Write-Host "Started $Count instance(s) on ports $StartPort..$($StartPort + $Count - 1)."