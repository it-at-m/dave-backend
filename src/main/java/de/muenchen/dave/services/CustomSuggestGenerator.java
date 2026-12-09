package de.muenchen.dave.services;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import java.util.LinkedHashSet;
import java.util.Set;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;

/** Erzeugt die vollständigen Texte, die als Suchvorschläge angeboten werden. */
public final class CustomSuggestGenerator {

    private CustomSuggestGenerator() {
    }

    /**
     * Erzeugt Vorschläge aus den relevanten Zählstellenfeldern.
     *
     * @param zaehlstelle Zählstelle
     * @return eindeutige Vorschlagstexte in stabiler Reihenfolge
     */
    public static Set<String> forZaehlstelle(final ZaehlstelleEntity zaehlstelle) {
        final Set<String> suggestions = new LinkedHashSet<>();
        if (zaehlstelle != null) {
            addAll(suggestions, zaehlstelle.getCustomSuchwoerter());
            add(suggestions, zaehlstelle.getNummer());
            add(suggestions, zaehlstelle.getKommentar());
        }
        return suggestions;
    }

    /**
     * Erzeugt Vorschläge aus den relevanten Zählungsfeldern.
     *
     * @param zaehlung Zählung
     * @return eindeutige Vorschlagstexte in stabiler Reihenfolge
     */
    public static Set<String> forZaehlung(final ZaehlungEntity zaehlung) {
        final Set<String> suggestions = new LinkedHashSet<>();
        if (zaehlung != null) {
            addAll(suggestions, zaehlung.getCustomSuchwoerter());
            add(suggestions, zaehlung.getProjektName());
            add(suggestions, zaehlung.getProjektNummer());
            add(suggestions, zaehlung.getKreuzungsname());
            add(suggestions, zaehlung.getKommentar());
            add(suggestions, zaehlung.getZaehlsituation());
            add(suggestions, zaehlung.getZaehlsituationErweitert());

            final var knotenarme = CollectionUtils.emptyIfNull(zaehlung.getKnotenarme());
            knotenarme.stream()
                    .filter(java.util.Objects::nonNull)
                    .map(KnotenarmEntity::getStrassenname)
                    .forEach(strassenname -> add(suggestions, strassenname));
            add(suggestions, getKnotenarmSuchwort(knotenarme.size()));
        }
        return suggestions;
    }

    /**
     * Erzeugt Vorschläge aus den relevanten Messstellenfeldern.
     *
     * @param messstelle Messstelle
     * @return eindeutige Vorschlagstexte in stabiler Reihenfolge
     */
    public static Set<String> forMessstelle(final MessstelleEntity messstelle) {
        final Set<String> suggestions = new LinkedHashSet<>();
        if (messstelle != null) {
            add(suggestions, messstelle.getMstId());
            add(suggestions, messstelle.getName());
            addAll(suggestions, messstelle.getCustomSuchwoerter());
        }
        return suggestions;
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

    private static void addAll(final Set<String> suggestions, final Iterable<String> words) {
        if (words != null) {
            words.forEach(word -> add(suggestions, word));
        }
    }

    private static void add(final Set<String> suggestions, final String word) {
        if (StringUtils.isNotBlank(word)) {
            suggestions.add(word);
        }
    }
}
