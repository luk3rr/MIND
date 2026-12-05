#!/bin/sh
# Filename: test-times.sh
# Created on: December 5, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Prints how long the desktop tests of each module took, with its slowest test classes and tests, from the
# reports of the last run.
set -eu

cd "$(git rev-parse --show-toplevel)"

# "seconds name" for each element $1 of the reports read from the input.
timed() {
  sed -n "s/.*<$1 name=\"\([^\"]*\)\".* time=\"\([0-9.]*\)\".*/\2 \1/p"
}

for module in core data ui; do
  reports="$module/build/test-results/desktopTest"
  ls "$reports"/*.xml > /dev/null 2>&1 || continue
  cat "$reports"/*.xml | timed testsuite |
    awk -v module="$module" '{ total += $1 } END { printf "%s: %d classes, %.1f s\n", module, NR, total }'
  echo "  slowest classes (s):"
  cat "$reports"/*.xml | timed testsuite | sort -rn | head -n 10 | sed 's/^/    /'
  echo "  slowest tests (s):"
  cat "$reports"/*.xml | timed testcase | sort -rn | head -n 10 | sed 's/^/    /'
done
