#!/usr/bin/env zsh
set -euo pipefail

cd /home/fahad/Music/password-manager

if [[ ! -d out ]] || [[ -z "$(find out -name '*.class' -print -quit 2>/dev/null)" ]]; then
  echo "Compiling SecureX..."
  mkdir -p out
  javac --module-path /usr/share/openjfx/lib --add-modules javafx.controls -d out $(find src -name '*.java')
fi

err_file="$(mktemp)"
set +e
java --module-path /usr/share/openjfx/lib --add-modules javafx.controls -cp out app.SecureXApp 2>"$err_file"
exit_code=$?
set -e

if [[ $exit_code -ne 0 ]]; then
  if grep -q "Unable to open DISPLAY" "$err_file"; then
    echo "SecureX needs a working desktop GUI (DISPLAY). Run this from your normal desktop terminal."
    rm -f "$err_file"
    exit 1
  fi
  cat "$err_file" >&2
  rm -f "$err_file"
  exit $exit_code
fi

rm -f "$err_file"
