#!/bin/sh
set -e

# Il Context del robot è scritto in sprint2.pl come 127.0.0.1: nel container va
# puntato al servizio robotsmart26 (o all'host Docker). Lavoriamo sulla copia in /app.
sed -i "s/\"127\.0\.0\.1\"/\"${ROBOT_HOST}\"/" sprint2.pl

CP="/app/lib/*"

# web server (8010): riprova da solo a collegarsi al Context su localhost:8000
java -cp "$CP" webserver.WebServer &

exec java -cp "$CP" it.unibo.ctx_cargoservice.MainCtx_cargoserviceKt
