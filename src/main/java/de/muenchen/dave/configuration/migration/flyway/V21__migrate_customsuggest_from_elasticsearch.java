package de.muenchen.dave.configuration.migration.flyway;

import de.muenchen.dave.domain.elasticsearch.CustomSuggest;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.data.elasticsearch.core.suggest.Completion;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/** Migriert die Suchvorschläge per Scroll-Stream aus Elasticsearch nach PostgreSQL. */
@Component
@RequiredArgsConstructor
@Slf4j
public class V21__migrate_customsuggest_from_elasticsearch extends BaseJavaMigration {

    private static final int PAGE_SIZE = 500;

    private static final String INSERT_CUSTOM_SUGGEST_SQL = """
            INSERT INTO custom_suggest (id, created_time, version, name, fkid, suggest)
            VALUES (:id, :createdTime, :version, :name, :fkid, :suggest)
            """;

    private final ElasticsearchOperations elasticsearchOperations;
    private static final Long INITIAL_VERSION = 0L;

    @Override
    public void migrate(final Context context) {
        final var dataSource = new SingleConnectionDataSource(context.getConnection(), true);
        final var jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
        // customSuggestIndex.findAll() begrenzt die Treffer auf 10.000,
        // kann daher für die Migration nicht verwendet werden.
        // Stattdessen wird elasticsearchOperations.searchForStream verwendet.
        final Query query = Query.findAll();
        query.setPageable(PageRequest.of(0, PAGE_SIZE));
        try (final var searchHits = elasticsearchOperations.searchForStream(query, CustomSuggest.class)) {
            final var parameters = new ArrayList<SqlParameterSource>();

            while (searchHits.hasNext()) {
                final CustomSuggest customSuggest = searchHits.next().getContent();
                log.info("Migration des CustomSuggest {}", customSuggest.getId());
                final Completion completion = customSuggest.getSuggest();
                final String[] inputs = completion == null ? null : completion.getInput();
                if (inputs != null && inputs.length > 0) {
                    // Erste Completion bekommt ID des CustomSuggest
                    parameters.add(createParameterSource(customSuggest, inputs[0], customSuggest.getId()));
                    // Alle weiteren Completions bekommen neue Random ID (sollte aber nicht vorkommen)
                    for (int i = 1; i < inputs.length; i++) {
                        parameters.add(createParameterSource(customSuggest, inputs[i], UUID.randomUUID().toString()));
                    }
                }

                if (parameters.size() >= PAGE_SIZE) {
                    insertBatch(jdbcTemplate, parameters);
                }
            }

            insertBatch(jdbcTemplate, parameters);
        }

        log.info("Suchvorschläge wurden nach PostgreSQL migriert");
    }

    private void insertBatch(
            final NamedParameterJdbcTemplate jdbcTemplate, final ArrayList<SqlParameterSource> parameters) {
        if (!parameters.isEmpty()) {
            jdbcTemplate.batchUpdate(INSERT_CUSTOM_SUGGEST_SQL, parameters.toArray(SqlParameterSource[]::new));
            parameters.clear();
        }
    }

    private MapSqlParameterSource createParameterSource(final CustomSuggest source, final String suggest, final String uuid) {
        //  Elasticsearch-IDs werden nicht übernommen, da ein Dokument mehrere Zielzeilen erzeugen kann.
        return new MapSqlParameterSource()
                .addValue("id", uuid)
                .addValue("createdTime", LocalDateTime.now())
                .addValue("version", INITIAL_VERSION)
                .addValue("name", source.getName())
                .addValue("fkid", source.getFkid())
                .addValue("suggest", suggest);
    }
}
