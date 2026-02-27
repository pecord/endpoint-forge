package com.endpointsecurity.pipeline.service;

import com.endpointsecurity.pipeline.api.dto.response.AlertListResponse;
import com.endpointsecurity.pipeline.api.dto.response.AlertResponse;
import com.endpointsecurity.pipeline.api.mapper.AlertMapper;
import com.endpointsecurity.pipeline.persistence.mongo.document.AlertEventDocument;
import com.endpointsecurity.pipeline.persistence.mongo.repository.AlertEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class AlertService {

    private final AlertEventRepository alertRepository;
    private final AlertMapper alertMapper;

    public AlertService(AlertEventRepository alertRepository, AlertMapper alertMapper) {
        this.alertRepository = alertRepository;
        this.alertMapper = alertMapper;
    }

    public AlertListResponse getAlerts(String endpointId, Integer minScore) {
        PageRequest pageRequest = PageRequest.of(0, 100, Sort.by(Sort.Direction.DESC, "timestamp"));

        List<AlertEventDocument> docs;

        if (endpointId != null && minScore != null) {
            docs = alertRepository.findByEndpointIdAndAlertScoreGreaterThanEqual(
                    endpointId, minScore, pageRequest);
        } else if (endpointId != null) {
            docs = alertRepository.findByEndpointId(endpointId, pageRequest);
        } else if (minScore != null) {
            docs = alertRepository.findByAlertScoreGreaterThanEqual(minScore, pageRequest);
        } else {
            // No params: return 10 most recent
            docs = alertRepository.findByOrderByTimestampDesc(PageRequest.of(0, 10));
        }

        List<AlertResponse> alerts = docs.stream().map(alertMapper::toResponse).toList();
        return new AlertListResponse(alerts, alerts.size());
    }
}
