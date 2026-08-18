@echo off
title Lansator Automat Proiect SMA

echo ====================================================================
echo   PORNIRE AUTOMATA PLATFORMA DISTRIBUITA JADE (VERSIUNE FINALA)
echo ====================================================================
echo.

echo 1. Pornesc Main Container JADE (Windows)...
start "Main Container & Client GUI" cmd /k "java -cp lib\jade.jar;out jade.Boot -gui -local-host 192.168.56.1 -agents client:proiect.sma.AgentClient"

echo.
echo Astept 5 secunde ca Main Container sa se stabilizeze...
timeout /t 5 /nobreak
echo.

echo 2. Pornesc resursele in interiorul Masinilor Virtuale Debian...

echo - Lansare Resursa R1...
start "Resursa R1" cmd /k vagrant ssh R1 -c "/home/vagrant/start_agent.sh"

echo - Lansare Resursa R2...
start "Resursa R2" cmd /k vagrant ssh R2 -c "/home/vagrant/start_agent.sh"

echo - Lansare Resursa R3...
start "Resursa R3" cmd /k vagrant ssh R3 -c "/home/vagrant/start_agent.sh"

echo - Lansare Resursa R4...
start "Resursa R4" cmd /k vagrant ssh R4 -c "/home/vagrant/start_agent.sh"

echo.
echo ====================================================================
echo   Toate ferestrele au fost lansate curat!
echo ====================================================================
echo.
pause