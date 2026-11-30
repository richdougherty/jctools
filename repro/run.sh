#!/usr/bin/env bash
# Runs SpscGrowStress against JCTools.
#
#   ./run.sh                 jctools-core and jctools-core-jdk11 4.0.7 from Maven Central
#   ./run.sh <checkout>      a JCTools checkout after `mvn install -DskipTests` (e.g. master, or the fix branch)
#
# Needs JDK 11 or later.
set -euo pipefail
cd "$(dirname "$0")"
if [ $# -eq 0 ]; then
  mkdir -p libs
  for a in jctools-core jctools-core-jdk11; do
    path=org/jctools/$a/4.0.7/$a-4.0.7.jar
    [ -f libs/$a-4.0.7.jar ] || curl -fsSL -o libs/$a-4.0.7.jar https://maven-central.storage-download.googleapis.com/maven2/$path \
      || curl -fsSL -o libs/$a-4.0.7.jar https://repo1.maven.org/maven2/$path
  done
  CP="libs/*"
else
  CP="$1/jctools-core/target/classes:$1/jctools-core-jdk11/target/classes"
fi
javac -nowarn -d cls -cp "$CP" SpscGrowStress.java
java -cp "$CP:cls" SpscGrowStress "${PROBE_CLASS:-org.jctools.queues.SpscGrowableArrayQueue}" "${ROUNDS:-30000}"
