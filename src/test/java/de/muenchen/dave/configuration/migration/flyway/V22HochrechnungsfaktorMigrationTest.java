package de.muenchen.dave.configuration.migration.flyway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class V22HochrechnungsfaktorMigrationTest {

    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("dave").withUsername("dave").withPassword("dave");

    private static final List<String> TABELLEN = List.of("laengsverkehr", "querungsverkehr", "verkehrsbeziehung");
    private DriverManagerDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        final var schema = "test_" + UUID.randomUUID().toString().replace("-", "");
        final var admin = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        new JdbcTemplate(admin).execute("CREATE SCHEMA " + schema);
        dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl() + "&currentSchema=" + schema, POSTGRES.getUsername(), POSTGRES.getPassword());
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1__dave-Initialisierung.sql"),
                new ClassPathResource("db/migration/V16__create_zaehlstelle.sql")).execute(dataSource);
        jdbc = new JdbcTemplate(dataSource);
    }

    @Test
    void kopiertWerteUndEntferntReferenzen() throws Exception {
        jdbc.update("INSERT INTO hochrechnungsfaktor(id, created_time, matrix, kfz, sv, gv, active, default_faktor) "
                + "VALUES ('f1', now(), 'Matrix', 1.5, 2.5, NULL, true, false), ('f2', now(), NULL, NULL, NULL, NULL, NULL, NULL)");
        for (final var tabelle : TABELLEN) {
            jdbc.update("INSERT INTO " + tabelle + " (id, created_time, hochrechnungsfaktor_id) "
                    + "VALUES ('a', now(), 'f1'), ('b', now(), 'f1'), ('leer', now(), NULL), ('nullwerte', now(), 'f2')");
        }
        try (final var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            final var context = mock(Context.class);
            when(context.getConnection()).thenReturn(connection);
            new V22__kopiere_hochrechnungsfaktoren().migrate(context);
            connection.commit();
        }
        jdbc.update("UPDATE hochrechnungsfaktor SET kfz = 99 WHERE id = 'f1'");
        jdbc.update("DELETE FROM hochrechnungsfaktor");
        for (final var tabelle : TABELLEN) {
            final var rows = jdbc.queryForList("SELECT * FROM " + tabelle + " ORDER BY id");
            assertThat(rows).hasSize(4);
            assertThat(rows.get(0)).containsEntry("hochrechnungsfaktor_matrix", "Matrix").containsEntry("hochrechnungsfaktor_kfz", 1.5)
                    .containsEntry("hochrechnungsfaktor_sv", 2.5).containsEntry("hochrechnungsfaktor_gv", null)
                    .containsEntry("hochrechnungsfaktor_active", true)
                    .containsEntry("hochrechnungsfaktor_default_faktor", false).containsEntry("hochrechnungsfaktor_vorhanden", true);
            assertThat(rows.get(1)).containsEntry("hochrechnungsfaktor_kfz", 1.5);
            assertThat(rows.get(2)).containsEntry("hochrechnungsfaktor_vorhanden", null);
            assertThat(rows.get(3)).containsEntry("hochrechnungsfaktor_vorhanden", true).containsEntry("hochrechnungsfaktor_matrix", null);
            assertThat(rows.get(0)).doesNotContainKey("hochrechnungsfaktor_id");
        }
    }

    @Test
    void fehlerRolltSchemaUndDatenZurueck() throws Exception {
        jdbc.execute("ALTER TABLE verkehrsbeziehung DROP CONSTRAINT FKjko55o3jxrulvde68pynglcnd");
        jdbc.update("INSERT INTO verkehrsbeziehung (id, created_time, hochrechnungsfaktor_id) VALUES ('a', now(), 'fehlt')");
        try (final var connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            final var context = mock(Context.class);
            when(context.getConnection()).thenReturn(connection);
            assertThatThrownBy(() -> new V22__kopiere_hochrechnungsfaktoren().migrate(context))
                    .isInstanceOf(SQLException.class).hasMessageContaining("verkehrsbeziehung");
            connection.rollback();
        }
        for (final var tabelle : TABELLEN) {
            assertThat(jdbc.queryForList("SELECT * FROM " + tabelle).stream()
                    .flatMap(row -> row.keySet().stream())).doesNotContain("hochrechnungsfaktor_vorhanden");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM information_schema.columns WHERE table_schema = current_schema() "
                    + "AND table_name = ? AND column_name = 'hochrechnungsfaktor_id'", Integer.class, tabelle)).isEqualTo(1);
        }
    }
}
