#!/bin/sh
# Filename: check-ui-style.sh
# Created on: December 3, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Fails when a screen steps out of the style guide (docs/guides/style-guide.md): a control of Material that the app
# has its own version of, a color written outside the theme, or a way back that is not the BackLink.
set -eu

cd "$(git rev-parse --show-toplevel)/ui/src"

wrapped='Button|OutlinedButton|TextButton|ElevatedButton|FilledTonalButton|Card|OutlinedCard|ElevatedCard|TextField|OutlinedTextField'
status=0

if grep -rnE "^import androidx\.compose\.material3\.($wrapped)\$" commonMain androidMain desktopMain |
  grep -v '/ui/controls/'; then
  echo "Use the controls of com.luk3rr.mind.ui.controls instead of the ones of Material (see the style guide)." >&2
  status=1
fi

# A choice of one is a segmented control or a box of choice, and nothing of the app is marked with chips.
if grep -rnE '^import androidx\.compose\.material3\.(Elevated)?FilterChip$' commonMain androidMain desktopMain; then
  echo "Use SegmentedChoice for a short choice of one and SelectBox for a long one (see the style guide)." >&2
  status=1
fi

if grep -rnE 'Color\(0x' commonMain androidMain desktopMain | grep -v '/ui/theme/'; then
  echo "Colors belong to the palette in ui/theme (see the style guide)." >&2
  status=1
fi
if grep -rnE 'Text\("(← |Voltar("| a ))' commonMain androidMain desktopMain | grep '/ui/app/'; then
  echo "A way back is a BackLink at the top of the screen, named after where it leads (see the style guide)." >&2
  status=1
fi
exit $status
