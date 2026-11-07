@echo off
ssh -t -o StrictHostKeyChecking=accept-new root@185.32.183.56 "bash /home/mc/redline-server/console.sh"
echo.
pause
