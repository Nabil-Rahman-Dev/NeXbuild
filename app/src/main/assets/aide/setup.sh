#!/bin/bash
# Runs inside the Ubuntu rootfs. Safe to re-run: finished steps are skipped.
set -eo pipefail
export DEBIAN_FRONTEND=noninteractive
SDK=/opt/android-sdk
DONE=/opt/.done
mkdir -p "$DONE" "$SDK" /opt/dl /root/.gradle
step() { [ -f "$DONE/$1" ] && return 1; echo "==> $1"; return 0; }
ok() { touch "$DONE/$1"; }
get() { curl -fL --retry 5 -C - -sS -o "/opt/dl/$2" "$1"; }

if step packages; then
  echo 'APT::Sandbox::User "root";' > /etc/apt/apt.conf.d/99proot
  apt-get update
  apt-get install -y --no-install-recommends openjdk-17-jdk-headless curl ca-certificates unzip xz-utils make ninja-build cmake git
  ok packages
fi
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk-arm64

if step cmdline-tools; then
  get https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip cmdline.zip
  rm -rf "$SDK/cmdline-tools"; mkdir -p "$SDK/cmdline-tools"
  unzip -q /opt/dl/cmdline.zip -d "$SDK/cmdline-tools"
  mv "$SDK/cmdline-tools/cmdline-tools" "$SDK/cmdline-tools/latest"
  rm /opt/dl/cmdline.zip; ok cmdline-tools
fi

if step sdk; then
  SM="$SDK/cmdline-tools/latest/bin/sdkmanager"
  (yes || true) | "$SM" --licenses >/dev/null
  "$SM" "platforms;android-35" "build-tools;35.0.0"
  ok sdk
fi

# Google ships x86 native tools only; overlay the community ARM64 builds.
if step arm64-tools; then
  get https://github.com/lzhiyong/termux-ndk/releases/download/android-sdk/android-sdk-aarch64.tar.xz sdk-arm64.tar.xz
  rm -rf /opt/dl/sdk-arm64; mkdir -p /opt/dl/sdk-arm64
  tar -xJf /opt/dl/sdk-arm64.tar.xz -C /opt/dl/sdk-arm64
  for tool in aapt aapt2 aidl zipalign dexdump split-select; do
    src=$(find /opt/dl/sdk-arm64 -type f -path "*build-tools*" -name "$tool" | head -n1)
    if [ -n "$src" ]; then cp "$src" "$SDK/build-tools/35.0.0/$tool"; chmod +x "$SDK/build-tools/35.0.0/$tool"; fi
  done
  adb=$(find /opt/dl/sdk-arm64 -type d -name platform-tools | head -n1)
  if [ -n "$adb" ]; then rm -rf "$SDK/platform-tools"; cp -r "$adb" "$SDK/platform-tools"; fi
  rm -rf /opt/dl/sdk-arm64 /opt/dl/sdk-arm64.tar.xz; ok arm64-tools
fi

if step ndk; then
  get https://github.com/lzhiyong/termux-ndk/releases/download/android-ndk/android-ndk-r30-aarch64.tar.xz ndk.tar.xz
  rm -rf /opt/dl/ndk "$SDK/ndk"; mkdir -p /opt/dl/ndk "$SDK/ndk"
  tar -xJf /opt/dl/ndk.tar.xz -C /opt/dl/ndk
  props=$(find /opt/dl/ndk -maxdepth 3 -name source.properties | head -n1)
  [ -n "$props" ] || { echo "NDK archive layout not recognised"; exit 1; }
  version=$(sed -n 's/^Pkg.Revision *= *//p' "$props")
  mv "$(dirname "$props")" "$SDK/ndk/$version"
  rm -rf /opt/dl/ndk /opt/dl/ndk.tar.xz; ok ndk
fi

if step gradle; then
  get https://services.gradle.org/distributions/gradle-8.10.2-bin.zip gradle.zip
  rm -rf /opt/gradle-8.10.2; unzip -q /opt/dl/gradle.zip -d /opt
  rm /opt/dl/gradle.zip; ok gradle
fi

/opt/aapt2 version
cat > /root/.gradle/gradle.properties <<PROPS
android.aapt2FromMavenOverride=/opt/aapt2
org.gradle.jvmargs=-Xmx1536m -Dfile.encoding=UTF-8
org.gradle.daemon=false
org.gradle.workers.max=2
PROPS
touch /opt/.ready
echo "==> Environment ready"
