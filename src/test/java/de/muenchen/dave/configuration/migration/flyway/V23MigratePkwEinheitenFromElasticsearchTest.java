    package de.muenchen.dave.configuration.migration.flyway;

    import static org.assertj.core.api.Assertions.assertThat;
    import static org.mockito.ArgumentMatchers.any;
    import static org.mockito.ArgumentMatchers.eq;
    import static org.mockito.Mockito.mock;
    import static org.mockito.Mockito.verify;
    import static org.mockito.Mockito.verifyNoMoreInteractions;
    import static org.mockito.Mockito.when;

    import de.muenchen.dave.domain.elasticsearch.PkwEinheit;
    import de.muenchen.dave.domain.elasticsearch.Zaehlstelle;
    import de.muenchen.dave.domain.elasticsearch.Zaehlung;
    import java.math.BigDecimal;
    import java.sql.Connection;
    import java.util.ArrayList;
    import java.util.Arrays;
    import java.util.List;

    import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
    import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
    import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
    import org.flywaydb.core.api.migration.Context;
    import org.junit.jupiter.api.BeforeAll;
    import org.junit.jupiter.api.Test;
    import org.springframework.core.io.ClassPathResource;
    import org.springframework.data.domain.PageImpl;
    import org.springframework.data.domain.PageRequest;
    import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
    import org.springframework.data.elasticsearch.core.SearchHit;
    import org.springframework.data.elasticsearch.core.SearchHitsIterator;
    import org.springframework.data.elasticsearch.core.query.Query;
    import org.springframework.jdbc.datasource.DriverManagerDataSource;
    import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
    import org.springframework.test.context.bean.override.mockito.MockitoBean;
    import org.testcontainers.containers.PostgreSQLContainer;
    import org.testcontainers.junit.jupiter.Container;
    import org.testcontainers.junit.jupiter.Testcontainers;

    @Testcontainers
    class V23MigratePkwEinheitenFromElasticsearchTest {

        // Necessary for initialization migration beans of the test
        @MockitoBean
        private ZaehlstelleIndex elasticsearchZaehlstelleIndex;

        @MockitoBean
        private MessstelleIndex elasticsearchMessstelleIndex;

        @MockitoBean
        private CustomSuggestIndex customSuggestIndex;

        @SuppressWarnings("resource")
        @Container
        private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
                .withDatabaseName("dave")
                .withUsername("dave")
                .withPassword("dave");

        private static DriverManagerDataSource dataSource;

        @BeforeAll
        static void setUpDatabase() {
            dataSource = new DriverManagerDataSource(
                    POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V1__dave-Initialisierung.sql"))
                    .execute(dataSource);
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V16__create_zaehlstelle.sql"))
                    .execute(dataSource);
            new ResourceDatabasePopulator(new ClassPathResource("db/migration/V22__add_pkw_einheit_to_zaehlung.sql"))
                    .execute(dataSource);
        }

        @Test
        void migriertWerteOhneBestehendeSnapshotsZuUeberschreibenUndRespektiertTransaktion() throws Exception {
            final var einheit = new PkwEinheit();
            einheit.setPkw(new BigDecimal("1.00"));
            einheit.setLkw(new BigDecimal("2.00"));
            einheit.setLastzuege(new BigDecimal("4.00"));
            einheit.setBusse(new BigDecimal("3.50"));
            einheit.setKraftraeder(new BigDecimal("0.50"));
            einheit.setFahrradfahrer(new BigDecimal("0.30"));
            einheit.setFussgaenger(new BigDecimal("0.20"));
            final var teilweiseEinheit = new PkwEinheit();
            teilweiseEinheit.setPkw(BigDecimal.ONE);
            final var zaehlstelle = new Zaehlstelle();
            zaehlstelle.setZaehlungen(Arrays.asList(
                    zaehlung("1", einheit), zaehlung("2", einheit), zaehlung("3", null),
                    zaehlung("4", teilweiseEinheit),
                    zaehlung("nicht-in-postgres", einheit), null));
            final var ohneZaehlungen = new Zaehlstelle();
            final var index = mock(ZaehlstelleIndex.class);
            when(index.findAll(PageRequest.of(0, 500)))
                    .thenReturn(new PageImpl<>(List.of(zaehlstelle, ohneZaehlungen), PageRequest.of(0, 500), 1));

            try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                statement.executeUpdate("INSERT INTO zaehlung (id, created_time, version) VALUES ('1', CURRENT_TIMESTAMP, 0), ('2', CURRENT_TIMESTAMP, 0), ('3', CURRENT_TIMESTAMP, 0), ('4', CURRENT_TIMESTAMP, 0)");
                statement.executeUpdate("UPDATE zaehlung SET pkw_einheit_lkw = 9 WHERE id = '2'");
                connection.setAutoCommit(false);
                final var context = mock(Context.class);
                when(context.getConnection()).thenReturn(connection);

                new V23__migrate_pkw_einheiten_from_elasticsearch(index).migrate(context);

                verify(index).findAll(PageRequest.of(0, 500));
                verifyNoMoreInteractions(index);

                try (var rows = statement.executeQuery("SELECT * FROM zaehlung WHERE id = '1'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getBigDecimal("pkw_einheit_pkw")).isEqualByComparingTo("1.00");
                    assertThat(rows.getBigDecimal("pkw_einheit_lkw")).isEqualByComparingTo("2.00");
                    assertThat(rows.getBigDecimal("pkw_einheit_lastzuege")).isEqualByComparingTo("4.00");
                    assertThat(rows.getBigDecimal("pkw_einheit_busse")).isEqualByComparingTo("3.50");
                    assertThat(rows.getBigDecimal("pkw_einheit_kraftraeder")).isEqualByComparingTo("0.50");
                    assertThat(rows.getBigDecimal("pkw_einheit_fahrradfahrer")).isEqualByComparingTo("0.30");
                    assertThat(rows.getBigDecimal("pkw_einheit_fussgaenger")).isEqualByComparingTo("0.20");
                }
                try (var rows = statement.executeQuery("SELECT * FROM zaehlung WHERE id = '2'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getBigDecimal("pkw_einheit_lkw")).isEqualByComparingTo("9.00");
                    assertThat(rows.getBigDecimal("pkw_einheit_pkw")).isNull();
                }
                try (var rows = statement.executeQuery("SELECT * FROM zaehlung WHERE id = '3'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getBigDecimal("pkw_einheit_pkw")).isNull();
                }
                try (var rows = statement.executeQuery("SELECT * FROM zaehlung WHERE id = '4'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getBigDecimal("pkw_einheit_pkw")).isEqualByComparingTo("1.00");
                    assertThat(rows.getBigDecimal("pkw_einheit_fussgaenger")).isNull();
                }
                connection.rollback();
                try (var rows = statement.executeQuery("SELECT pkw_einheit_pkw FROM zaehlung WHERE id = '1'")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getBigDecimal(1)).isNull();
                }
            }
        }

//        @Test
//        void verarbeitetMehrAlsEinenBatch() throws Exception {
//            final var einheit = new PkwEinheit();
//            einheit.setPkw(BigDecimal.ONE);
//            final var zaehlungen = new ArrayList<Zaehlung>();
//            try (Connection connection = dataSource.getConnection();
//                    var insert = connection.prepareStatement("INSERT INTO zaehlung (id) VALUES (?)")) {
//                for (int i = 0; i < 501; i++) {
//                    final String id = String.valueOf(i);
//                    insert.setString(1, id);
//                    insert.addBatch();
//                    zaehlungen.add(zaehlung(id, einheit));
//                }
//                insert.executeBatch();
//                final var zaehlstelle = new Zaehlstelle();
//                zaehlstelle.setZaehlungen(zaehlungen);
//                final var operations = mock(ElasticsearchOperations.class);
//                searchHits(operations, List.of(zaehlstelle));
//                final var context = mock(Context.class);
//                when(context.getConnection()).thenReturn(connection);
//
//                new V23__migrate_pkw_einheiten_from_elasticsearch(operations).migrate(context);
//
//                try (var statement = connection.createStatement();
//                        var rows = statement.executeQuery("SELECT COUNT(*) FROM zaehlung WHERE pkw_einheit_pkw = 1")) {
//                    assertThat(rows.next()).isTrue();
//                    assertThat(rows.getInt(1)).isEqualTo(501);
//                }
//            }
//        }

        private Zaehlung zaehlung(final String id, final PkwEinheit einheit) {
            final var zaehlung = new Zaehlung();
            zaehlung.setId(id);
            zaehlung.setPkwEinheit(einheit);
            return zaehlung;
        }

        @SuppressWarnings("unchecked")
        private SearchHitsIterator<Zaehlstelle> searchHits(final ElasticsearchOperations operations, final List<Zaehlstelle> zaehlstellen) {
            final SearchHitsIterator<Zaehlstelle> hits = mock(SearchHitsIterator.class);
            final var iterator = zaehlstellen.iterator();
            when(hits.hasNext()).thenAnswer(invocation -> iterator.hasNext());
            when(hits.next()).thenAnswer(invocation -> {
                final SearchHit<Zaehlstelle> hit = mock(SearchHit.class);
                when(hit.getContent()).thenReturn(iterator.next());
                return hit;
            });
            when(operations.searchForStream(any(Query.class), eq(Zaehlstelle.class))).thenReturn(hits);
            return hits;
        }
    }
