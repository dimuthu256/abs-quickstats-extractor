#!/bin/bash
# Simple script to run ABS QuickStats Batch Exporter

# Colors for output
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${BLUE}=== ABS QuickStats Batch Exporter ===${NC}"

# Build classpath using mvn dependency:build-classpath
CLASSPATH="target/classes:$(mvn dependency:build-classpath -q -Dmdep.outputFile=/dev/stdout)"

# Run with default configuration from properties file (or with custom args)
if [ $# -eq 0 ]; then
    echo -e "${BLUE}Running in default POA mode (using config from application.properties)${NC}"
    java -cp "$CLASSPATH" org.abs.search.AbsQuickStatsBatchExporter
else
    echo -e "${BLUE}Running with custom arguments: $@${NC}"
    java -cp "$CLASSPATH" org.abs.search.AbsQuickStatsBatchExporter "$@"
fi

