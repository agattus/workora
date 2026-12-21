package com.workora.storage;

import com.workora.common.config.WorkoraProperties;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("prod")
public class ProductionObjectStoragePolicy implements ApplicationRunner {

    private final WorkoraProperties properties;

    public ProductionObjectStoragePolicy(WorkoraProperties properties) {
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments args) {
        ProductionStorageRules.requireObjectStorage(properties.getStorage().getProvider());
    }
}
