FROM eclipse-temurin:17-jre AS runtime
WORKDIR /app

RUN groupadd --system appgroup && useradd --system --gid appgroup appuser
USER appuser

COPY --chown=appuser:appgroup build/libs/sprint2-1.0.jar /app/app.jar