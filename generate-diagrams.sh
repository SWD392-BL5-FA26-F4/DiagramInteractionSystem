#!/bin/bash
# Generate PNG images from PlantUML files
# Requires: plantuml installed (apt-get install plantuml or brew install plantuml)

echo "=== DICS Diagram Generation Script ==="
echo "Generating PNG files from PlantUML sources..."
echo ""

# Check if plantuml is installed
if ! command -v plantuml &> /dev/null
then
    echo "ERROR: plantuml is not installed"
    echo "Install with:"
    echo "  Ubuntu/Debian: sudo apt-get install plantuml"
    echo "  MacOS: brew install plantuml"
    echo "  Or download from: https://plantuml.com/download"
    exit 1
fi

# Find all .puml files
PUML_FILES=$(find diagrams -name "*.puml")
COUNT=0
SUCCESS=0
FAILED=0

for file in $PUML_FILES; do
    COUNT=$((COUNT + 1))
    echo "[$COUNT] Processing: $file"

    # Generate PNG in the same directory
    if plantuml -tpng "$file" 2>/dev/null; then
        SUCCESS=$((SUCCESS + 1))
        PNG_FILE="${file%.puml}.png"
        echo "    ✓ Generated: $PNG_FILE"
    else
        FAILED=$((FAILED + 1))
        echo "    ✗ Failed to generate: $file"
    fi
    echo ""
done

echo "=== Generation Complete ==="
echo "Total files: $COUNT"
echo "Success: $SUCCESS"
echo "Failed: $FAILED"
echo ""

# List generated PNG files
echo "=== Generated PNG files ==="
find diagrams -name "*.png" | sort

exit 0
