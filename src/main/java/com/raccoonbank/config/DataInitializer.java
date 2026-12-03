package com.raccoonbank.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * Creates the data directory on first launch, copies the bundled seed files
 * (categories and default category rules), stores a backup of the current data
 * files and migrates ledgers written by the first app version. Existing user
 * data is never overwritten.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private final RaccoonbankProperties properties;
    private final DataBackupService backupService;
    private final LegacyTransactionsMigrator legacyMigrator;
    private final LegacyDefaultCategoriesMigrator legacyDefaultCategoriesMigrator;
    private final LegacyCategoryGroupsMigrator legacyCategoryGroupsMigrator;
    private final PlannedSpendingMigrator plannedSpendingSpentMigrator;
    private final ReccuringCostsIdMigrator reccuringCostsIdMigrator;
    private final ExceptionalCategoryMigrator exceptionalCategoryMigrator;

    public DataInitializer(
            RaccoonbankProperties properties,
            DataBackupService backupService,
            LegacyTransactionsMigrator legacyMigrator,
            LegacyDefaultCategoriesMigrator legacyDefaultCategoriesMigrator,
            LegacyCategoryGroupsMigrator legacyCategoryGroupsMigrator,
            PlannedSpendingMigrator plannedSpendingSpentMigrator,
            ReccuringCostsIdMigrator reccuringCostsIdMigrator,
            ExceptionalCategoryMigrator exceptionalCategoryMigrator) {
        this.properties = properties;
        this.backupService = backupService;
        this.legacyMigrator = legacyMigrator;
        this.legacyDefaultCategoriesMigrator = legacyDefaultCategoriesMigrator;
        this.legacyCategoryGroupsMigrator = legacyCategoryGroupsMigrator;
        this.plannedSpendingSpentMigrator = plannedSpendingSpentMigrator;
        this.reccuringCostsIdMigrator = reccuringCostsIdMigrator;
        this.exceptionalCategoryMigrator = exceptionalCategoryMigrator;
    }

    @Override
    public void run(ApplicationArguments args) throws IOException {
        Path directory = properties.dataPath();
        Files.createDirectories(directory);
        backupService.backupOnStartup();
        legacyCategoryGroupsMigrator.verify(directory);
        legacyMigrator.migrate(directory);
        legacyDefaultCategoriesMigrator.migrate(directory);
        legacyCategoryGroupsMigrator.migrate(directory);
        plannedSpendingSpentMigrator.migrate(directory);
        reccuringCostsIdMigrator.migrate(directory);
        exceptionalCategoryMigrator.migrate(directory);

        for (String fileName : DataFiles.NAMES) {
            Path target = directory.resolve(fileName);
            if (Files.exists(target)) {
                continue;
            }
            ClassPathResource seed = new ClassPathResource("seed/" + fileName);
            if (!seed.exists()) {
                log.warn("No seed resource for {}, the file will be created empty", fileName);
                continue;
            }
            try (InputStream input = seed.getInputStream()) {
                Files.copy(input, target);
            }
            log.info("Created data file {}", target);
        }
        log.info("RaccoonBank data directory: {}", directory);
    }
}
