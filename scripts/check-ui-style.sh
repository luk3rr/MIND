#!/bin/sh
# Filename: check-ui-style.sh
# Created on: December 3, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Fails when a screen steps out of the style guide (docs/guides/style-guide.md): a control of Material that the app
# has its own version of, a color written outside the theme, a way back that is not the BackLink, or a button that
# may not hold its label.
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
# A button is as large as its label needs, and the letters of each device differ: it is given no fixed size.
if ! find commonMain androidMain desktopMain -name '*.kt' -path '*/ui/*' ! -path '*/ui/controls/*' -exec awk '
  FNR == 1 { depth = 0 }
  depth == 0 && match($0, /(^|[^A-Za-z])(Button|OutlinedButton|TextButton|DangerButton)\(/) {
    rest = substr($0, RSTART); where = FILENAME ":" FNR; call = ""; inside = 1
  }
  inside {
    text = call == "" ? rest : $0
    call = call text
    depth += gsub(/\(/, "(", text) - gsub(/\)/, ")", text)
    if (depth <= 0) {
      if (call ~ /\.(width|height|size|requiredWidth|requiredHeight|requiredSize)\(/) { print where; bad = 1 }
      inside = 0; depth = 0
    }
  }
  END { exit bad }
' {} +; then
  echo "A button has no fixed size: it follows its label, at any size of the letters (see the style guide)." >&2
  status=1
fi

# The buttons of a row go in an actionColumn, which is never narrower than they are.
if grep -rnE -A3 'TableColumn(<[A-Za-z]+>)?\("",' commonMain androidMain desktopMain | grep -E '(Button|ActionMenu)\('; then
  echo "The column of the buttons of a row is an actionColumn (see the style guide)." >&2
  status=1
fi
exit $status
