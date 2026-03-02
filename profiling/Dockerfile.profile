# Profiling overlay — extends the production image with async-profiler.
# No rebuild of the app required; just layers profiling tools on top.
FROM endpoint-security-pipeline-app

USER root

# Install async-profiler 3.0 (linux-musl-x64 for Alpine)
ARG AP_VERSION=3.0
RUN wget -qO /tmp/ap.tar.gz \
      "https://github.com/async-profiler/async-profiler/releases/download/v${AP_VERSION}/async-profiler-${AP_VERSION}-linux-x64.tar.gz" && \
    mkdir -p /opt/async-profiler && \
    tar xzf /tmp/ap.tar.gz -C /opt/async-profiler --strip-components=1 && \
    rm /tmp/ap.tar.gz && \
    chmod +x /opt/async-profiler/bin/asprof

ENV PATH="/opt/async-profiler/bin:${PATH}"

USER appuser

# Add JVM flags for accurate frame pointers
ENTRYPOINT ["java", \
  "-XX:+UnlockDiagnosticVMOptions", \
  "-XX:+DebugNonSafepoints", \
  "-jar", "app.jar"]
