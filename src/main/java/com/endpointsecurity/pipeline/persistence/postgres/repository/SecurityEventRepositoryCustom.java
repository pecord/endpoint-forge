package com.endpointsecurity.pipeline.persistence.postgres.repository;

import com.endpointsecurity.pipeline.persistence.postgres.entity.SecurityEventEntity;
import java.util.List;

@SuppressWarnings("PMD.ImplicitFunctionalInterface") // Spring Data JPA custom fragment
public interface SecurityEventRepositoryCustom {
    int batchInsertIfAbsent(List<SecurityEventEntity> entities);
}
