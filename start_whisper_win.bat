@echo off
setlocal

REM Go to script directory
cd /d "%~dp0"

echo =====================================
echo       VOICE TO CHATBOX WHISPER
echo =====================================

REM Create virtual environment if missing
if not exist "whisper-venv" (
    echo [INFO] Creating Python virtual environment...
    py -3.12 -m venv whisper-venv

    if errorlevel 1 (
        echo [ERROR] Failed to create virtual environment.
        pause
        exit /b 1
    )
)

REM Activate virtual environment
call whisper-venv\Scripts\activate.bat

REM Upgrade pip
echo [INFO] Upgrading pip...
python -m pip install --upgrade pip setuptools wheel

REM Install dependencies
echo [INFO] Installing Python dependencies...
python -m pip install -r requirements.txt

if errorlevel 1 (
    echo [ERROR] Failed to install dependencies.
    pause
    exit /b 1
)

REM Configure NVIDIA CUDA libraries
echo [INFO] Configuring NVIDIA CUDA libraries...

for /f "delims=" %%i in ('python -c "import os,nvidia.cublas,nvidia.cudnn; print(os.path.dirname(nvidia.cublas.__path__[0]) + '\\cublas\\bin;' + os.path.dirname(nvidia.cudnn.__path__[0]) + '\\cudnn\\bin')" 2^>nul') do set "PATH=%%i;%PATH%"

REM Start Whisper server
echo.
echo [INFO] Starting Whisper server...

python whisper_server.py small.en cuda float32

echo.
echo [INFO] Whisper server stopped.

pause

