package com.endpointsecurity.pipeline.pipeline.stage;

import com.endpointsecurity.pipeline.domain.model.SecurityEvent;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile({"ingest", "default"})
public class DenylistFilterStage implements PipelineStage {

    private static final Logger log = LoggerFactory.getLogger(DenylistFilterStage.class);
    private final Set<String> denylist;

    public DenylistFilterStage(
            @Value("${app.pipeline.denylist:system_idle_process,svchost.exe}") List<String> denylist) {
        this.denylist = denylist.stream().map(s -> s.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        log.info("Denylist filter initialized with {} entries: {}", this.denylist.size(), this.denylist);
    }

    @Override
    public Optional<SecurityEvent> process(SecurityEvent event) {
        if (event.getProcessName() != null
                && denylist.contains(event.getProcessName().toLowerCase(Locale.ROOT))) {
            log.trace("Filtered denylisted process: {}", event.getProcessName());
            return Optional.empty();
        }
        return Optional.of(event);
    }

    @Override
    public String name() {
        return "DenylistFilter";
    }
}
