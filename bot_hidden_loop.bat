@echo off
REM Used by "Start PWD bot.vbs": runs the bot with no window and restarts it if it stops.
REM Output goes to bot_log.txt in this folder.
cd /d "%~dp0"
set PYTHONIOENCODING=utf-8
set PYTHONUNBUFFERED=1
:loop
echo [%date% %time%] Starting PWD bot >> bot_log.txt
python pwd_verify_bot.py >> bot_log.txt 2>&1
echo [%date% %time%] Bot stopped, restarting in 30 seconds >> bot_log.txt
ping -n 31 127.0.0.1 >nul
goto loop
