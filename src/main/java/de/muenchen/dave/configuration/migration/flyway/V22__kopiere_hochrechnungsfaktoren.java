package de.muenchen.dave.configuration.migration.flyway;

import java.sql.SQLException;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.springframework.stereotype.Component;

/**
 * Löst die Bewegungsbeziehungen von den Faktor-Stammdaten.
 *
 * Schemaänderung und Datenübernahme bleiben bewusst in einer Migration: Die neuen Spalten müssen
 * vor dem Kopieren angelegt und die alten Referenzen dürfen erst nach erfolgreicher Prüfung der
 * Kopien entfernt werden. PostgreSQL führt diese Schritte auf der Flyway-Connection in einer
 * Transaktion aus, sodass bei einem Fehler auch die Schemaänderungen zurückgerollt werden. Die
 * Sperre der Stammdatentabelle verhindert Änderungen der Kopierquelle während der Übernahme.
 */
@Component
public class V22__kopiere_hochrechnungsfaktoren extends BaseJavaMigration {

    @Override
    public void migrate(final Context context) throws SQLException {
        final String[][] tabellen = {
                { "laengsverkehr", "fkm1hrb05ggltuhimjirkwqwrlj" },
                { "querungsverkehr", "fkmylvb5lbj7sf2y4545mcitmvy" },
                { "verkehrsbeziehung", "fkjko55o3jxrulvde68pynglcnd" }
        };
        try (final var statement = context.getConnection().createStatement()) {
            // Während der Übernahme darf sich die gemeinsame Kopierquelle nicht ändern.
            statement.execute("LOCK TABLE hochrechnungsfaktor IN SHARE MODE");
            for (final var tabelle : tabellen) {
                final var name = tabelle[0];
                statement.execute("ALTER TABLE " + name
                        + " ADD COLUMN hochrechnungsfaktor_vorhanden boolean, ADD COLUMN hochrechnungsfaktor_matrix varchar(255), "
                        + "ADD COLUMN hochrechnungsfaktor_kfz double precision, ADD COLUMN hochrechnungsfaktor_sv double precision, ADD COLUMN hochrechnungsfaktor_gv double precision, "
                        + "ADD COLUMN hochrechnungsfaktor_active boolean, ADD COLUMN hochrechnungsfaktor_default_faktor boolean");
                try (final var result = statement.executeQuery("SELECT count(*) FROM " + name + " b LEFT JOIN hochrechnungsfaktor f "
                        + "ON f.id = b.hochrechnungsfaktor_id WHERE b.hochrechnungsfaktor_id IS NOT NULL AND f.id IS NULL")) {
                    result.next();
                    if (result.getLong(1) != 0) {
                        throw new SQLException("Fehlende Hochrechnungsfaktoren in " + name);
                    }
                }
                statement.executeUpdate("UPDATE " + name
                        + " b SET hochrechnungsfaktor_vorhanden = true, hochrechnungsfaktor_matrix = f.matrix, hochrechnungsfaktor_kfz = f.kfz, "
                        + "hochrechnungsfaktor_sv = f.sv, hochrechnungsfaktor_gv = f.gv, hochrechnungsfaktor_active = f.active, hochrechnungsfaktor_default_faktor = f.default_faktor "
                        + "FROM hochrechnungsfaktor f WHERE b.hochrechnungsfaktor_id = f.id");
                try (final var result = statement.executeQuery("SELECT count(*) FROM " + name + " b JOIN hochrechnungsfaktor f "
                        + "ON b.hochrechnungsfaktor_id = f.id WHERE b.hochrechnungsfaktor_vorhanden IS DISTINCT FROM true "
                        + "OR b.hochrechnungsfaktor_matrix IS DISTINCT FROM f.matrix OR b.hochrechnungsfaktor_kfz IS DISTINCT FROM f.kfz "
                        + "OR b.hochrechnungsfaktor_sv IS DISTINCT FROM f.sv OR b.hochrechnungsfaktor_gv IS DISTINCT FROM f.gv "
                        + "OR b.hochrechnungsfaktor_active IS DISTINCT FROM f.active OR b.hochrechnungsfaktor_default_faktor IS DISTINCT FROM f.default_faktor")) {
                    result.next();
                    if (result.getLong(1) != 0) {
                        throw new SQLException("Unvollständige Faktorübernahme in " + name);
                    }
                }
                statement.execute("ALTER TABLE " + name + " DROP CONSTRAINT " + tabelle[1]);
                statement.execute("DROP INDEX index_" + name + "_hochrechnungsfaktor_id");
                statement.execute("ALTER TABLE " + name + " DROP COLUMN hochrechnungsfaktor_id");
            }
        }
    }
}
