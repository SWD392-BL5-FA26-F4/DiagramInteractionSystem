#!/bin/bash
# DICS Mermaid Diagram Renderer
# Requires: mmdc (Mermaid CLI)
# Install: npm install -g @mermaid-js/mermaid-cli

echo "=== DICS Mermaid Diagram Renderer ==="
echo ""

# Check if mmdc is installed
if ! command -v mmdc &> /dev/null
then
    echo "ERROR: Mermaid CLI (mmdc) is not installed"
    echo ""
    echo "Install with:"
    echo "  npm install -g @mermaid-js/mermaid-cli"
    echo ""
    exit 1
fi

echo "Found mmdc: $(which mmdc)"
echo ""

# Configuration
CONFIG_FILE="diagrams/mermaid-config.json"

# Create config if not exists
if [ ! -f "$CONFIG_FILE" ]; then
    cat > "$CONFIG_FILE" << 'EOF'
{
  "theme": "default",
  "themeVariables": {
    "primaryColor": "#A23B72",
    "primaryTextColor": "#fff",
    "primaryBorderColor": "#000",
    "lineColor": "#2E86AB",
    "secondaryColor": "#F18F01",
    "tertiaryColor": "#C73E1D",
    "background": "#ffffff",
    "mainBkg": "#A23B72",
    "secondBkg": "#F18F01",
    "tertiaryBkg": "#2E86AB"
  },
  "flowchart": {
    "useMaxWidth": true,
    "htmlLabels": true
  }
}
EOF
    echo "Created mermaid-config.json"
fi

# Find all .mmd files
MMD_FILES=$(find diagrams -name "*.mmd" | sort)
COUNT=0
SUCCESS=0
FAILED=0

echo "Processing Mermaid diagrams..."
echo ""

for file in $MMD_FILES; do
    COUNT=$((COUNT + 1))
    PNG_FILE="${file%.mmd}.png"

    echo "[$COUNT] $file"

    # Render to PNG
    if mmdc -i "$file" -o "$PNG_FILE" -c "$CONFIG_FILE" -b transparent -w 1920 -H 1080 2>/dev/null; then
        SUCCESS=$((SUCCESS + 1))
        echo "    ✓ Created: $PNG_FILE"
    else
        FAILED=$((FAILED + 1))
        echo "    ✗ Failed: $file"
    fi
    echo ""
done

echo "=== Rendering Complete ==="
echo "Total files: $COUNT"
echo "Success: $SUCCESS"
echo "Failed: $FAILED"
echo ""

# List generated PNG files
if [ $SUCCESS -gt 0 ]; then
    echo "Generated PNG files:"
    find diagrams -name "*.png" | sort
fi

exit 0
