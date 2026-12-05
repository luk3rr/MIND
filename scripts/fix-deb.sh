#!/bin/sh
# Filename: fix-deb.sh
# Created on: December 5, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Completes the .deb that jpackage wrote, which has no setting for these: the menu entry declares the class of the
# window, so the desktop shows the icon of the app for the running window, and the copyright file names the license.
# Usage: fix-deb.sh <folder with the .deb> <window class>
set -eu

folder=$1
window_class=$2

for deb in "$folder"/*.deb; do
  work=$(mktemp -d)
  dpkg-deb -R "$deb" "$work/root"
  entry=$(find "$work/root/opt/mind/lib" -maxdepth 1 -name '*.desktop')
  grep -q '^StartupWMClass=' "$entry" || printf 'StartupWMClass=%s\n' "$window_class" >>"$entry"
  sed -i 's/^Name=.*/Name=MIND/' "$entry"
  sed -i 's|^License: Unknown$|License: AGPL-3.0-or-later\n See /opt/mind/lib/app/resources/legal for the license and the third-party notices.|' \
    "$work/root/opt/mind/share/doc/copyright"
  dpkg-deb --root-owner-group -Zxz -b "$work/root" "$deb" >/dev/null
  rm -rf "$work"
done
