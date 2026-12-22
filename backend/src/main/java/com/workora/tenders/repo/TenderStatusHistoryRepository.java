package com.workora.tenders.repo;

import com.workora.tenders.domain.TenderStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TenderStatusHistoryRepository extends JpaRepository<TenderStatusHistory, UUID> {

    List<TenderStatusHistory> findByTenantIdAndTenderIdOrderByCreatedAtAsc(UUID tenantId, UUID tenderId);
}
