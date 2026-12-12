#!/bin/bash
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
json=${JSON_JAR:-$out/json.jar}
if [ ! -f "$json" ];then
 curl -fsSL https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar -o "$json"
fi
if [ -n "${ECJ:-}" ];then
 java -jar "$ECJ" -1.8 -proc:none -classpath "$json" -d "$out" src/{Rules,Catalog,Summary}.java tests/*.java
else
 javac -classpath "$json" -d "$out" src/{Rules,Catalog,Summary}.java tests/*.java
fi
java -classpath "$out:$json" app.devicedoctor.local.Checks
