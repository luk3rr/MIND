#!/usr/bin/env bash
# Filename: build-mupdf.sh
# Created on: December 31, 2026
# Author: Lucas Araújo <araujolucas@dcc.ufmg.br>
#
# Builds the Java binding of MuPDF for the desktop (the jar and the native library) from the official source, at the
# version the Android app takes from Artifex. The result is kept under build/mupdf/<version> and made only once.
# Needs git, a JDK and, on Linux, gcc and make; on Windows (Git Bash), the Visual Studio C++ tools.

set -euo pipefail

# A git hook hands down the repository it runs for, and the commands below must act on the source of MuPDF only.
# shellcheck disable=SC2046
unset $(git rev-parse --local-env-vars)

VERSION=$(sed -n 's/^mupdf = "\(.*\)"/\1/p' "$(dirname "${BASH_SOURCE[0]}")/../gradle/libs.versions.toml")
COMMIT=8ad45e92f0935d3d87f1db3f873086472a5e1b24
REPOSITORY=https://github.com/ArtifexSoftware/mupdf.git
SUBMODULES=(brotli cmark-gfm extract freetype gumbo-parser harfbuzz jbig2dec lcms2 libjpeg mujs openjpeg zlib)
# What the app does not read is left out, and so is JavaScript: nothing of a book is ever run. The CJK, emoji and
# historic scripts fonts are left out to keep the installers small.
DEFINES=(FZ_ENABLE_JS=0 FZ_ENABLE_XPS=0 FZ_ENABLE_CBZ=0 FZ_ENABLE_OFFICE=0 FZ_ENABLE_TXT=0 FZ_ENABLE_OCR_OUTPUT=0
    FZ_ENABLE_DOCX_OUTPUT=0 FZ_ENABLE_ODT_OUTPUT=0 TOFU_CJK TOFU_CJK_LANG TOFU_EMOJI TOFU_HISTORIC)

root="$(cd "$(dirname "$0")/.." && pwd)"
out="$root/build/mupdf/$VERSION"
src="$root/build/mupdf/source"

case "$(uname -s)" in
    Linux) library=libmupdf_java64.so ;;
    MINGW* | MSYS* | CYGWIN*) library=mupdf_java64.dll ;;
    *) echo "MuPDF is built on Linux and Windows only." >&2 && exit 1 ;;
esac

# A change of this script or of the version builds again.
stamp="$VERSION $(cksum < "${BASH_SOURCE[0]}")"
[[ -f "$out/$library" && -f "$out/mupdf.jar" && "$(cat "$out/stamp" 2>/dev/null)" == "$stamp" ]] && exit 0

javac="$(command -v javac || true)"
[[ -n "${JAVA_HOME:-}" ]] && javac="$JAVA_HOME/bin/javac"
[[ -n "$javac" ]] || { echo "A JDK is needed to build MuPDF." >&2 && exit 1; }
JAVA_HOME="$(dirname "$(dirname "$(readlink -f "$javac")")")"
export JAVA_HOME

if [[ "$(git -C "$src" rev-parse HEAD 2>/dev/null || true)" != "$COMMIT" ]]; then
    rm -rf "$src"
    git init -q "$src"
    # The submodules are named relative to this remote.
    git -C "$src" remote add origin "$REPOSITORY"
    git -C "$src" fetch -q --depth 1 origin "$COMMIT"
    git -C "$src" -c advice.detachedHead=false checkout -q FETCH_HEAD
fi
# The Visual Studio projects compile some libraries that the Linux build leaves out.
[[ $library == *.dll ]] && SUBMODULES+=(leptonica tesseract zint zxing-cpp)
git -C "$src" submodule update -q --init --depth 1 "${SUBMODULES[@]/#/thirdparty/}"

jobs="$(nproc 2>/dev/null || echo 4)"
rm -rf "$out"
mkdir -p "$out/classes"

if [[ $library == *.so ]]; then
    flags="-fPIC -ffunction-sections -fdata-sections ${DEFINES[*]/#/-D}"
    make -s -C "$src" -j"$jobs" build=release OUT=build/mind XCFLAGS="$flags" mujs=no libs
    # shellcheck disable=SC2086 # the flags are words
    gcc -O2 -DNDEBUG $flags -I "$src/include" -I "$JAVA_HOME/include" -I "$JAVA_HOME/include/linux" \
        -c "$src/platform/java/mupdf_native.c" -o "$out/mupdf_native.o"
    gcc -shared -s -Wl,--gc-sections -Wl,-z,defs -z noexecstack -o "$out/$library" "$out/mupdf_native.o" \
        "$src/build/mind/libmupdf.a" "$src/build/mind/libmupdf-third.a" -lm -lpthread
    rm "$out/mupdf_native.o"
else
    vswhere="/c/Program Files (x86)/Microsoft Visual Studio/Installer/vswhere.exe"
    msbuild="$("$vswhere" -latest -requires Microsoft.Component.MSBuild -find 'MSBuild\**\Bin\MSBuild.exe' | head -1)"
    # A solution filter builds what the binding links, each project as the solution configures it.
    projects=(javaviewerlib libmupdf libpkcs7 libresources bin2coff libthirdparty libtesseract libleptonica
        libextract libharfbuzz libmubarcode libzxing)
    # The solution configures the binding and never builds it: the line that makes it be built is added.
    solution="$src/platform/win32/mupdf.sln"
    binding='{3DB35F2D-9679-4DED-BA0C-240A4E6E6674}.Release|x64'
    grep -qF "$binding.Build.0" "$solution" || sed -i "/$binding.ActiveCfg/{p;s/ActiveCfg/Build.0/}" "$solution"
    list="$(printf '"%s.vcxproj",' "${projects[@]}")"
    filter="$src/platform/win32/mind.slnf"
    echo "{\"solution\":{\"path\":\"mupdf.sln\",\"projects\":[${list%,}]}}" > "$filter"
    # CL is read by the compiler of Visual Studio, for every project of the solution.
    CL="${DEFINES[*]/#//D}" MSYS_NO_PATHCONV=1 "$msbuild" "$(cygpath -w "$filter")" \
        /p:Configuration=Release /p:Platform=x64 /p:PlatformToolset=v143 /m /v:minimal /nologo
    cp "$src/platform/win32/x64/Release/javaviewerlib64.dll" "$out/$library"
fi

"$JAVA_HOME/bin/javac" -nowarn --release 17 -d "$out/classes" "$src"/platform/java/src/com/artifex/mupdf/fitz/*.java
"$JAVA_HOME/bin/jar" --create --file "$out/mupdf.jar" -C "$out/classes" com
rm -rf "$out/classes"
cp "$src/COPYING" "$out/COPYING"
echo "$stamp" > "$out/stamp"
echo "MuPDF $VERSION built in $out"
