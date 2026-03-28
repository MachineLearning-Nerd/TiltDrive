#!/usr/bin/env bash
# start.sh — One-command launcher for the Driving Emulator
set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
cd "$SCRIPT_DIR"

# Activate venv
if [ ! -d "venv" ]; then
    echo "Creating virtual environment..."
    python3 -m venv venv
fi
source venv/bin/activate

# Install deps if needed
if ! python -c "import aiohttp" 2>/dev/null; then
    echo "Installing dependencies..."
    pip install -r requirements.txt
fi

# Launch server
python server.py "$@"
