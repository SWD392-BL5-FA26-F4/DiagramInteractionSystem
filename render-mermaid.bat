@echo off
REM DICS Mermaid Diagram Renderer for Windows
REM Requires: mmdc (Mermaid CLI)
REM Install: npm install -g @mermaid-js/mermaid-cli

echo ====================================
echo DICS Mermaid Diagram Renderer
echo ====================================
echo.

REM Check if mmdc is installed
where mmdc >nul 2>nul
if %ERRORLEVEL% NEQ 0 (
    echo ERROR: Mermaid CLI (mmdc) is not installed
    echo.
    echo Install with:
    echo   npm install -g @mermaid-js/mermaid-cli
    echo.
    pause
    exit /b 1
)

echo Found mmdc
echo.

REM Create config file
set CONFIG_FILE=diagrams\mermaid-config.json

if not exist "%CONFIG_FILE%" (
    echo Creating mermaid-config.json...
    (
        echo {
        echo   "theme": "default",
        echo   "themeVariables": {
        echo     "primaryColor": "#A23B72",
        echo     "primaryTextColor": "#fff",
        echo     "primaryBorderColor": "#000",
        echo     "lineColor": "#2E86AB",
        echo     "secondaryColor": "#F18F01",
        echo     "tertiaryColor": "#C73E1D"
        echo   }
        echo }
    ) > "%CONFIG_FILE%"
)

echo Processing Mermaid diagrams...
echo.

set COUNT=0
set SUCCESS=0
set FAILED=0

REM Process all .mmd files
for /r "diagrams" %%F in (*.mmd) do (
    set /a COUNT+=1
    echo [!COUNT!] %%~nxF

    REM Get output filename
    set "OUTPUT=%%~dpnF.png"

    REM Render to PNG
    mmdc -i "%%F" -o "!OUTPUT!" -c "%CONFIG_FILE%" -b transparent -w 1920 -H 1080 >nul 2>&1

    if errorlevel 1 (
        set /a FAILED+=1
        echo     [FAILED] Could not render %%~nxF
    ) else (
        set /a SUCCESS+=1
        echo     [SUCCESS] Created: %%~nF.png
    )
    echo.
)

echo ====================================
echo Rendering Complete!
echo Total files: %COUNT%
echo Success: %SUCCESS%
echo Failed: %FAILED%
echo ====================================

if %SUCCESS% GTR 0 (
    echo.
    echo Generated PNG files:
    dir /s /b diagrams\*.png
)

echo.
pause
