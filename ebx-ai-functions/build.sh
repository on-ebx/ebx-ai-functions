#!/usr/bin/env bash
# Compiles the module and builds dist/ebx-ai-functions.war (classes, resources, web content, and the jars of src/main/webapp/WEB-INF/lib).
# EBX_LIB_DIR (required): the lib folder of an ON EBX 6.3 server (ebx.jar, or ebx-lib.jar in a FastTrack workspace; Tomcat's servlet API is taken from there or from TOMCAT_LIB_DIR).
# The Jackson jars are taken from src/main/webapp/WEB-INF/lib (filled by tools/jackson_jars.sh), so the war carries its own copy.
set -euo pipefail
cd "$(dirname "$0")"
: "${EBX_LIB_DIR:?set EBX_LIB_DIR to the lib folder of an ON EBX 6.3 server}"
lib="src/main/webapp/WEB-INF/lib"
cp_entries="$lib/*:$EBX_LIB_DIR/*"
if [[ -n "${TOMCAT_LIB_DIR:-}" ]]; then cp_entries="$cp_entries:$TOMCAT_LIB_DIR/*"; fi
rm -rf target && mkdir -p target/classes target/war dist
javac --release 17 -encoding UTF-8 -nowarn -cp "$cp_entries" -d target/classes $(find src/main/java -name '*.java')
cp -R src/main/resources/. target/classes/
cp -R src/main/webapp/. target/war/
mkdir -p target/war/WEB-INF/classes && cp -R target/classes/. target/war/WEB-INF/classes/
rm -f dist/ebx-ai-functions.war
(cd target/war && jar --create --file ../../dist/ebx-ai-functions.war .)
echo "built dist/ebx-ai-functions.war"
