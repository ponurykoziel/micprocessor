#!/bin/bash
cd "$(dirname "$0")/.."
java -Dquarkus.config.locations=vc-test/client1.properties \
     -jar target/micprocessor-1.1.2-runner.jar