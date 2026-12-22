package de.muenchen.dave.repositories;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.BaseEntity;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.domain.enums.Wetter;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsZaehlstelle;
import de.muenchen.dave.domain.suche.ZaehlstelleSuggestSearchResult;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import de.muenchen.dave.services.SuchwoerterNeuUtil;
import java.sql.Connection;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
class ZaehlstellenRepositoryIntegrationTest {

    @Autowired
    private ZaehlstellenRepository zaehlstellenRepository;

    /**
     * {@code @ServiceConnection} stellt Spring Boot PostgreSQL-Verbindungsdetails für
     * die automatische Datasource-Konfiguration bereit. Dadurch werden JDBC-URL,
     * Benutzername und Passwort aus dem Container bezogen, statt der H2-Verbindung
     * aus dem {@code unittest}-Profil.
     */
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
     * Setzt die Datenbank zurück und fügt vor jedem Test repräsentative Quelldatensätze ein.
     *
     * @throws Exception wenn die Datenbank nicht zurückgesetzt oder befüllt werden kann
     */
    @BeforeEach
    void clearDatabaseAndInsertSources() throws Exception {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE custom_suggest, knotenarm, laengsverkehr, querungsverkehr, "
                    + "verkehrsbeziehung, zaehlung, zaehlstelle, messfaehigkeit, messquerschnitt, messstelle");
        }
    }

    @Test
    void testSuggestSearch_FindsZaehlstelleByNummmerCaseInsensitive() {

        ZaehlstelleEntity zaehlstelle = createDefaultZaehlstelle();
        updateSuchwoerterNeu(zaehlstelle);
        UUID zaehlstelleId = zaehlstellenRepository.saveAndFlush(zaehlstelle).getId();

        String query = "Z-123";
        var options = new SearchAndFilterOptionsZaehlstelle();
        List<ZaehlstelleEntity> results1 = zaehlstellenRepository.suggestSearch(query, options, Pageable.ofSize(10));

        assertNotNull(results1);
        assertEquals(1, results1.size());
        assertEquals(zaehlstelleId.toString(), results1.getFirst().getId().toString());

        query = "z-123";
        List<ZaehlstelleEntity> results2 = zaehlstellenRepository.suggestSearch(query, options, Pageable.ofSize(10));

        assertNotNull(results2);
        assertEquals(1, results2.size());
        assertEquals(zaehlstelleId.toString(), results2.getFirst().getId().toString());
    }

    @Test
    public void testSuggestSearch_FindsZaehlstellenByKommentarOrZaehlungProjektname() {
        var SEARCH_QUERY = "Ludwigstr";
        ZaehlstelleEntity zaehlstelle1 = createDefaultZaehlstelle();
        zaehlstelle1.setKommentar(SEARCH_QUERY);
        updateSuchwoerterNeu(zaehlstelle1);
        UUID zaehlstelleId1 = zaehlstellenRepository.saveAndFlush(zaehlstelle1).getId();

        ZaehlstelleEntity zaehlstelle2 = createDefaultZaehlstelle();
        zaehlstelle2.getZaehlungen().getFirst().setProjektName(SEARCH_QUERY);
        updateSuchwoerterNeu(zaehlstelle2);
        UUID zaehlstelleId2 = zaehlstellenRepository.saveAndFlush(zaehlstelle2).getId();

        var options = new SearchAndFilterOptionsZaehlstelle();
        List<ZaehlstelleEntity> results1 = zaehlstellenRepository.suggestSearch(SEARCH_QUERY, options, Pageable.ofSize(10));

        assertNotNull(results1);
        assertEquals(2, results1.size());
        assertThat(results1.stream().map(BaseEntity::getId).toList().containsAll(List.of(zaehlstelleId1, zaehlstelleId2)));
        assertThat(results1.stream().map(BaseEntity::getId).toList().contains(zaehlstelle1.getZaehlungen().getFirst().getId()));
        assertThat(results1.stream().map(BaseEntity::getId).toList().contains(zaehlstelle2.getZaehlungen().getFirst().getId()));

    }

    @Test
    void testSuggestSearch_AppliesFiltersWhenQueryIsBlank() {
        ZaehlstelleEntity matchingZaehlstelle = createDefaultZaehlstelle();
        matchingZaehlstelle.setStadtbezirkNummer(1);
        matchingZaehlstelle.getZaehlungen().getFirst().setSonderzaehlung(true);
        updateSuchwoerterNeu(matchingZaehlstelle);
        UUID matchingId = zaehlstellenRepository.saveAndFlush(matchingZaehlstelle).getId();

        ZaehlstelleEntity otherDistrict = createDefaultZaehlstelle();
        otherDistrict.setStadtbezirkNummer(2);
        otherDistrict.getZaehlungen().getFirst().setSonderzaehlung(true);
        updateSuchwoerterNeu(otherDistrict);
        zaehlstellenRepository.saveAndFlush(otherDistrict);

        ZaehlstelleEntity notSonderZaehlung = createDefaultZaehlstelle();
        notSonderZaehlung.setStadtbezirkNummer(1);
        notSonderZaehlung.getZaehlungen().getFirst().setSonderzaehlung(false);
        updateSuchwoerterNeu(notSonderZaehlung);
        zaehlstellenRepository.saveAndFlush(notSonderZaehlung);

        var options = new SearchAndFilterOptionsZaehlstelle();
        options.setStadtbezirkNummern(List.of(1));
        options.setSonderzaehlung(true);
        List<ZaehlstelleEntity> results = zaehlstellenRepository.suggestSearch("", options, Pageable.unpaged());

        assertThat(results).extracting(ZaehlstelleEntity::getId).containsExactly(matchingId);

        List<ZaehlstelleSuggestSearchResult> suggestResults = zaehlstellenRepository.suggestSearchWithMatchingZaehlungen(
                "", options, Pageable.unpaged());
        assertThat(suggestResults).hasSize(1);
        assertThat(suggestResults.getFirst().getMatchingZaehlungen())
                .hasSize(1)
                .allMatch(ZaehlungEntity::getSonderzaehlung);
    }

    @Test
    void testSuggestSearchWithMatchingZaehlungen_ReturnsOnlyZaehlungenMatchingAllSearchTerms() {
        final ZaehlstelleEntity zaehlstelle = createDefaultZaehlstelle();
        final ZaehlungEntity matchingZaehlung = zaehlstelle.getZaehlungen().getFirst();
        matchingZaehlung.setProjektName("Morgenstern Eichenallee");

        final ZaehlungEntity partialMatch = createDefaultZaehlung();
        partialMatch.setProjektName("Morgenstern");
        zaehlstelle.setZaehlungen(List.of(matchingZaehlung, partialMatch));
        updateSuchwoerterNeu(zaehlstelle);
        final UUID zaehlstelleId = zaehlstellenRepository.saveAndFlush(zaehlstelle).getId();
        final UUID matchingZaehlungId = matchingZaehlung.getId();

        final List<ZaehlstelleSuggestSearchResult> results = zaehlstellenRepository.suggestSearchWithMatchingZaehlungen(
                "Morgenstern:* Eichenallee:*",
                new SearchAndFilterOptionsZaehlstelle(),
                Pageable.ofSize(10));

        assertThat(results).hasSize(1);
        assertThat(results.getFirst().getZaehlstelle().getId()).isEqualTo(zaehlstelleId);
        assertThat(results.getFirst().getMatchingZaehlungen())
                .extracting(ZaehlungEntity::getId)
                .containsExactly(matchingZaehlungId);
    }

    @Test
    void testSuggestSearch_FindsZaehlstelleByKommentarAndCustomSuchwoerter() {
        var SEARCH_QUERY = "Brunnenweg Sonnenblume";
        ZaehlstelleEntity zaehlstelle = createDefaultZaehlstelle();
        zaehlstelle.setKommentar("Brunnenweg");
        zaehlstelle.setCustomSuchwoerter(List.of("Sonnenblume"));
        updateSuchwoerterNeu(zaehlstelle);
        UUID zaehlstelleId = zaehlstellenRepository.saveAndFlush(zaehlstelle).getId();

        ZaehlstelleEntity zaehlstelleOhneAlleSuchbegriffe = createDefaultZaehlstelle();
        zaehlstelleOhneAlleSuchbegriffe.setKommentar("Brunnenweg");
        updateSuchwoerterNeu(zaehlstelleOhneAlleSuchbegriffe);
        zaehlstellenRepository.saveAndFlush(zaehlstelleOhneAlleSuchbegriffe);

        var options = new SearchAndFilterOptionsZaehlstelle();
        List<ZaehlstelleEntity> results = zaehlstellenRepository.suggestSearch(SEARCH_QUERY, options, Pageable.ofSize(10));

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals(zaehlstelleId, results.getFirst().getId());
    }

    @Test
    void testSuggestSearch_FindsZaehlstelleByProjektnameKreuzungsnameAndStrassenname() {
        var SEARCH_QUERY = "Morgenstern Eichenallee Lerchenweg";
        ZaehlstelleEntity zaehlstelle = createDefaultZaehlstelle();
        ZaehlungEntity zaehlung = zaehlstelle.getZaehlungen().getFirst();
        zaehlung.setProjektName("Projekt Morgenstern");
        zaehlung.setKreuzungsname("Eichenallee");
        zaehlung.getKnotenarme().getFirst().setStrassenname("Lerchenweg");
        updateSuchwoerterNeu(zaehlstelle);
        UUID zaehlstelleId = zaehlstellenRepository.saveAndFlush(zaehlstelle).getId();

        var options = new SearchAndFilterOptionsZaehlstelle();
        List<ZaehlstelleEntity> results = zaehlstellenRepository.suggestSearch(SEARCH_QUERY, options, Pageable.ofSize(10));

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals(zaehlstelleId, results.getFirst().getId());
    }

    @Test
    void testSuggestSearch_WithMatchingAndPartiallyMatchingZaehlungen() {
        var SEARCH_QUERY = "Leopooldstr.";

        ZaehlstelleEntity zaehlstelle = createDefaultZaehlstelle();
        zaehlstelle.setZaehlungen(new ArrayList<>());

        ZaehlungEntity matchingZaehlung = new ZaehlungEntity();
        matchingZaehlung.setProjektName("Matching");
        matchingZaehlung.setKreuzungsname(SEARCH_QUERY);
        matchingZaehlung.setWetter(Wetter.CLOUDY);
        matchingZaehlung.setZaehlart(Zaehlart.N);
        zaehlstelle.getZaehlungen().add(matchingZaehlung);

        ZaehlungEntity partiallyMatchingZaehlung1 = new ZaehlungEntity();
        partiallyMatchingZaehlung1.setProjektName("PartiallyMatching1");
        partiallyMatchingZaehlung1.setKreuzungsname(SEARCH_QUERY);
        partiallyMatchingZaehlung1.setWetter(Wetter.CLOUDY);
        partiallyMatchingZaehlung1.setZaehlart(Zaehlart.QJS);
        zaehlstelle.getZaehlungen().add(partiallyMatchingZaehlung1);

        ZaehlungEntity partiallyMatchingZaehlung2 = new ZaehlungEntity();
        partiallyMatchingZaehlung2.setProjektName("PartiallyMatching2");
        partiallyMatchingZaehlung2.setKreuzungsname(SEARCH_QUERY);
        partiallyMatchingZaehlung2.setWetter(Wetter.CLOUDY);
        partiallyMatchingZaehlung2.setZaehlart(Zaehlart.QJS);
        zaehlstelle.getZaehlungen().add(partiallyMatchingZaehlung2);

        updateSuchwoerterNeu(zaehlstelle);
        UUID zaehlstelleId = zaehlstellenRepository.saveAndFlush(zaehlstelle).getId();

        var options = new SearchAndFilterOptionsZaehlstelle();
        options.setWetter(List.of(Wetter.CLOUDY));
        options.setZaehlarten(List.of(Zaehlart.N));
        List<ZaehlstelleSuggestSearchResult> results = zaehlstellenRepository.suggestSearchWithMatchingZaehlungen(SEARCH_QUERY, options, Pageable.ofSize(10));

        assertNotNull(results);
        assertEquals(1, results.size());
        assertEquals(zaehlstelleId, results.getFirst().getZaehlstelle().getId());
        assertEquals(1, results.getFirst().getMatchingZaehlungen().size());
        assertEquals("Matching", results.getFirst().getMatchingZaehlungen().getFirst().getProjektName());
    }

    /**
     * Stellt sicher, dass eine Zählstelle nur dann als Treffer zurückgegeben wird, wenn
     * mindestens eine ihrer Zählungen die gesetzten Filter erfüllt. Als passende Zählungen
     * werden nur Zählungen zurückgegeben, die sowohl den Suchbegriff als auch die Filter erfüllen.
     */
    @Test
    void testSuggestSearchWithMatchingZaehlungen_RequiresFilteredZaehlungWhenFiltersAreSet() {
        final String searchQuery = "Suchziel";

        final ZaehlstelleEntity matchingZaehlstelle = createDefaultZaehlstelle();
        matchingZaehlstelle.setKommentar(searchQuery);
        matchingZaehlstelle.getZaehlungen().getFirst().setProjektName("Kein Zählungstreffer");
        matchingZaehlstelle.getZaehlungen().getFirst().setZaehlart(Zaehlart.N);
        updateSuchwoerterNeu(matchingZaehlstelle);
        final UUID matchingZstId = zaehlstellenRepository.saveAndFlush(matchingZaehlstelle).getId();

        final ZaehlstelleEntity matchingZaehlung = createDefaultZaehlstelle();
        matchingZaehlung.setKommentar("Kein Zählstellentreffer");
        matchingZaehlung.getZaehlungen().getFirst().setProjektName(searchQuery);
        matchingZaehlung.getZaehlungen().getFirst().setZaehlart(Zaehlart.N);
        updateSuchwoerterNeu(matchingZaehlung);
        final UUID matchingZaehlungMatchesFilterId = zaehlstellenRepository.saveAndFlush(matchingZaehlung).getId();
        final UUID matchingZaehlungId = matchingZaehlung.getZaehlungen().getFirst().getId();

        final ZaehlstelleEntity matchingZaehlungFailsFilter = createDefaultZaehlstelle();
        matchingZaehlungFailsFilter.setKommentar("Kein Zählstellentreffer");
        matchingZaehlungFailsFilter.getZaehlungen().getFirst().setProjektName(searchQuery);
        matchingZaehlungFailsFilter.getZaehlungen().getFirst().setZaehlart(Zaehlart.QJS);
        updateSuchwoerterNeu(matchingZaehlungFailsFilter);
        zaehlstellenRepository.saveAndFlush(matchingZaehlungFailsFilter);

        final ZaehlstelleEntity zaehlstelleMatchesWithoutFilteredZaehlung = createDefaultZaehlstelle();
        zaehlstelleMatchesWithoutFilteredZaehlung.setKommentar(searchQuery);
        zaehlstelleMatchesWithoutFilteredZaehlung.getZaehlungen().getFirst().setZaehlart(Zaehlart.QJS);
        updateSuchwoerterNeu(zaehlstelleMatchesWithoutFilteredZaehlung);
        zaehlstellenRepository.saveAndFlush(zaehlstelleMatchesWithoutFilteredZaehlung);

        final ZaehlstelleEntity zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlung = createDefaultZaehlstelle();
        zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlung.setKommentar("Kein Zählstellentreffer");
        final ZaehlungEntity matchingButUnfilteredZaehlung = zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlung.getZaehlungen().getFirst();
        matchingButUnfilteredZaehlung.setProjektName(searchQuery);
        matchingButUnfilteredZaehlung.setZaehlart(Zaehlart.QJS);
        final ZaehlungEntity separateFilteredZaehlung = createDefaultZaehlung();
        separateFilteredZaehlung.setZaehlart(Zaehlart.N);
        zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlung.setZaehlungen(List.of(matchingButUnfilteredZaehlung, separateFilteredZaehlung));
        updateSuchwoerterNeu(zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlung);
        final UUID zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlungId = zaehlstellenRepository
                .saveAndFlush(zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlung)
                .getId();

        final SearchAndFilterOptionsZaehlstelle options = new SearchAndFilterOptionsZaehlstelle();
        options.setZaehlarten(List.of(Zaehlart.N));
        final List<ZaehlstelleSuggestSearchResult> results = zaehlstellenRepository.suggestSearchWithMatchingZaehlungen(
                searchQuery + ":*", options, Pageable.ofSize(10));

        assertThat(results).extracting(result -> result.getZaehlstelle().getId())
                .containsExactlyInAnyOrder(matchingZstId, matchingZaehlungMatchesFilterId, zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlungId);
        assertThat(results).filteredOn(result -> result.getZaehlstelle().getId().equals(matchingZstId))
                .singleElement()
                .satisfies(result -> assertThat(result.getMatchingZaehlungen()).isEmpty());
        assertThat(results).filteredOn(result -> result.getZaehlstelle().getId().equals(matchingZaehlungMatchesFilterId))
                .singleElement()
                .satisfies(result -> assertThat(result.getMatchingZaehlungen())
                        .extracting(ZaehlungEntity::getId)
                        .containsExactly(matchingZaehlungId));
        assertThat(results).filteredOn(result -> result.getZaehlstelle().getId().equals(zaehlstelleWithUnfilteredSearchMatchAndFilteredZaehlungId))
                .singleElement()
                .satisfies(result -> assertThat(result.getMatchingZaehlungen()).isEmpty());
    }

    private void updateSuchwoerterNeu(ZaehlstelleEntity zaehlstelle) {
        zaehlstelle.setSuchwoerterNeu(SuchwoerterNeuUtil.generateSuchwoerterNeu(zaehlstelle));
        for (ZaehlungEntity z : zaehlstelle.getZaehlungen())
            z.setSuchwoerterNeu(SuchwoerterNeuUtil.generateSuchwoerterNeu(z));
    }

    private ZaehlstelleEntity createDefaultZaehlstelle() {
        ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setCreatedTime(LocalDateTime.now());
        zaehlstelle.setNummer("Z-123");
        zaehlstelle.setKommentar("Brücke über die Isar");
        zaehlstelle.setCustomSuchwoerter(List.of("eigener Zählstellenbegriff"));
        zaehlstelle.setZaehlungen(List.of(createDefaultZaehlung()));
        return zaehlstelle;
    }

    private ZaehlungEntity createDefaultZaehlung() {
        String[] customSuchwoerter = { "eigener Zählungsbegriff" };
        String[] geographie = { "Winter", "Filterwort" };
        String[] suchwoerter = { "Zählart Filter" };

        ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setCreatedTime(LocalDateTime.now());
        zaehlung.setProjektName("Projekt Isar");
        zaehlung.setProjektNummer("P-42");
        zaehlung.setKreuzungsname("Isarstraße und Brienner Straße");
        zaehlung.setKommentar("Hinweis Zählung");
        zaehlung.setZaehlsituation("Anfahrender Verkehr");
        zaehlung.setZaehlsituationErweitert("mit Radverkehr");
        zaehlung.setCustomSuchwoerter(List.of(customSuchwoerter));
        zaehlung.setGeographie(List.of(geographie));
        zaehlung.setSuchwoerter(List.of(suchwoerter));

        KnotenarmEntity knotenarm1 = new KnotenarmEntity();
        knotenarm1.setCreatedTime(LocalDateTime.now());
        knotenarm1.setNummer(1);
        knotenarm1.setStrassenname("Isarstraße");
        KnotenarmEntity knotenarm2 = new KnotenarmEntity();
        knotenarm2.setCreatedTime(LocalDateTime.now());
        knotenarm2.setNummer(2);
        knotenarm2.setStrassenname("Brienner Straße");
        zaehlung.setKnotenarme(List.of(knotenarm1, knotenarm2));
        return zaehlung;
    }

}
