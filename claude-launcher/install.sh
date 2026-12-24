#!/usr/bin/env bash
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

IMAGE_NAME="localhost/launchbox/claude:latest"
GATEWAY_IMAGE_NAME="localhost/launchbox/gateway:latest"
MAIN_CLASS="com.caffeinatedbinaries.launchparty.launchbox.LaunchBoxMain"
APP_NAME="claude"

INSTALL_BIN_DIR="${HOME}/.local/bin"
INSTALL_APP_BASE="${HOME}/.local/share/claude-launcher"
INSTALL_APP_DIR="${INSTALL_APP_BASE}/${APP_NAME}"
INSTALL_LINK="${INSTALL_BIN_DIR}/${APP_NAME}"
LAUNCHBOX_DIR="${HOME}/.launchparty-${APP_NAME}"
CONFIG_FILE="${LAUNCHBOX_DIR}/config.toml"
CLAUDE_CONFIG_DIR="${LAUNCHBOX_DIR}/home/.claude"

for cmd in podman mvn; do
  if ! command -v "${cmd}" >/dev/null 2>&1; then
    echo "Error: required command '${cmd}' not found in PATH." >&2
    exit 1
  fi
done

if [[ -n "${JAVA_HOME:-}" && -x "${JAVA_HOME}/bin/jpackage" ]]; then
  JPACKAGE="${JAVA_HOME}/bin/jpackage"
elif command -v jpackage >/dev/null 2>&1; then
  JPACKAGE="$(command -v jpackage)"
else
  echo "Error: 'jpackage' not found in JAVA_HOME or PATH." >&2
  exit 1
fi

if [[ -e "${INSTALL_LINK}" || -L "${INSTALL_LINK}" ]]; then
  EXISTING_TARGET=""
  if [[ -L "${INSTALL_LINK}" ]]; then
    EXISTING_TARGET="$(readlink -f "${INSTALL_LINK}" 2>/dev/null || true)"
  fi
  EXPECTED_TARGET="${INSTALL_APP_DIR}/bin/${APP_NAME}"
  if [[ "${EXISTING_TARGET}" != "${EXPECTED_TARGET}" ]]; then
    echo "Error: existing '${APP_NAME}' found at ${INSTALL_LINK} (not managed by claude-launcher)." >&2
    echo "Move it to another location (e.g. ~/.local/share/claude-host/claude) and set '[host] binary' in ~/.launchparty-claude/config.toml to use it with '--no-sandbox --'." >&2
    exit 1
  fi
fi

echo "Building container image (${IMAGE_NAME})..."
podman build -f "${SCRIPT_DIR}/assets/Containerfile" -t "${IMAGE_NAME}" "${SCRIPT_DIR}"

echo "Building gateway image (${GATEWAY_IMAGE_NAME})..."
podman build -f "${REPO_ROOT}/launch-box/assets/gateway/Containerfile" -t "${GATEWAY_IMAGE_NAME}" "${REPO_ROOT}/launch-box/assets/gateway"

echo "Building launch-wrapper (static musl)..."
WRAPPER_OUT="${SCRIPT_DIR}/target/launch-wrapper"
rm -rf "${WRAPPER_OUT}"
mkdir -p "${WRAPPER_OUT}"
podman build --output "type=local,dest=${WRAPPER_OUT}" -f "${REPO_ROOT}/launch-wrapper/Containerfile" "${REPO_ROOT}/launch-wrapper"
if [[ ! -f "${WRAPPER_OUT}/launch-wrapper" ]]; then
  echo "Error: launch-wrapper binary not produced at ${WRAPPER_OUT}/launch-wrapper" >&2
  exit 1
fi

echo "Building launch-box JAR..."
mvn -f "${REPO_ROOT}/pom.xml" -pl launch-box -am package

SHADED_JARS=("${REPO_ROOT}/launch-box/target"/launch-box-*.jar)
if [[ ! -f "${SHADED_JARS[0]}" ]]; then
  echo "Error: shaded JAR not found in ${REPO_ROOT}/launch-box/target" >&2
  exit 1
fi

JPACKAGE_INPUT="${SCRIPT_DIR}/target/jpackage-input"
JPACKAGE_OUT="${SCRIPT_DIR}/target/jpackage-out"
rm -rf "${JPACKAGE_INPUT}" "${JPACKAGE_OUT}"
mkdir -p "${JPACKAGE_INPUT}" "${JPACKAGE_OUT}"
cp "${SHADED_JARS[0]}" "${JPACKAGE_INPUT}/launch-box.jar"
cp "${WRAPPER_OUT}/launch-wrapper" "${JPACKAGE_INPUT}/launch-wrapper"

echo "Packaging native launcher with jpackage..."
"${JPACKAGE}" \
  --type app-image \
  --name "${APP_NAME}" \
  --input "${JPACKAGE_INPUT}" \
  --main-jar launch-box.jar \
  --main-class "${MAIN_CLASS}" \
  --add-modules java.base \
  --java-options "-XX:TieredStopAtLevel=1" \
  --java-options "-Dlaunchbox.name=${APP_NAME}" \
  --dest "${JPACKAGE_OUT}"

echo "Installing launcher to ${INSTALL_APP_DIR}..."
mkdir -p "${INSTALL_APP_BASE}" "${INSTALL_BIN_DIR}" "${CLAUDE_CONFIG_DIR}"
rm -rf "${INSTALL_APP_DIR}"
mv "${JPACKAGE_OUT}/${APP_NAME}" "${INSTALL_APP_DIR}"
chmod 0755 "${INSTALL_APP_DIR}/lib/app/launch-wrapper"

echo "Generating Leyden AOT cache..."
APP_CFG="${INSTALL_APP_DIR}/lib/app/${APP_NAME}.cfg"
APP_CFG_BASE="$(cat "${APP_CFG}")"

# Step 1: record AOT configuration via the packaged launcher
printf '%s\njava-options=-XX:AOTMode=record\njava-options=-XX:AOTConfiguration=$APPDIR/claude-launcher.aot.config\n' "${APP_CFG_BASE}" > "${APP_CFG}"
"${INSTALL_APP_DIR}/bin/${APP_NAME}" --train-aot --

# Step 2: assemble AOT cache from the recorded configuration
printf '%s\njava-options=-XX:AOTMode=create\njava-options=-XX:AOTConfiguration=$APPDIR/claude-launcher.aot.config\njava-options=-XX:AOTCache=$APPDIR/claude-launcher.aot\n' "${APP_CFG_BASE}" > "${APP_CFG}"
"${INSTALL_APP_DIR}/bin/${APP_NAME}"
rm -f "${INSTALL_APP_DIR}/lib/app/claude-launcher.aot.config"

if [[ ! -f "${INSTALL_APP_DIR}/lib/app/claude-launcher.aot" ]]; then
  echo "Error: Leyden AOT cache was not generated at ${INSTALL_APP_DIR}/lib/app/claude-launcher.aot" >&2
  exit 1
fi

# Final config: use the generated AOT cache
printf '%s\njava-options=-XX:AOTCache=$APPDIR/claude-launcher.aot\n' "${APP_CFG_BASE}" > "${APP_CFG}"

ln -sfn "${INSTALL_APP_DIR}/bin/${APP_NAME}" "${INSTALL_LINK}"
install -m 0644 "${SCRIPT_DIR}/assets/CLAUDE.md" "${CLAUDE_CONFIG_DIR}/CLAUDE.md"
if [[ ! -f "${CONFIG_FILE}" ]]; then
  install -m 0644 "${SCRIPT_DIR}/assets/default-config.toml" "${CONFIG_FILE}"
  echo "Created default config at ${CONFIG_FILE}"
fi

echo "Done! Installed claude launcher at ${INSTALL_LINK} -> ${INSTALL_APP_DIR}/bin/${APP_NAME}"
if [[ ":${PATH}:" != *":${INSTALL_BIN_DIR}:"* ]]; then
  echo "Note: ${INSTALL_BIN_DIR} is not currently in your PATH."
fi

MIN_PODMAN_ISOLATION_VERSION="5.2.0"
PODMAN_VERSION="$(podman --version | awk '{print $3}' | sed 's/[^0-9.].*$//')"
if [[ -n "${PODMAN_VERSION}" ]] && [[ "$(printf '%s\n%s\n' "${MIN_PODMAN_ISOLATION_VERSION}" "${PODMAN_VERSION}" | sort -V | head -n1)" != "${MIN_PODMAN_ISOLATION_VERSION}" ]]; then
  echo "Warning: podman version (${PODMAN_VERSION}) is too old to use kernel isolation because of missing runtimes_flags support (requires Podman >= ${MIN_PODMAN_ISOLATION_VERSION})." >&2
fi

if [[ ! -e /dev/kvm ]]; then
  echo "Warning: /dev/kvm not found — KVM configuration is required to use kernel isolation (enable hardware virtualization; on WSL, set nestedVirtualization=true in %UserProfile%\\.wslconfig and run 'wsl --shutdown')." >&2
elif [[ ! -r /dev/kvm || ! -w /dev/kvm ]]; then
  echo "Warning: /dev/kvm is not accessible — KVM configuration is required to use kernel isolation; please run 'sudo usermod -aG kvm ${USER}' and re-login (or run 'wsl --shutdown')." >&2
fi

if ! command -v runsc >/dev/null 2>&1; then
  echo "Warning: 'runsc' (gVisor) not found — required to use kernel isolation. Install from gVisor's apt repo:" >&2
  echo "  curl -fsSL https://gvisor.dev/archive.key | sudo gpg --dearmor -o /usr/share/keyrings/gvisor-archive-keyring.gpg" >&2
  echo "  echo \"deb [arch=\$(dpkg --print-architecture) signed-by=/usr/share/keyrings/gvisor-archive-keyring.gpg] https://storage.googleapis.com/gvisor/releases release main\" | sudo tee /etc/apt/sources.list.d/gvisor.list > /dev/null" >&2
  echo "  sudo apt update && sudo apt install -y runsc" >&2
fi
