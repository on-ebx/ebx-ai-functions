#!/usr/bin/env bash
# The local regression: the function pack rules, the generated files up to date, the compile. Safe while Tomcat runs (works in a temporary copy).
# EBX_LIB_DIR (required): the lib folder of an ON EBX 6.3 server.
set -euo pipefail
repo_dir="$(cd "$(dirname "$0")/.." && pwd)"
: "${EBX_LIB_DIR:?set EBX_LIB_DIR to the lib folder of an ON EBX 6.3 server}"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
cp -R "$repo_dir/ebx-ai-functions" "$repo_dir/tools" "$work/"

echo "1/3 function pack"
python3 "$work/tools/check_pack.py"

echo "2/3 generated files (data models, forms, explorer, user guide) match the generators"
python3 "$work/tools/build_model.py" >/dev/null
python3 "$work/tools/build_guide.py" >/dev/null
if ! diff -r -q "$repo_dir/ebx-ai-functions/src" "$work/ebx-ai-functions/src" >/dev/null; then
	diff -r -q "$repo_dir/ebx-ai-functions/src" "$work/ebx-ai-functions/src" || true
	echo "AIF-TEST-1: run tools/build_model.py and tools/build_guide.py, then commit the generated files" >&2
	exit 1
fi

echo "3/3 compile"
"$repo_dir/tools/jackson_jars.sh" >/dev/null
cp "$repo_dir"/ebx-ai-functions/src/main/webapp/WEB-INF/lib/*.jar "$work/ebx-ai-functions/src/main/webapp/WEB-INF/lib/" 2>/dev/null || true
"$work/ebx-ai-functions/build.sh" >/dev/null
echo "all checks passed"
