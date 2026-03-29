#!/bin/bash
# Quick start script - compiles and runs with default settings

set -e

echo "Building project..."
mvn clean compile

echo ""
echo "Running ABS QuickStats Batch Exporter with default configuration..."
echo "Input file : input/postal_codes.txt"
echo "Output file: output/health_conditions_output.csv"
echo ""

./run.sh

