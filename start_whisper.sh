#!/bin/bash

set -e

# Go to script directory
cd "$(dirname "$0")"

# Create virtual environment if missing
if [ ! -d "whisper-venv" ]; then
    echo "[INFO] Creating Python virtual environment..."
    python3 -m venv whisper-venv
fi

# Activate virtual environment
source whisper-venv/bin/activate

# Upgrade pip
echo "[INFO] Upgrading pip..."
python -m pip install --upgrade pip setuptools wheel

# Install dependencies
echo "[INFO] Installing Python dependencies..."
pip install -r requirements.txt

# Configure CUDA libraries
echo "[INFO] Configuring NVIDIA CUDA libraries..."

export LD_LIBRARY_PATH="$(python -c '
import os
import nvidia.cublas
import nvidia.cudnn

print(
    os.path.dirname(nvidia.cublas.__path__[0]) + "/cublas/lib:" +
    os.path.dirname(nvidia.cudnn.__path__[0]) + "/cudnn/lib"
)
'):${LD_LIBRARY_PATH:-}"


# Start Whisper server
echo "[INFO] Starting Whisper server..."

python whisper_server.py small.en cuda float32

