package com.workora.documents.service;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "spring.task.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class DocumentSweeper {

    private final DocumentService documentService;

    public DocumentSweeper(DocumentService documentService) {
        this.documentService = documentService;
    }

    @Scheduled(fixedDelay = 30000)
    public void sweep() {
        documentService.sweep();
    }
}
