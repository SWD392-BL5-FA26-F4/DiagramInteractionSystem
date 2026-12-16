@echo off
REM DICS Diagram Export Script for Windows
REM Requires Draw.io Desktop installed

echo ====================================
echo DICS Draw.io Diagram Export Script
echo ====================================
echo.

REM Check if Draw.io is installed
set "DRAWIO_PATH=C:\Program Files\draw.io\draw.io.exe"
if not exist "%DRAWIO_PATH%" (
    echo ERROR: Draw.io Desktop not found at: %DRAWIO_PATH%
    echo.
    echo Please install Draw.io Desktop from:
    echo https://github.com/jgraph/drawio-desktop/releases
    echo.
    echo Or update DRAWIO_PATH in this script to your installation location.
    pause
    exit /b 1
)

echo Found Draw.io at: %DRAWIO_PATH%
echo.

REM Export all .drawio files to PNG
echo Searching for .drawio files...
echo.

set COUNT=0
for /r "diagrams" %%F in (*.drawio) do (
    set /a COUNT+=1
    echo [!COUNT!] Exporting: %%~nxF

    REM Export to PNG in same directory
    "%DRAWIO_PATH%" --export --format png --output "%%~dpnF.png" "%%F"

    if errorlevel 1 (
        echo     [FAILED] Could not export %%~nxF
    ) else (
        echo     [SUCCESS] Created: %%~nF.png
    )
    echo.
)

if %COUNT%==0 (
    echo No .drawio files found in diagrams folder.
    echo.
    echo Please create Draw.io diagrams first:
    echo 1. Open Draw.io Desktop
    echo 2. Create diagrams following diagrams/DRAWIO_GUIDE.md
    echo 3. Save as .drawio files in appropriate folders
    echo 4. Run this script again to export PNGs
) else (
    echo ====================================
    echo Export Complete!
    echo Total files processed: %COUNT%
    echo ====================================
)

echo.
pause
