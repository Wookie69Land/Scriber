param(
    [string]$ArchiveName = "SafeP2P-submission.zip"
)

$ErrorActionPreference = "Stop"

Add-Type -AssemblyName System.IO.Compression.FileSystem

$projectRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
Set-Location $projectRoot

$targetDir = Join-Path $projectRoot "target"
$submissionRoot = Join-Path $targetDir "submission"
$submissionDir = Join-Path $submissionRoot "SafeP2P-submission"
$archivePath = Join-Path $submissionRoot $ArchiveName
$jarPath = Join-Path $targetDir "p2p-chat-1.0-SNAPSHOT.jar"
$classesPath = Join-Path $targetDir "classes"
$javadocCandidates = @(
    (Join-Path $targetDir "site\apidocs"),
    (Join-Path $targetDir "reports\apidocs")
)

if (Test-Path $submissionRoot) {
    Remove-Item $submissionRoot -Recurse -Force
}

New-Item -ItemType Directory -Path $submissionDir | Out-Null

mvn clean package javadoc:javadoc

if (-not (Test-Path $jarPath)) {
    throw "Nie znaleziono pliku JAR po buildzie: $jarPath"
}

if (-not (Test-Path $classesPath)) {
    throw "Nie znaleziono katalogu classes po buildzie: $classesPath"
}

$javadocPath = $javadocCandidates | Where-Object { Test-Path $_ } | Select-Object -First 1

if (-not $javadocPath) {
    throw "Nie znaleziono katalogu JAVADOC w żadnej z oczekiwanych lokalizacji: $($javadocCandidates -join ', ')"
}

Copy-Item (Join-Path $projectRoot "src") (Join-Path $submissionDir "src") -Recurse
Copy-Item $jarPath (Join-Path $submissionDir "p2p-chat-1.0-SNAPSHOT.jar")
Copy-Item $classesPath (Join-Path $submissionDir "classes") -Recurse
Copy-Item $javadocPath (Join-Path $submissionDir "javadoc") -Recurse

$optionalFiles = @(
    "pom.xml",
    "README.md",
    "RUN.txt",
    "TEST.md",
    "TEST_RUN.txt",
    "PACKAGE.md"
)

foreach ($file in $optionalFiles) {
    $sourcePath = Join-Path $projectRoot $file
    if (Test-Path $sourcePath) {
        Copy-Item $sourcePath (Join-Path $submissionDir $file)
    }
}

if (Test-Path $archivePath) {
    Remove-Item $archivePath -Force
}

[System.IO.Compression.ZipFile]::CreateFromDirectory($submissionDir, $archivePath)

Write-Host "Gotowe archiwum do oddania: $archivePath"