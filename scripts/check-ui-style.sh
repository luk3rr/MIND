#!/bin/sh
# Filename: check-ui-style.sh
# Created on: December 3, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Fails when a screen steps out of the style guide (docs/guides/style-guide.md): a control of Material that the app
# has its own version of, or a color written outside the theme.
set -eu

cd "$(git rev-parse --show-toplevel)/kmp/ui/src"

wrapped='Button|OutlinedButton|TextButton|ElevatedButton|FilledTonalButton|Card|OutlinedCard|ElevatedCard|TextField|OutlinedTextField'
status=0

if grep -rnE "^import androidx\.compose\.material3\.($wrapped)\$" commonMain androidMain desktopMain |
  grep -v '/ui/controls/'; then
  echo "Use the controls of com.luk3rr.mind.ui.controls instead of the ones of Material (see the style guide)." >&2
  status=1
fi

if grep -rnE 'Color\(0x' commonMain androidMain desktopMain | grep -v '/ui/theme/'; then
  echo "Colors belong to the palette in ui/theme (see the style guide)." >&2
  status=1
fi
exit $status
