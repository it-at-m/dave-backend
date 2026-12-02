package de.muenchen.dave.configuration.migration.flyway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.elasticsearch.CustomSuggest;
import java.sql.Connection;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.flywaydb.core.api.migration.Context;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.SearchHit;
import org.springframework.data.elasticsearch.core.SearchHitsIterator;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.data.elasticsearch.core.suggest.Completion;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class V21MigrateCustomsuggestFromElasticsearchTest {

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
        new ResourceDatabasePopulator(new ClassPathResource("db/migration/V20__create_customsuggest.sql"))
                .execute(dataSource);
    }

    @BeforeEach
    void clearDatabase() throws Exception {
        try (Connection connection = dataSource.getConnection();
                var statement = connection.createStatement()) {
            statement.execute("TRUNCATE TABLE custom_suggest");
        }
    }

    /**
     * Prüft, dass Vorschläge aus Elasticsearch in einzelne Datenbankeinträge überführt
     * werden und die Migration die Transaktionsverwaltung Flyway überlässt.
     */
    @Test
    void testMigration_WithHits() throws Exception {
        final var elasticsearchOperations = mock(ElasticsearchOperations.class);
        final var context = mock(Context.class);
        final var fkid = UUID.randomUUID().toString();
        final var searchHits = mockSearchHits(elasticsearchOperations);
        final var firstHit = searchHit(new CustomSuggest(
                "00000aaa-00aa-0000-a00a-aa0aa0000a01", "suchwort", fkid, new Completion(new String[] { "Altstadt", "München" })));
        final var secondHit = searchHit(new CustomSuggest("00000aaa-00aa-0000-a00a-aa0aa0000a02", "anderer-name", null, null));
        final var thirdHit = searchHit(new CustomSuggest("00000aaa-00aa-0000-a00a-aa0aa0000a03", "leer", fkid, new Completion(new String[0])));
        when(searchHits.hasNext()).thenReturn(true, true, true, false);
        when(searchHits.next()).thenReturn(firstHit, secondHit, thirdHit);

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            when(context.getConnection()).thenReturn(connection);
            new V21__migrate_customsuggest_from_elasticsearch(elasticsearchOperations).migrate(context);

            try (var statement = connection.createStatement();
                    var rows = statement.executeQuery("SELECT * FROM custom_suggest ORDER BY suggest")) {
                for (final var input : List.of("Altstadt", "München")) {
                    assertThat(rows.next()).isTrue();
                    assertThat(rows.getString("name")).isEqualTo("suchwort");
                    assertThat(rows.getString("fkid")).isEqualTo(fkid);
                    assertThat(rows.getString("suggest")).isEqualTo(input);
                    assertThat(UUID.fromString(rows.getString("id"))).isNotNull();
                    assertThat(rows.getTimestamp("created_time")).isNotNull();
                    assertThat(rows.getLong("version")).isZero();
                }
                assertThat(rows.next()).isFalse();
            }

            // The Flyway-managed connection owns commit/rollback; the migration must not commit it.
            connection.rollback();
            assertThat(countRows(connection)).isZero();
        }

        verify(elasticsearchOperations)
                .searchForStream(any(Query.class), eq(CustomSuggest.class));
    }

    /**
     * Prüft, dass ein leerer Elasticsearch-Index keine Custom-Suggest-Einträge erzeugt.
     */
    @Test
    void testMigration_WithEmptyIndex() throws Exception {
        final var elasticsearchOperations = mock(ElasticsearchOperations.class);
        final var context = mock(Context.class);
        final var searchHits = mockSearchHits(elasticsearchOperations);
        when(searchHits.hasNext()).thenReturn(false);

        try (Connection connection = dataSource.getConnection()) {
            when(context.getConnection()).thenReturn(connection);
            new V21__migrate_customsuggest_from_elasticsearch(elasticsearchOperations).migrate(context);
        }

        assertThat(countRows()).isZero();
        verify(elasticsearchOperations)
                .searchForStream(any(Query.class), eq(CustomSuggest.class));
    }

    /**
     * Prüft, dass die Migration auch mehr Dokumente als das standardmäßige
     * Elasticsearch-Ergebnisfenster von 10.000 Datensätzen verarbeitet.
     */
    @Test
    void testMigration_WithMoreThanElasticsearchDefaultResultWindow() throws Exception {
        final var elasticsearchOperations = mock(ElasticsearchOperations.class);
        final var context = mock(Context.class);
        final var searchHits = mockSearchHits(elasticsearchOperations);
        final int documentCount = 10_001;
        final var migratedDocuments = new AtomicInteger();
        final var currentContent = new AtomicReference<CustomSuggest>();
        final SearchHit<CustomSuggest> hit = mock(SearchHit.class);
        when(hit.getContent()).thenAnswer(invocation -> currentContent.get());

        when(searchHits.hasNext()).thenAnswer(invocation -> migratedDocuments.get() < documentCount);
        when(searchHits.next()).thenAnswer(invocation -> {
            migratedDocuments.incrementAndGet();
            currentContent.set(new CustomSuggest(
                    UUID.randomUUID().toString(), "suchwort", null, new Completion(new String[] { "Altstadt" })));
            return hit;
        });

        try (Connection connection = dataSource.getConnection()) {
            when(context.getConnection()).thenReturn(connection);
            new V21__migrate_customsuggest_from_elasticsearch(elasticsearchOperations).migrate(context);
        }

        assertThat(countRows()).isEqualTo(documentCount);
    }

    private SearchHitsIterator<CustomSuggest> mockSearchHits(final ElasticsearchOperations elasticsearchOperations) {
        final SearchHitsIterator<CustomSuggest> searchHits = mock(SearchHitsIterator.class);
        when(elasticsearchOperations.searchForStream(any(Query.class), eq(CustomSuggest.class)))
                .thenReturn(searchHits);
        return searchHits;
    }

    @SuppressWarnings("unchecked")
    private SearchHit<CustomSuggest> searchHit(final CustomSuggest content) {
        final SearchHit<CustomSuggest> hit = mock(SearchHit.class);
        when(hit.getContent()).thenReturn(content);
        return hit;
    }

    private long countRows() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            return countRows(connection);
        }
    }

    private long countRows(final Connection connection) throws Exception {
        try (var statement = connection.createStatement();
                var resultSet = statement.executeQuery("SELECT COUNT(*) FROM custom_suggest")) {
            assertThat(resultSet.next()).isTrue();
            return resultSet.getLong(1);
        }
    }
}
