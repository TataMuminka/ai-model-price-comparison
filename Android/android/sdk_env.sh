#!/usr/bin/env bash
# Wspolne wykrywanie Android SDK i JDK. Plik jest source'owany, nie uruchamiany.
#
# Kolejnosc wyszukiwania SDK:
#   1. ANDROID_HOME
#   2. ANDROID_SDK_ROOT
#   3. typowe miejsca instalacji (Android Studio, ~/opt, systemowe)
#
# Kolejnosc wyszukiwania JDK:
#   1. JAVA_HOME
#   2. typowe miejsca instalacji (~/opt/jdk-*, ~/.jdks, jbr z Android Studio,
#      /usr/lib/jvm). Preferowane JDK 17, potem 21, potem najnowsze >= 17.
#
# Funkcje zwracaja sciezke na stdout i kod 0, albo kod 1 gdy nic nie znajda.

find_android_sdk() {
  local candidate
  for candidate in \
    "${ANDROID_HOME:-}" \
    "${ANDROID_SDK_ROOT:-}" \
    "${HOME:-}/Android/Sdk" \
    "${HOME:-}/opt/android-sdk" \
    "${HOME:-}/android-sdk" \
    "${HOME:-}/.local/share/android-sdk" \
    "/usr/lib/android-sdk" \
    "/opt/android-sdk"; do
    [ -n "$candidate" ] || continue
    if [ -d "$candidate/build-tools" ] || [ -d "$candidate/platforms" ]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  return 1
}

find_build_tools() {
  local sdk="$1" dir
  [ -d "$sdk/build-tools" ] || return 1
  while IFS= read -r -d '' dir; do
    if [ -x "$dir/aapt2" ] && [ -x "$dir/d8" ] \
      && [ -x "$dir/zipalign" ] && [ -x "$dir/apksigner" ]; then
      printf '%s\n' "$dir"
      return 0
    fi
  done < <(find "$sdk/build-tools" -mindepth 1 -maxdepth 1 -type d -print0 2>/dev/null \
    | sort -z -V -r)
  return 1
}

find_platform() {
  local sdk="$1" dir
  [ -d "$sdk/platforms" ] || return 1
  while IFS= read -r -d '' dir; do
    if [ -f "$dir/android.jar" ]; then
      printf '%s\n' "$dir/android.jar"
      return 0
    fi
  done < <(find "$sdk/platforms" -mindepth 1 -maxdepth 1 -type d -name 'android-*' -print0 2>/dev/null \
    | sort -z -V -r)
  return 1
}

# Glowna wersja javac w danym katalogu JDK (np. 17 dla javac 17.0.21).
jdk_major() {
  local javac="$1/bin/javac"
  [ -x "$javac" ] || return 1
  "$javac" -version 2>&1 \
    | awk 'NR == 1 { v = $2; sub(/^1\./, "", v); split(v, a, "."); print a[1]; exit }'
}

find_jdk() {
  local candidate major best17="" best21="" bestany="" bestany_major=0
  local -a candidates=()

  [ -n "${JAVA_HOME:-}" ] && candidates+=("$JAVA_HOME")
  for candidate in \
    "${HOME:-}/opt/jdk-"* \
    "${HOME:-}/opt/jdk1."* \
    "${HOME:-}/.jdks/"* \
    "${HOME:-}/android-studio/jbr" \
    "${HOME:-}/opt/android-studio/jbr" \
    "/opt/android-studio/jbr" \
    "/usr/lib/jvm/"*; do
    [ -d "$candidate" ] && candidates+=("$candidate")
  done

  for candidate in "${candidates[@]}"; do
    major="$(jdk_major "$candidate")" || continue
    [ -n "$major" ] || continue
    [ "$major" -ge 17 ] 2>/dev/null || continue
    case "$major" in
      17) [ -n "$best17" ] || best17="$candidate" ;;
      21) [ -n "$best21" ] || best21="$candidate" ;;
    esac
    if [ "$major" -gt "$bestany_major" ]; then
      bestany="$candidate"
      bestany_major="$major"
    fi
  done

  for candidate in "$best17" "$best21" "$bestany"; do
    if [ -n "$candidate" ]; then
      printf '%s\n' "$candidate"
      return 0
    fi
  done
  return 1
}

# Ustawia JAVA_HOME i dopisuje jego bin/ do PATH. Kod 1, gdy nie ma JDK.
use_jdk() {
  local jdk
  if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
    jdk="$JAVA_HOME"
  elif ! jdk="$(find_jdk)"; then
    return 1
  fi
  export JAVA_HOME="$jdk"
  case ":$PATH:" in
    *":$JAVA_HOME/bin:"*) ;;
    *) PATH="$JAVA_HOME/bin:$PATH" ;;
  esac
  export PATH
  return 0
}
