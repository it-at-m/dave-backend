package de.muenchen.dave.services;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

/** Erzeugt die geordneten Suchwörter für Zählstellen, Zählungen und Messstellen. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SuchwoerterNeuGenerator {

    /**
     * Generiert die Suchwörter für eine Zählstelle-Entity.
     *
     * @param zaehlstelle die Entity
     * @return eindeutige Suchwörter in stabiler Reihenfolge
     */
    public static Set<String> generateSuchwoerterNeu(final ZaehlstelleEntity zaehlstelle) {
        final Set<String> suchwoerter = new LinkedHashSet<>();
        if (zaehlstelle != null) {
            CollectionUtils.emptyIfNull(zaehlstelle.getCustomSuchwoerter())
                    .forEach(suchwort -> addSuchwort(suchwoerter, suchwort));
            addSuchwort(suchwoerter, zaehlstelle.getNummer());
            addSuchwort(suchwoerter, zaehlstelle.getKommentar());
        }
        return suchwoerter;
    }

    /**
     * Generiert die Suchwörter für eine Zählung-Entity.
     *
     * @param zaehlung die Entity
     * @return eindeutige Suchwörter in stabiler Reihenfolge
     */
    public static Set<String> generateSuchwoerterNeu(final ZaehlungEntity zaehlung) {
        final Set<String> suchwoerter = new LinkedHashSet<>();
        if (zaehlung != null) {
            CollectionUtils.emptyIfNull(zaehlung.getCustomSuchwoerter())
                    .forEach(suchwort -> addSuchwort(suchwoerter, suchwort));
            addSuchwort(suchwoerter, zaehlung.getProjektName());
            addSuchwort(suchwoerter, zaehlung.getProjektNummer());
            addSuchwort(suchwoerter, zaehlung.getKreuzungsname());
            addSuchwort(suchwoerter, zaehlung.getKommentar());
            addSuchwort(suchwoerter, zaehlung.getZaehlsituation());
            addSuchwort(suchwoerter, zaehlung.getZaehlsituationErweitert());

            final var knotenarme = CollectionUtils.emptyIfNull(zaehlung.getKnotenarme());
            knotenarme.stream()
                    .filter(Objects::nonNull)
                    .map(KnotenarmEntity::getStrassenname)
                    .forEach(strassenname -> addSuchwort(suchwoerter, strassenname));
            addSuchwort(suchwoerter, getKnotenarmSuchwort(knotenarme.size()));
        }
        return suchwoerter;
    }

    /**
     * Generiert die Suchwörter für eine Messstelle-Entity.
     *
     * @param messstelle die Entity
     * @return eindeutige Suchwörter in stabiler Reihenfolge
     */
    public static Set<String> generateSuchwoerterNeu(final MessstelleEntity messstelle) {
        final Set<String> suchwoerter = new LinkedHashSet<>();
        if (messstelle != null) {
            addSuchwort(suchwoerter, messstelle.getMstId());
            addSuchwort(suchwoerter, messstelle.getName());
            CollectionUtils.emptyIfNull(messstelle.getCustomSuchwoerter())
                    .forEach(suchwort -> addSuchwort(suchwoerter, suchwort));
        }
        return suchwoerter;
    }

    private static String getKnotenarmSuchwort(final int anzahlKnotenarme) {
        return switch (anzahlKnotenarme) {
        case 2 -> "Querschnitt zweiarmig";
        case 3 -> "Einmündung dreiarmig";
        case 4 -> "Kreuzung vierarmig";
        case 5 -> "Kreuzung fünfarmig";
        case 6 -> "Kreuzung sechsarmig";
        case 7 -> "Kreuzung siebenarmig";
        case 8 -> "Kreuzung achtarmig";
        default -> null;
        };
    }

    /**
     * Fügt ein Suchwort der Menge hinzu, sofern es nicht leer oder nur aus Leerzeichen besteht.
     *
     * @param suchwoerter die Menge, der das Suchwort hinzugefügt wird
     * @param suchwort das hinzuzufügende Suchwort
     */
    private static void addSuchwort(final Set<String> suchwoerter, final String suchwort) {
        if (StringUtils.isNotBlank(suchwort)) {
            suchwoerter.add(suchwort);
        }
    }
}
