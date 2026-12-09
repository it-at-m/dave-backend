package de.muenchen.dave.configuration.migration.flyway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Testet die Migration, die CustomSuggests aus PostgreSQL-Daten erstellt. */
@Testcontainers
class V21BuildCustomsuggestFromPostgresTest {

    @SuppressWarnings("resource")
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("dave")
            .withUsername("dave")
            .withPassword("dave");

    private static DriverManagerDataSource dataSource;

    private final UUID zaehlstelleId = UUID.fromString("00000aaa-00aa-0000-a00a-aa0aa0000a01");
    private final UUID zaehlungId = UUID.fromString("00000aaa-00aa-0000-a00a-aa0aa0000a02");
    private final UUID messstelleId = UUID.fromString("00000aaa-00aa-0000-a00a-aa0aa0000a03");

    /**
     * Erstellt das Datenbankschema und die Quelltabellen für die Migrationstests.
     *
     * @throws Exception wenn die Datenbankinitialisierung fehlschlägt
     */
    @BeforeAll
    static void setUpDatabase() throws Exception {
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V20__create_customsuggest.sql"))
                .execute(dataSource);

        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("""
                    CREATE TABLE zaehlstelle (
                        id varchar(36) PRIMARY KEY,
                        nummer varchar(255),
                        kommentar varchar(255),
                        custom_suchwoerter text[],
                        suchwoerter text[]
                    )
                    """);
            statement.execute("""
                    CREATE TABLE zaehlung (
                        id varchar(36) PRIMARY KEY,
                        projekt_name varchar(255),
                        projekt_nummer varchar(255),
                        kreuzungsname varchar(255),
                        kommentar varchar(255),
                        zaehlsituation varchar(255),
                        zaehlsituation_erweitert varchar(255),
                        custom_suchwoerter text[],
                        geographie text[],
                        suchwoerter text[]
                    )
                    """);
            statement.execute("""
                    CREATE TABLE knotenarm (
                        id varchar(36) PRIMARY KEY,
                        zaehlung_id varchar(36) NOT NULL,
                        nummer integer NOT NULL,
                        strassenname varchar(255)
                    )
                    """);
            statement.execute("""
                    CREATE TABLE messstelle (
                        id varchar(36) PRIMARY KEY,
                        mst_id varchar(255),
                        name varchar(255),
                        custom_suchwoerter text[],
                        suchwoerter text[]
                    )
                    """);
        }
    }

    /**
     * Setzt die Datenbank zurück und fügt vor jedem Test repräsentative Quelldatensätze ein.
     *
     * @throws Exception wenn die Datenbank nicht zurückgesetzt oder befüllt werden kann
     */
    @BeforeEach
    void clearDatabaseAndInsertSources() throws Exception {
        try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE custom_suggest, knotenarm, zaehlung, zaehlstelle, messstelle");
            statement.execute("""
                    INSERT INTO zaehlstelle (id, nummer, kommentar, custom_suchwoerter, suchwoerter)
                    VALUES (
                        '00000aaa-00aa-0000-a00a-aa0aa0000a01', 'Z-123', 'Brücke über die Isar',
                        ARRAY['eigener Zählstellenbegriff'], ARRAY['Altstadt', 'Filterwort']
                    )
                    """);
            statement.execute("""
                    INSERT INTO zaehlung (
                        id, projekt_name, projekt_nummer, kreuzungsname, kommentar,
                        zaehlsituation, zaehlsituation_erweitert, custom_suchwoerter,
                        geographie, suchwoerter
                    ) VALUES (
                        '00000aaa-00aa-0000-a00a-aa0aa0000a02', 'Projekt Isar', 'P-42',
                        'Isarstraße und Brienner Straße', 'Hinweis Zählung', 'Anfahrender Verkehr',
                        'mit Radverkehr', ARRAY['eigener Zählungsbegriff'], ARRAY['Zählart Filter'],
                        ARRAY['Winter', 'Filterwort']
                    )
                    """);
            statement.execute("""
                    INSERT INTO knotenarm (id, zaehlung_id, nummer, strassenname)
                    VALUES
                        ('00000aaa-00aa-0000-a00a-aa0aa0000a11', '00000aaa-00aa-0000-a00a-aa0aa0000a02', 1, 'Isarstraße'),
                        ('00000aaa-00aa-0000-a00a-aa0aa0000a12', '00000aaa-00aa-0000-a00a-aa0aa0000a02', 2, 'Brienner Straße')
                    """);
            statement.execute("""
                    INSERT INTO messstelle (id, mst_id, name, custom_suchwoerter, suchwoerter)
                    VALUES (
                        '00000aaa-00aa-0000-a00a-aa0aa0000a03', 'MST-123', 'Messstelle Isartor',
                        ARRAY['eigener Messstellenbegriff'], ARRAY['Altstadt', 'Filterwort']
                    )
                    """);
        }
    }

    /**
     * Prüft, dass die Migration CustomSuggests nur aus relevanten Quellfeldern erstellt.
     *
     * @throws Exception wenn der Datenbankzugriff oder die Ausführung der Migration fehlschlägt
     */
    @Test
    void testMigration_BuildsCandidatesOnlyFromRelevantSourceFields() throws Exception {
        final var context = mock(Context.class);
        try (Connection connection = dataSource.getConnection()) {
            when(context.getConnection()).thenReturn(connection);
            new V21__build_customsuggest_from_postgres().migrate(context);
        }

        final Map<UUID, Set<String>> suggestionsBySource = readSuggestionsBySource();
        assertThat(suggestionsBySource.get(zaehlstelleId)).containsExactlyInAnyOrder(
                "Z-123", "Brücke über die Isar", "eigener Zählstellenbegriff");
        assertThat(suggestionsBySource.get(zaehlungId)).containsExactlyInAnyOrder(
                "eigener Zählungsbegriff",
                "Projekt Isar",
                "P-42",
                "Isarstraße und Brienner Straße",
                "Hinweis Zählung",
                "Anfahrender Verkehr",
                "mit Radverkehr",
                "Isarstraße",
                "Brienner Straße",
                "Querschnitt zweiarmig");
        assertThat(suggestionsBySource.get(messstelleId)).containsExactlyInAnyOrder(
                "MST-123", "Messstelle Isartor", "eigener Messstellenbegriff");

        assertThat(suggestionsBySource.values().stream().flatMap(Set::stream))
                .doesNotContain("Altstadt", "Filterwort", "Winter", "Zählart Filter");
    }

    /**
     * Prüft, dass die Migration ihre Änderungen nicht selbst bestätigt und den
     * Transaktionsabschluss Flyway überlässt.
     *
     * @throws Exception wenn der Datenbankzugriff oder die Ausführung der Migration fehlschlägt
     */
    @Test
    void testMigration_LeavesCommitAndRollbackToFlyway() throws Exception {
        final var context = mock(Context.class);
        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            when(context.getConnection()).thenReturn(connection);
            new V21__build_customsuggest_from_postgres().migrate(context);

            assertThat(countRows(connection)).isGreaterThan(0);
            connection.rollback();
        }

        assertThat(countRows()).isZero();
    }

    /**
     * Liest alle CustomSuggests und gruppiert sie nach Quell-ID.
     *
     * @return Suchvorschläge, gruppiert nach Quell-ID
     * @throws Exception wenn die Suchvorschläge nicht gelesen werden können
     */
    private Map<UUID, Set<String>> readSuggestionsBySource() throws Exception {
        final Map<UUID, Set<String>> result = new HashMap<>();
        try (Connection connection = dataSource.getConnection();
                var statement = connection.createStatement();
                var rows = statement.executeQuery("SELECT fkid, suggest FROM custom_suggest")) {
            while (rows.next()) {
                result.computeIfAbsent(UUID.fromString(rows.getString("fkid")), unused -> new HashSet<>())
                        .add(rows.getString("suggest"));
            }
        }
        return result;
    }

    /**
     * Gibt die Anzahl der CustomSuggests über eine neue Datenbankverbindung zurück.
     *
     * @return Anzahl der Zeilen in der Tabelle für CustomSuggests
     * @throws Exception wenn die Zeilenanzahl nicht gelesen werden kann
     */
    private long countRows() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            return countRows(connection);
        }
    }

    /**
     * Gibt die Anzahl der CustomSuggests über die angegebene Datenbankverbindung zurück.
     *
     * @param connection Datenbankverbindung für die Abfrage
     * @return Anzahl der Zeilen in der Tabelle für CustomSuggests
     * @throws Exception wenn die Zeilenanzahl nicht gelesen werden kann
     */
    private long countRows(final Connection connection) throws Exception {
        try (var statement = connection.createStatement();
                var resultSet = statement.executeQuery("SELECT COUNT(*) FROM custom_suggest")) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getLong(1);
        }
    }
}
