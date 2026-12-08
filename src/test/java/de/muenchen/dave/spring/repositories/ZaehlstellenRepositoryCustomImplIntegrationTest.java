package de.muenchen.dave.spring.repositories;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@SpringBootTest(
        classes = DaveBackendApplication.class,
        properties = {
                "spring.datasource.driver-class-name=org.postgresql.Driver",
                "spring.jpa.database=POSTGRESQL",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.jpa.properties.hibernate.default_schema=public",
                "spring.sql.init.mode=never",
                "db.schema=public"
        }
)
@ActiveProfiles(profiles = { SPRING_TEST_PROFILE, SPRING_NO_SECURITY_PROFILE })
class ZaehlstellenRepositoryCustomImplIntegrationTest {

    private static final String SEARCH_QUERY = "testbruecke ost";
    private static final int MATCHING_STADTBEZIRK = 1;

    @SuppressWarnings("resource")
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("dave")
            .withUsername("dave")
            .withPassword("dave");

    @DynamicPropertySource
    static void configurePostgres(final DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private ZaehlstellenRepository repository;

    @MockitoBean
    private ZaehlstelleIndex elasticsearchZaehlstelleIndex;

    @MockitoBean
    private MessstelleIndex elasticsearchMessstelleIndex;

    @MockitoBean
    private CustomSuggestIndex customSuggestIndex;

    @MockitoBean
    private PkwEinheit pkwEinheit;

    /**
     * Verifiziert die PostgreSQL-Volltextsuche mit zwei Suchwörtern sowie den Stadtbezirk-Filter
     * anhand persistierter Zählstellen.
     */
    @Test
    @Transactional
    void testSuggestSearch_matchesSuchwoerterAndStadtbezirk() {
        final ZaehlstelleEntity expectedMatch = createZaehlstelle("testbruecke ost", MATCHING_STADTBEZIRK);
        createZaehlstelle("testbruecke ost", 5);
        createZaehlstelle("testbruecke west", MATCHING_STADTBEZIRK);
        createZaehlstelle("testbruecke", MATCHING_STADTBEZIRK);
        entityManager.flush();
        entityManager.clear();

        final SearchAndFilterOptionsDTO options = new SearchAndFilterOptionsDTO();
        options.setStadtbezirkNummern(List.of(MATCHING_STADTBEZIRK));

        final List<ZaehlstelleEntity> results = repository.suggestSearch(SEARCH_QUERY, options, Pageable.unpaged());

        assertThat(results).extracting(ZaehlstelleEntity::getId).containsExactly(expectedMatch.getId());
    }

    private ZaehlstelleEntity createZaehlstelle(final String searchableText, final int stadtbezirkNummer) {
        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setNummer("123456");
        zaehlstelle.setStadtbezirkNummer(stadtbezirkNummer);
        zaehlstelle.setSuchwoerterNeu(searchableText);
        zaehlstelle.setCreatedTime(LocalDateTime.now());
        entityManager.persist(zaehlstelle);
        return zaehlstelle;
    }
}
