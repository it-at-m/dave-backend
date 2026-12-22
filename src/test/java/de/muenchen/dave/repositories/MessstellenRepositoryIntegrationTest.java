package de.muenchen.dave.repositories;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.domain.enums.Fahrzeugklasse;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsMessstelle;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import de.muenchen.dave.services.SuchwoerterNeuUtil;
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
import org.springframework.data.domain.Pageable;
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
class MessstellenRepositoryIntegrationTest {

    @Autowired
    private MessstellenRepository messstellenRepository;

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
     * Leert vor jedem Test die Messstellen- und Zählstellendatenbanktabellen.
     *
     * @throws Exception wenn die Datenbank nicht zurückgesetzt werden kann
     */
    @BeforeEach
    void clearDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE custom_suggest, knotenarm, laengsverkehr, querungsverkehr, "
                    + "verkehrsbeziehung, zaehlung, zaehlstelle, messfaehigkeit, messquerschnitt, messstelle");
        }
    }

    @Test
    void testSuggestSearch_FindsMessstelleByMstIdNameAndCustomSuchwoerternCaseInsensitive() {
        MessstelleEntity messstelle = createMessstelle("MST123", "Muenchner Ring", List.of("Fahrradzaehlung"));
        UUID messstelleId = messstellenRepository.saveAndFlush(messstelle).getId();

        var options = new SearchAndFilterOptionsMessstelle(null, null);
        List<MessstelleEntity> results = messstellenRepository.suggestSearch(
                "mst123 MUENCHNER fahrradzaehlung", options, Pageable.ofSize(10));

        assertThat(results).extracting(MessstelleEntity::getId).containsExactly(messstelleId);
    }

    @Test
    void testSuggestSearch_FiltersByStadtbezirkAndVerkehrsart() {
        final var QUERY_STRING = "Filter Kreuzung";

        MessstelleEntity matchingMessstelle = createMessstelle("MST-FILTER-1", QUERY_STRING, List.of());
        matchingMessstelle.setStadtbezirkNummer(1);
        matchingMessstelle.setFahrzeugklasse(Fahrzeugklasse.SUMME_KFZ);
        UUID matchingId = messstellenRepository.saveAndFlush(matchingMessstelle).getId();

        MessstelleEntity mstWithOtherStadtbezirk = createMessstelle("MST-FILTER-2", QUERY_STRING, List.of());
        mstWithOtherStadtbezirk.setStadtbezirkNummer(2);
        mstWithOtherStadtbezirk.setFahrzeugklasse(Fahrzeugklasse.SUMME_KFZ);
        messstellenRepository.saveAndFlush(mstWithOtherStadtbezirk);

        MessstelleEntity mstWithOtherVerkehrsart = createMessstelle("MST-FILTER-3", QUERY_STRING, List.of());
        mstWithOtherVerkehrsart.setStadtbezirkNummer(1);
        mstWithOtherVerkehrsart.setFahrzeugklasse(Fahrzeugklasse.RAD);
        messstellenRepository.saveAndFlush(mstWithOtherVerkehrsart);

        var options = new SearchAndFilterOptionsMessstelle(List.of(1), List.of(Fahrzeugklasse.SUMME_KFZ));
        List<MessstelleEntity> results = messstellenRepository.suggestSearch(QUERY_STRING, options, Pageable.ofSize(10));

        assertThat(results).extracting(MessstelleEntity::getId).containsExactly(matchingId);
    }

    @Test
    void testSuggestSearch_AppliesFiltersWhenQueryIsBlank() {
        MessstelleEntity matchingMessstelle = createMessstelle("MST-BLANK-1", "Treffer", List.of());
        matchingMessstelle.setStadtbezirkNummer(1);
        matchingMessstelle.setFahrzeugklasse(Fahrzeugklasse.SUMME_KFZ);
        UUID matchingId = messstellenRepository.saveAndFlush(matchingMessstelle).getId();

        MessstelleEntity otherStadtbezirk = createMessstelle("MST-BLANK-2", "Treffer", List.of());
        otherStadtbezirk.setStadtbezirkNummer(2);
        otherStadtbezirk.setFahrzeugklasse(Fahrzeugklasse.SUMME_KFZ);
        messstellenRepository.saveAndFlush(otherStadtbezirk);

        MessstelleEntity otherFahrzeugklasse = createMessstelle("MST-BLANK-3", "Treffer", List.of());
        otherFahrzeugklasse.setStadtbezirkNummer(1);
        otherFahrzeugklasse.setFahrzeugklasse(Fahrzeugklasse.RAD);
        messstellenRepository.saveAndFlush(otherFahrzeugklasse);

        var options = new SearchAndFilterOptionsMessstelle(List.of(1), List.of(Fahrzeugklasse.SUMME_KFZ));
        List<MessstelleEntity> results = messstellenRepository.suggestSearch("", options, Pageable.unpaged());

        assertThat(results).extracting(MessstelleEntity::getId).containsExactly(matchingId);
    }

    @Test
    void testFindByMstId_WithVisibleInDatenportal() {
        MessstelleEntity visibleMessstelle = createMessstelle("MST-VISIBLE", "Sichtbar", List.of());
        visibleMessstelle.setSichtbarDatenportal(true);
        UUID sichtbareId = messstellenRepository.saveAndFlush(visibleMessstelle).getId();

        MessstelleEntity invisibleMessstelle = createMessstelle("MST-HIDDEN", "Unsichtbar", List.of());
        invisibleMessstelle.setSichtbarDatenportal(false);
        messstellenRepository.saveAndFlush(invisibleMessstelle);

        assertThat(messstellenRepository.findByMstId("MST-VISIBLE"))
                .isPresent()
                .get()
                .extracting(MessstelleEntity::getId)
                .isEqualTo(sichtbareId);
    }

    @Test
    void testFindAllBySichtbarDatenportalIsTrue() {
        MessstelleEntity visibleMessstelle = createMessstelle("MST-VISIBLE", "Sichtbar", List.of());
        visibleMessstelle.setSichtbarDatenportal(true);
        messstellenRepository.saveAndFlush(visibleMessstelle).getId();

        MessstelleEntity invisibleMessstelle = createMessstelle("MST-HIDDEN", "Unsichtbar", List.of());
        invisibleMessstelle.setSichtbarDatenportal(false);
        messstellenRepository.saveAndFlush(invisibleMessstelle);

        assertThat(messstellenRepository.findAllBySichtbarDatenportalIsTrue())
                .extracting(MessstelleEntity::getMstId)
                .containsExactly("MST-VISIBLE");
    }

    private MessstelleEntity createMessstelle(final String mstId, final String name, final List<String> customSuchwoerter) {
        MessstelleEntity messstelle = new MessstelleEntity();
        messstelle.setCreatedTime(LocalDateTime.now());
        messstelle.setMstId(mstId);
        messstelle.setName(name);
        messstelle.setCustomSuchwoerter(customSuchwoerter);
        messstelle.setSuchwoerterNeu(SuchwoerterNeuUtil.generateSuchwoerterNeu(messstelle));
        return messstelle;
    }
}
