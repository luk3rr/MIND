#!/bin/sh
# Filename: check-headers.sh
# Created on: December 3, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Fails when a tracked source file has no Filename/Created on/Author header.
set -eu

cd "$(git rev-parse --show-toplevel)"

status=0
for file in $(git ls-files '*.kt' '*.kts' '*.sh'); do
  head=$(head -n 12 "$file")
  for token in 'Filename:' 'Created on:' 'Author:'; do
    case "$head" in
      *"$token"*) ;;
      *)
        echo "Missing '$token' in the header of $file" >&2
        status=1
        ;;
    esac
  done
done
exit $status
