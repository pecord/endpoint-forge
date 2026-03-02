package com.endpointsecurity.pipeline.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@Profile({"ingest", "default"})
public class SchedulingConfig {}
