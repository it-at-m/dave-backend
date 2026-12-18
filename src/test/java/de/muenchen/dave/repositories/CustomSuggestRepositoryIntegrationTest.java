package de.muenchen.dave.repositories;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.CustomSuggest;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(
        classes = { DaveBackendApplication.class }, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
                "spring.sql.init.mode=never",
                "spring.jpa.database=POSTGRESQL",
                "spring.jpa.hibernate.ddl-auto=none",
                "db.schema=public" }
)
@ActiveProfiles(profiles = { SPRING_TEST_PROFILE, SPRING_NO_SECURITY_PROFILE })
@Testcontainers
class CustomSuggestRepositoryIntegrationTest {

    @Autowired
    private CustomSuggestRepository customSuggestRepository;

    @SuppressWarnings("resource")
    @Container
    @ServiceConnection
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("dave")
            .withUsername("dave")
            .withPassword("dave")
            .withStartupAttempts(5);

    @Autowired
    private DataSource dataSource;

    // Necessary to mock ElasticSearch Connection
    @MockitoBean
    private ZaehlstelleIndex zaehlstelleIndex;
    @MockitoBean
    private MessstelleIndex messstelleIndex;
    @MockitoBean
    private CustomSuggestIndex customSuggestIndex;

    @MockitoBean
    private PkwEinheit pkwEinheit;

    /**
     * Wendet die vorhandenen SQL-Migrationen auf die Testdatenbank an. Java-Migrationen
     * werden hier nicht geladen, da einige davon einen laufenden Elasticsearchdienst benötigen.
     */
    @BeforeAll
    static void migrateDatabase() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .schemas("public")
                .defaultSchema("public")
                .load()
                .migrate();
    }

    /**
     * Leert vor jedem Test die Custom-Suggest-Tabelle.
     *
     * @throws Exception wenn die Datenbank nicht zurückgesetzt werden kann
     */
    @BeforeEach
    void clearDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE custom_suggest");
        }
    }

    @Test
    void testFindSuggestionsStartingWith_FiltersDeduplicatesSortsAndIgnoresCase() {
        UUID fkid1 = UUID.randomUUID();
        UUID fkid2 = UUID.randomUUID();
        saveSuggest("suchwort", fkid1, "Marienstraße");
        saveSuggest("suchwort", fkid2, "Marienplatz");
        saveSuggest("suchwort", UUID.randomUUID(), "Marienplatz");
        saveSuggest("anderer-name", UUID.randomUUID(), "Mariahilfplatz");
        saveSuggest("suchwort", UUID.randomUUID(), "Odeonsplatz");
        customSuggestRepository.flush();

        assertThat(customSuggestRepository.findSuggestionsStartingWith("mAr", PageRequest.of(0, 10)))
                .containsExactly("Marienplatz", "Marienstraße");
    }

    @Test
    void testFindSuggestionsStartingWith_AppliesPageable() {
        saveSuggest("suchwort", UUID.randomUUID(), "Marienstraße");
        saveSuggest("suchwort", UUID.randomUUID(), "Marienplatz");
        saveSuggest("suchwort", UUID.randomUUID(), "Marktplatz");
        customSuggestRepository.flush();

        assertThat(customSuggestRepository.findSuggestionsStartingWith("Mar", PageRequest.of(0, 2)))
                .containsExactly("Marienplatz", "Marienstraße");
    }

    @Test
    void testFindSuggestionsStartingWith_IgnoresLikeWildcards() {
        saveSuggest("suchwort", UUID.randomUUID(), "100%iger Einsatz");
        saveSuggest("suchwort", UUID.randomUUID(), "1000 Einsatz");
        customSuggestRepository.flush();

        List<String> suggestions = customSuggestRepository.findSuggestionsStartingWith("100%", PageRequest.of(0, 10));
        assertThat(suggestions)
                .containsExactly("100%iger Einsatz", "1000 Einsatz");
    }

    private void saveSuggest(final String name, final UUID fkid, final String suggest) {
        CustomSuggest customSuggest = new CustomSuggest();
        customSuggest.setCreatedTime(LocalDateTime.now());
        customSuggest.setName(name);
        customSuggest.setFkid(fkid);
        customSuggest.setSuggest(suggest);
        customSuggestRepository.save(customSuggest);
    }
}
