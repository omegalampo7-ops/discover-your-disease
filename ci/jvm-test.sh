#!/bin/bash
# Plain-JVM tests for the scoring/normalisation logic the app runs. No device needed.
set -eu
curl -sSL -o ecj.jar https://repo1.maven.org/maven2/org/eclipse/jdt/ecj/3.33.0/ecj-3.33.0.jar
rm -rf /tmp/jvmout && mkdir -p /tmp/jvmout
java -jar ecj.jar -source 1.8 -target 1.8 -encoding UTF-8 -nowarn -d /tmp/jvmout \
  app/java/com/lampo/discoverdisease/Core.java app/ci_jvm/TestCore.java
java -cp /tmp/jvmout com.lampo.discoverdisease.TestCore
