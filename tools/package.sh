#!/usr/bin/env bash
# Builds the release package from the committed tree:
#   dist/ebx-ai-functions-<version>.zip
#     ebx-ai-functions.war             the module (copy it as is into webapps), with the three pinned Jackson jars
#     INSTALL.md                       three steps
#     user-guide.html, user-guide-fr.html   the user guide (also inside the module: perspective AI Functions > Settings > Documentation)
#     OPERATIONS.md, UPGRADE.md, FUNCTIONS.md, RELEASE-NOTES.md
#     LICENSE, NOTICE, THIRD-PARTY-NOTICES.md
#     SHA256SUMS                       every file above
#   dist/ebx-ai-functions-<version>.zip.sha256
#   dist/ebx-ai-functions.war          the same war, a release asset of its own (the one-file install)
#   dist/SHA256SUMS                    checksums of the war and the zip (release asset)
# EBX_LIB_DIR (required): the lib folder of an ON EBX 6.3 server. The version is read from AIFunctionsPaths.VERSION.
# ALLOW_DIRTY=1 packages a tree with uncommitted changes (refused by default).
set -euo pipefail
repo_dir="$(cd "$(dirname "$0")/.." && pwd)"
module="$repo_dir/ebx-ai-functions"
: "${EBX_LIB_DIR:?set EBX_LIB_DIR to the lib folder of an ON EBX 6.3 server}"
version="$(sed -n 's/.*VERSION = "\([^"]*\)".*/\1/p' "$module/src/main/java/com/on/ebx/aifunctions/AIFunctionsPaths.java")"
[[ -n "$version" ]] || { echo "AIF-PACKAGE-1: version not found in AIFunctionsPaths.java" >&2; exit 1; }
if [[ -z "${ALLOW_DIRTY:-}" ]] && git -C "$repo_dir" rev-parse >/dev/null 2>&1 && [[ -n "$(git -C "$repo_dir" status --porcelain -- . ':!dist' ':!ebx-ai-functions/dist' ':!ebx-ai-functions/target' ':!ebx-ai-functions/src/main/webapp/WEB-INF/lib')" ]]; then
	echo "AIF-PACKAGE-2: uncommitted changes; commit them or set ALLOW_DIRTY=1" >&2
	exit 1
fi
"$repo_dir/tools/test_local.sh"
"$repo_dir/tools/jackson_jars.sh" >/dev/null
"$module/build.sh" >/dev/null
for jar in jackson-core-2.18.12.jar jackson-databind-2.18.12.jar jackson-annotations-2.18.12.jar; do
	unzip -l "$module/dist/ebx-ai-functions.war" "WEB-INF/lib/$jar" >/dev/null || { echo "AIF-PACKAGE-3: $jar is not in the war" >&2; exit 1; }
done
name="ebx-ai-functions-$version"
stage="$(mktemp -d)/$name"
mkdir -p "$stage"
cp "$module/dist/ebx-ai-functions.war" "$stage/ebx-ai-functions.war"
cp "$module/src/main/webapp/www/help/user-guide.html" "$module/src/main/webapp/www/help/user-guide-fr.html" "$stage/"
cp "$repo_dir/docs/INSTALL.md" "$repo_dir/docs/OPERATIONS.md" "$repo_dir/docs/UPGRADE.md" "$repo_dir/docs/FUNCTIONS.md" "$repo_dir/docs/RELEASE-NOTES.md" "$stage/"
cp "$repo_dir/LICENSE" "$repo_dir/NOTICE" "$repo_dir/THIRD-PARTY-NOTICES.md" "$stage/"
(cd "$stage" && if command -v sha256sum >/dev/null; then sha256sum -- * > SHA256SUMS; else shasum -a 256 -- * > SHA256SUMS; fi)
mkdir -p "$repo_dir/dist"
rm -f "$repo_dir/dist/$name.zip"
(cd "$(dirname "$stage")" && zip -qr "$repo_dir/dist/$name.zip" "$name")
(cd "$repo_dir/dist" && if command -v sha256sum >/dev/null; then sha256sum "$name.zip" > "$name.zip.sha256"; else shasum -a 256 "$name.zip" > "$name.zip.sha256"; fi)
cp "$module/dist/ebx-ai-functions.war" "$repo_dir/dist/ebx-ai-functions.war"
(cd "$repo_dir/dist" && if command -v sha256sum >/dev/null; then sha256sum ebx-ai-functions.war "$name.zip" > SHA256SUMS; else shasum -a 256 ebx-ai-functions.war "$name.zip" > SHA256SUMS; fi)
echo "built dist/$name.zip and dist/ebx-ai-functions.war"
cat "$repo_dir/dist/SHA256SUMS"
cat "$repo_dir/dist/$name.zip.sha256"
