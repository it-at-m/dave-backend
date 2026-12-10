package de.muenchen.dave.repositories;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import java.sql.Connection;
import java.util.List;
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
class ZaehlstellenRepositoryCustomImplIntegrationTest {

    @Autowired
    private ZaehlstellenRepositoryCustomImpl repo;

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
            .withPassword("dave");

    @Autowired
    private DataSource dataSource;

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
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE custom_suggest, knotenarm, laengsverkehr, querungsverkehr, "
                    + "verkehrsbeziehung, zaehlung, zaehlstelle, messfaehigkeit, messquerschnitt, messstelle");
            statement.execute("""
                    INSERT INTO zaehlstelle (id, created_time, nummer, kommentar, custom_suchwoerter, suchwoerter)
                    VALUES (
                        '00000aaa-00aa-0000-a00a-aa0aa0000a01', CURRENT_TIMESTAMP, 'Z-123', 'Brücke über die Isar',
                        ARRAY['eigener Zählstellenbegriff'], ARRAY['Altstadt', 'Filterwort']
                    )
                    """);
            statement.execute("""
                    INSERT INTO zaehlung (
                        id, created_time, projekt_name, projekt_nummer, kreuzungsname, kommentar,
                        zaehlsituation, zaehlsituation_erweitert, custom_suchwoerter,
                        geographie, suchwoerter, zaehlstelle_id
                    ) VALUES (
                        '00000aaa-00aa-0000-a00a-aa0aa0000a02', CURRENT_TIMESTAMP, 'Projekt Isar', 'P-42',
                        'Isarstraße und Brienner Straße', 'Hinweis Zählung', 'Anfahrender Verkehr',
                        'mit Radverkehr', ARRAY['eigener Zählungsbegriff'], ARRAY['Zählart Filter'],
                        ARRAY['Winter', 'Filterwort'], '00000aaa-00aa-0000-a00a-aa0aa0000a01'
                    )
                    """);
            statement.execute("""
                    INSERT INTO knotenarm (id, created_time, zaehlung_id, nummer, strassenname)
                    VALUES
                        ('00000aaa-00aa-0000-a00a-aa0aa0000a11', CURRENT_TIMESTAMP, '00000aaa-00aa-0000-a00a-aa0aa0000a02', 1, 'Isarstraße'),
                        ('00000aaa-00aa-0000-a00a-aa0aa0000a12', CURRENT_TIMESTAMP, '00000aaa-00aa-0000-a00a-aa0aa0000a02', 2, 'Brienner Straße')
                    """);
            statement.execute("""
                    INSERT INTO messstelle (id, created_time, mst_id, name, custom_suchwoerter, suchwoerter)
                    VALUES (
                        '00000aaa-00aa-0000-a00a-aa0aa0000a03', CURRENT_TIMESTAMP, 'MST-123', 'Messstelle Isartor',
                        ARRAY['eigener Messstellenbegriff'], ARRAY['Altstadt', 'Filterwort']
                    )
                    """);
            statement.executeUpdate("""
                    UPDATE zaehlstelle
                    SET suchwoerter_neu = to_tsvector(
                        'simple', concat_ws(' ', nummer, kommentar, array_to_string(custom_suchwoerter, ' '))
                    )
                    """);
            statement.executeUpdate("""
                    UPDATE zaehlung
                    SET suchwoerter_neu = to_tsvector(
                        'simple', concat_ws(
                            ' ', projekt_name, projekt_nummer, kreuzungsname, kommentar,
                            zaehlsituation, zaehlsituation_erweitert,
                            array_to_string(custom_suchwoerter, ' '), array_to_string(geographie, ' ')
                        )
                    )
                    """);
        }
    }

    @Test
    void testSuggestSearch_WithZaehlstelleNummmerCaseInsensitive() {

        //        String query = "Brücke";
        String query = "Z-123";
        SearchAndFilterOptionsDTO options = new SearchAndFilterOptionsDTO();
        options.setSearchInZaehlstellen(true);
        options.setSearchInMessstellen(false);
        List<ZaehlstelleEntity> results1 = repo.suggestSearch(query, options, Pageable.ofSize(1));

        assertNotNull(results1);
        assertEquals(1, results1.size());
        assertEquals("00000aaa-00aa-0000-a00a-aa0aa0000a01", results1.getFirst().getId().toString());

        query = "z-123";
        List<ZaehlstelleEntity> results2 = repo.suggestSearch(query, options, Pageable.ofSize(1));

        assertNotNull(results2);
        assertEquals(1, results2.size());
        assertEquals("00000aaa-00aa-0000-a00a-aa0aa0000a01", results2.getFirst().getId().toString());
    }

}
