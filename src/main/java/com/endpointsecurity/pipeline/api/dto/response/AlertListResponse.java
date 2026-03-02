package com.endpointsecurity.pipeline.api.dto.response;

import java.util.List;

public record AlertListResponse(List<AlertResponse> alerts, int count, int limit, int page) {}
