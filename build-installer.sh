#!/usr/bin/env bash
set -euo pipefail

TYPE="${1:-app-image}"
PROJECT_ROOT="$(cd "$(dirname "$0")" && pwd)"
APP_NAME="SafeP2P"
APP_VERSION="1.0.0"
MAIN_JAR="p2p-chat-1.0-SNAPSHOT.jar"
INSTALLER_INPUT="$PROJECT_ROOT/target/installer/input"
INSTALLER_OUTPUT="$PROJECT_ROOT/target/installer"
APP_IMAGE_OUTPUT="$INSTALLER_OUTPUT/$APP_NAME"

if [[ -n "${JAVA_HOME:-}" && -x "$JAVA_HOME/bin/jpackage" ]]; then
  JPACKAGE_CMD="$JAVA_HOME/bin/jpackage"
elif command -v jpackage >/dev/null 2>&1; then
  JPACKAGE_CMD="jpackage"
else
  echo "jpackage is not available. Install a full JDK 17+ or set JAVA_HOME correctly." >&2
  exit 1
fi

cd "$PROJECT_ROOT"
mvn -DskipTests package

mkdir -p "$INSTALLER_INPUT"
cp "$PROJECT_ROOT/target/$MAIN_JAR" "$INSTALLER_INPUT/"

if [[ -e "$APP_IMAGE_OUTPUT" ]]; then
  rm -rf "$APP_IMAGE_OUTPUT"
fi

"$JPACKAGE_CMD" \
  --type "$TYPE" \
  --name "$APP_NAME" \
  --app-version "$APP_VERSION" \
  --vendor "SafeP2P Project" \
  --input "$INSTALLER_INPUT" \
  --dest "$INSTALLER_OUTPUT" \
  --main-jar "$MAIN_JAR" \
  --main-class p2p.chat.Main \
  --java-options "-Dfile.encoding=UTF-8" \
  --java-options '--module-path=$APPDIR' \
  --java-options '--add-modules=javafx.controls,javafx.fxml' \
  --java-options '--enable-native-access=javafx.graphics,org.xerial.sqlitejdbc'

if [[ $? -ne 0 ]]; then
  echo "jpackage failed" >&2
  exit 1
fi

echo "Installer output created in $INSTALLER_OUTPUT"