package de.muenchen.dave.services;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

public class SuchwoerterNeuUtil {

    /**
     * Generiert den Suchvektor für eine Zählstelle-Entity.
     *
     * @param zaehlstelle die Entity
     * @return Suchvektor
     */
    public static String generateSuchwoerterNeu(final ZaehlstelleEntity zaehlstelle) {
        if (zaehlstelle == null) {
            return null;
        }

        final Set<String> suchwoerter = new LinkedHashSet<>();
        CollectionUtils.emptyIfNull(zaehlstelle.getCustomSuchwoerter())
                .forEach(suchwort -> addSuchwort(suchwoerter, suchwort));
        addSuchwort(suchwoerter, zaehlstelle.getNummer());
        addSuchwort(suchwoerter, zaehlstelle.getKommentar());

        return String.join(" ", suchwoerter);
    }

    /**
     * Generiert den Suchvektor für eine Zählung-Entity.
     *
     * @param zaehlung die Entity
     * @return Suchvektor
     */
    public static String generateSuchwoerterNeu(final ZaehlungEntity zaehlung) {
        if (zaehlung == null) {
            return null;
        }

        final Set<String> suchwoerter = new LinkedHashSet<>();
        CollectionUtils.emptyIfNull(zaehlung.getCustomSuchwoerter())
                .forEach(suchwort -> addSuchwort(suchwoerter, suchwort));
        CollectionUtils.emptyIfNull(zaehlung.getGeographie())
                .forEach(geographie -> addSuchwort(suchwoerter, geographie));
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

        return String.join(" ", suchwoerter);
    }

    /**
     * Generiert den Suchvektor für eine Messstelle-Entity.
     *
     * @param messstelle die Entity
     * @return Suchvektor
     */
    public static String generateSuchwoerterNeu(final MessstelleEntity messstelle) {
        if (messstelle == null) {
            return null;
        }

        final Set<String> suchwoerter = new LinkedHashSet<>();
        addSuchwort(suchwoerter, messstelle.getMstId());
        addSuchwort(suchwoerter, messstelle.getName());
        CollectionUtils.emptyIfNull(messstelle.getCustomSuchwoerter())
                .forEach(suchwort -> addSuchwort(suchwoerter, suchwort));

        return String.join(" ", suchwoerter);
    }

    private static String getKnotenarmSuchwort(final int anzahlKnotenarme) { // TODO: use CustomSuggestGenerator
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

    private static void addSuchwort(final Set<String> suchwoerter, final String suchwort) {
        if (StringUtils.isNotBlank(suchwort)) {
            suchwoerter.add(suchwort);
        }
    }
}
