package de.muenchen.dave.configuration.migration.flyway;

import de.muenchen.dave.domain.elasticsearch.PkwEinheit;
import de.muenchen.dave.domain.elasticsearch.Zaehlstelle;
import de.muenchen.dave.domain.elasticsearch.Zaehlung;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import de.muenchen.dave.domain.zaehlstellen.EmbeddablePkwEinheit;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.elasticsearch.core.ElasticsearchOperations;
import org.springframework.data.elasticsearch.core.query.Query;
import org.springframework.jdbc.core.namedparam.BeanPropertySqlParameterSource;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/** Übernimmt die in Elasticsearch gespeicherten PKW-Einheiten der migrierten Zählungen. */
@Component
@RequiredArgsConstructor
@Slf4j
public class V23__migrate_pkw_einheiten_from_elasticsearch extends BaseJavaMigration {

    private static final int BATCH_SIZE = 500;
    private static final int PAGE_SIZE = 500;

    private static final String UPDATE_PKW_EINHEIT_SQL = """
            UPDATE zaehlung
            SET pkw_einheit_pkw = :pkw,
                pkw_einheit_lkw = :lkw,
                pkw_einheit_lastzuege = :lastzuege,
                pkw_einheit_busse = :busse,
                pkw_einheit_kraftraeder = :kraftraeder,
                pkw_einheit_fahrradfahrer = :fahrradfahrer,
                pkw_einheit_fussgaenger = :fussgaenger
            WHERE id = :id
              AND pkw_einheit_pkw IS NULL
              AND pkw_einheit_lkw IS NULL
              AND pkw_einheit_lastzuege IS NULL
              AND pkw_einheit_busse IS NULL
              AND pkw_einheit_kraftraeder IS NULL
              AND pkw_einheit_fahrradfahrer IS NULL
              AND pkw_einheit_fussgaenger IS NULL
            """;

//    private final ElasticsearchOperations elasticsearchOperations;

//    @Override
//    public void migrate(final Context context) {
//        final var dataSource = new SingleConnectionDataSource(context.getConnection(), true);
//        final var jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
//        final Query query = Query.findAll();
//        query.setPageable(PageRequest.of(0, BATCH_SIZE));
//
//        // Scroll statt findAll, damit auch mehr als 10.000 Zählstellen verarbeitet werden.
//        try (final var searchHits = elasticsearchOperations.searchForStream(query, Zaehlstelle.class)) {
//            final var parameters = new ArrayList<SqlParameterSource>();
//            while (searchHits.hasNext()) {
//                final Zaehlstelle zaehlstelle = searchHits.next().getContent();
//                if (zaehlstelle.getZaehlungen() == null) {
//                    continue;
//                }
//                for (final Zaehlung zaehlung : zaehlstelle.getZaehlungen()) {
//                    if (zaehlung == null || zaehlung.getPkwEinheit() == null) {
//                        continue;
//                    }
//                    parameters.add(createParameterSource(zaehlung));
//                    if (parameters.size() >= BATCH_SIZE) {
//                        updateBatch(jdbcTemplate, parameters);
//                    }
//                }
//            }
//            updateBatch(jdbcTemplate, parameters);
//        }
//        log.info("PKW-Einheiten der Zählungen wurden nach PostgreSQL migriert");
//    }
    private final ZaehlstelleIndex zaehlstelleIndex;
    @Override
    public void migrate(final Context context) throws SQLException {
        final var dataSource = new SingleConnectionDataSource(context.getConnection(), true);
        final var jdbcTemplate = new NamedParameterJdbcTemplate(dataSource);
        Page<Zaehlstelle> page;
        int pageNumber = 0;

        do {
            page = zaehlstelleIndex.findAll(PageRequest.of(pageNumber, PAGE_SIZE));

            final var zaehlungenParameters = new ArrayList<SqlParameterSource>();

            for (final Zaehlstelle zaehlstelle : page.getContent()) {
                if (zaehlstelle.getZaehlungen() == null) {
                    continue;
                }
                for (final Zaehlung zaehlung : zaehlstelle.getZaehlungen()) {
                    if (zaehlung == null || zaehlung.getPkwEinheit() == null) {
                        continue;
                    }
                    zaehlungenParameters.add(createParameterSource(zaehlung));
                    if (zaehlungenParameters.size() >= PAGE_SIZE) {
                        updateBatch(jdbcTemplate, zaehlungenParameters);
                    }
                }
            }
            pageNumber++;
        } while (page.hasNext());

        log.info("Zaehlstellen wurden nach PostgreSQL migriert");
    }

    private MapSqlParameterSource createParameterSource(final Zaehlung zaehlung) {
        final PkwEinheit pkwEinheit = zaehlung.getPkwEinheit();

        return new MapSqlParameterSource()
                .addValue("id", zaehlung.getId())
                .addValue("pkw", pkwEinheit.getPkw())
                .addValue("lkw", pkwEinheit.getLkw())
                .addValue("lastzuege", pkwEinheit.getLastzuege())
                .addValue("busse", pkwEinheit.getBusse())
                .addValue("kraftraeder", pkwEinheit.getKraftraeder())
                .addValue("fahrradfahrer", pkwEinheit.getFahrradfahrer())
                .addValue("fussgaenger", pkwEinheit.getFussgaenger());
    }

    private void updateBatch(final NamedParameterJdbcTemplate jdbcTemplate, final ArrayList<SqlParameterSource> parameters) {
        if (!parameters.isEmpty()) {
            jdbcTemplate.batchUpdate(UPDATE_PKW_EINHEIT_SQL, parameters.toArray(SqlParameterSource[]::new));
            parameters.clear();
        }
    }
}
