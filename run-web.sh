#!/usr/bin/env sh
cd "$(dirname "$0")"
mvn clean compile exec:java
