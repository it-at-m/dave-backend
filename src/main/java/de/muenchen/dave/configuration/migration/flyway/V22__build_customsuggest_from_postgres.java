package de.muenchen.dave.configuration.migration.flyway;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.SuchwoerterNeuGenerator;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.ResultSetExtractor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.stereotype.Component;

/** Baut den PostgreSQL CustomSuggest Bestand aus den relevanten Feldern der Quelltabellen auf. */
@Component
@Slf4j
public class V22__build_customsuggest_from_postgres extends BaseJavaMigration {

    private static final int BATCH_SIZE = 500;
    private static final long INITIAL_VERSION = 0L;

    private static final String SELECT_ZAEHLSTELLEN_SQL = """
            SELECT id, nummer, kommentar, custom_suchwoerter
            FROM zaehlstelle
            """;

    private static final String SELECT_ZAEHLUNGEN_SQL = """
            SELECT zl.id, zl.projekt_name, zl.projekt_nummer, zl.kreuzungsname, zl.kommentar,
                   zl.zaehlsituation, zl.zaehlsituation_erweitert, zl.custom_suchwoerter,
                   COALESCE(kn.strassennamen, ARRAY[]::varchar[]) AS strassennamen
            FROM zaehlung zl
            -- Sammelt die Straßennamen der Knotenarme je Zählung in der Reihenfolge ihrer Nummern.
            LEFT JOIN LATERAL (
                SELECT array_agg(kn.strassenname ORDER BY kn.nummer) AS strassennamen
                FROM knotenarm kn
                WHERE kn.zaehlung_id = zl.id
            ) kn ON true
            """;

    private static final String SELECT_MESSSTELLEN_SQL = """
            SELECT id, mst_id, name, custom_suchwoerter
            FROM messstelle
            """;

    private static final String INSERT_CUSTOM_SUGGEST_SQL = """
            INSERT INTO custom_suggest (id, created_time, version, name, fkid, suggest)
            VALUES (:id, :createdTime, :version, :name, :fkid, :suggest)
            """;

    @Override
    public void migrate(final Context context) {
        final var dataSource = new SingleConnectionDataSource(context.getConnection(), true);
        final var jdbcTemplate = new JdbcTemplate(dataSource);
        final var inserter = new SuggestionInserter(new NamedParameterJdbcTemplate(dataSource));

        // Eventuell bereits angelegte Altwerte werden durch den
        // vollständig aus den Quelldaten abgeleiteten Bestand ersetzt.
        jdbcTemplate.update("DELETE FROM custom_suggest");

        migrateZaehlstellen(jdbcTemplate, inserter);
        migrateZaehlungen(jdbcTemplate, inserter);
        migrateMessstellen(jdbcTemplate, inserter);
        inserter.flush();

        log.info("{} CustomSuggests wurden aus PostgreSQL-Quelldaten aufgebaut.", inserter.getInsertedCount());
    }

    private static void migrateZaehlstellen(final JdbcTemplate jdbcTemplate, final SuggestionInserter inserter) {
        jdbcTemplate.query(SELECT_ZAEHLSTELLEN_SQL, (ResultSetExtractor<Void>) resultSet -> {
            while (resultSet.next()) {
                log.info("Migration der CustomSuggests für Zählstelle {}", resultSet.getString("id"));
                final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
                zaehlstelle.setCustomSuchwoerter(readStringArray(resultSet, "custom_suchwoerter"));
                zaehlstelle.setNummer(resultSet.getString("nummer"));
                zaehlstelle.setKommentar(resultSet.getString("kommentar"));
                inserter.add(UUID.fromString(resultSet.getString("id")), SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlstelle));
            }
            return null;
        });
    }

    private static void migrateZaehlungen(final JdbcTemplate jdbcTemplate, final SuggestionInserter inserter) {
        jdbcTemplate.query(SELECT_ZAEHLUNGEN_SQL, (ResultSetExtractor<Void>) resultSet -> {
            while (resultSet.next()) {
                log.info("Migration der CustomSuggests für Zählung {}", resultSet.getString("id"));
                final ZaehlungEntity zaehlung = new ZaehlungEntity();
                zaehlung.setCustomSuchwoerter(readStringArray(resultSet, "custom_suchwoerter"));
                zaehlung.setProjektName(resultSet.getString("projekt_name"));
                zaehlung.setProjektNummer(resultSet.getString("projekt_nummer"));
                zaehlung.setKreuzungsname(resultSet.getString("kreuzungsname"));
                zaehlung.setKommentar(resultSet.getString("kommentar"));
                zaehlung.setZaehlsituation(resultSet.getString("zaehlsituation"));
                zaehlung.setZaehlsituationErweitert(resultSet.getString("zaehlsituation_erweitert"));
                zaehlung.setKnotenarme(readKnotenarme(resultSet, "strassennamen"));
                inserter.add(UUID.fromString(resultSet.getString("id")), SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlung));
            }
            return null;
        });
    }

    private static void migrateMessstellen(final JdbcTemplate jdbcTemplate, final SuggestionInserter inserter) {
        jdbcTemplate.query(SELECT_MESSSTELLEN_SQL, (ResultSetExtractor<Void>) resultSet -> {
            while (resultSet.next()) {
                log.info("Migration der CustomSuggests für Messstelle {}", resultSet.getString("id"));
                final MessstelleEntity messstelle = new MessstelleEntity();
                messstelle.setMstId(resultSet.getString("mst_id"));
                messstelle.setName(resultSet.getString("name"));
                messstelle.setCustomSuchwoerter(readStringArray(resultSet, "custom_suchwoerter"));
                inserter.add(UUID.fromString(resultSet.getString("id")), SuchwoerterNeuGenerator.generateSuchwoerterNeu(messstelle));
            }
            return null;
        });
    }

    private static List<KnotenarmEntity> readKnotenarme(final ResultSet resultSet, final String column) throws SQLException {
        final List<KnotenarmEntity> knotenarme = new ArrayList<>();
        for (final String strassenname : readStringArray(resultSet, column, true)) {
            final KnotenarmEntity knotenarm = new KnotenarmEntity();
            knotenarm.setStrassenname(strassenname);
            knotenarme.add(knotenarm);
        }
        return knotenarme;
    }

    private static List<String> readStringArray(final ResultSet resultSet, final String column) throws SQLException {
        return readStringArray(resultSet, column, false);
    }

    /**
     * Wandelt ein SQL-Array aus der angegebenen Ergebnisspalte in eine Java-Liste von Zeichenketten um.
     *
     * @param resultSet Ergebnismenge mit dem auszulesenden Array
     * @param column Name der Spalte mit dem SQL-Array
     * @param preserveNulls gibt an, ob NULL-Elemente in der Liste erhalten bleiben
     * @return die Array-Elemente als Liste von Zeichenketten
     * @throws SQLException wenn das SQL-Array nicht gelesen werden kann
     */
    private static List<String> readStringArray(final ResultSet resultSet, final String column, final boolean preserveNulls)
            throws SQLException {
        final Array sqlArray = resultSet.getArray(column);
        if (sqlArray == null) {
            return List.of();
        }

        try {
            final Object[] values = (Object[]) sqlArray.getArray();
            final List<String> strings = new ArrayList<>(values.length);
            for (final Object value : values) {
                if (value != null) {
                    strings.add(value.toString());
                } else if (preserveNulls) {
                    strings.add(null);
                }
            }
            return strings;
        } finally {
            sqlArray.free();
        }
    }

    private static class SuggestionInserter {

        private final NamedParameterJdbcTemplate jdbcTemplate;
        private final List<SqlParameterSource> parameters = new ArrayList<>(BATCH_SIZE);
        private long insertedCount;

        private SuggestionInserter(final NamedParameterJdbcTemplate jdbcTemplate) {
            this.jdbcTemplate = jdbcTemplate;
        }

        private void add(final UUID fkid, final Iterable<String> suggestions) {
            for (final String suggestion : suggestions) {
                parameters.add(new MapSqlParameterSource()
                        .addValue("id", UUID.randomUUID().toString())
                        .addValue("createdTime", LocalDateTime.now())
                        .addValue("version", INITIAL_VERSION)
                        .addValue("name", "suchwort")
                        .addValue("fkid", fkid.toString())
                        .addValue("suggest", suggestion));

                if (parameters.size() >= BATCH_SIZE) {
                    flush();
                }
            }
        }

        private void flush() {
            if (!parameters.isEmpty()) {
                jdbcTemplate.batchUpdate(INSERT_CUSTOM_SUGGEST_SQL, parameters.toArray(SqlParameterSource[]::new));
                insertedCount += parameters.size();
                parameters.clear();
            }
        }

        private long getInsertedCount() {
            return insertedCount;
        }
    }
}
