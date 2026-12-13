# syntax=docker/dockerfile:1
#
# Immagine unica con Context ctx_cargoservice (8000) + web server/web-gui (8010).
#   docker build -f cargoservice_sprint2/Dockerfile -t cargoservice:sprint2 .

# ---------- build ----------
FROM gradle:8.6-jdk17 AS build
WORKDIR /build

# IP del Pico W
ARG PICO_IP=172.20.10.2

COPY unibolibs ./unibolibs
COPY cargoservice_sprint2 ./cargoservice_sprint2
WORKDIR /build/cargoservice_sprint2

RUN sed -i "s/172\.20\.10\.2/${PICO_IP}/g" \
        src/it/unibo/sonar_handler/Sonar_handler.kt \
        src/it/unibo/led_handler/Led_handler.kt \
 && gradle --no-daemon installDist

# ---------- runtime ----------
FROM eclipse-temurin:17-jre
WORKDIR /app

COPY --from=build /build/cargoservice_sprint2/build/install/*/lib ./lib
# file letti a runtime con percorso relativo alla working dir
COPY cargoservice_sprint2/sprint2.pl cargoservice_sprint2/sysRules.pl ./
COPY cargoservice_sprint2/Californium3.properties ./
COPY cargoservice_sprint2/src/main/resources ./src/main/resources
COPY cargoservice_sprint2/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
RUN chmod +x /usr/local/bin/docker-entrypoint.sh && mkdir -p logs

# Host del Context ctx_smartrobot (porta 8020)
ENV ROBOT_HOST=127.0.0.1

EXPOSE 8000 8010
ENTRYPOINT ["docker-entrypoint.sh"]
