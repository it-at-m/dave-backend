package de.muenchen.dave.services;

import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import java.util.List;
import org.junit.jupiter.api.Test;

class SuchwoerterNeuGeneratorTest {

    /**
     * Prüft, dass für eine Zählstelle nur Freitext-Suchwörter, Nummer und Kommentar verwendet werden.
     * <p>
     * Nicht relevante Felder werden ignoriert und doppelte Freitext-Suchwörter nur einmal ausgegeben.
     */
    @Test
    void testForZaehlstelle_IncludesOnlyRelevantFieldsAndReturnsOrderedUniqueWords() {
        final var zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setNummer("Z-123");
        zaehlstelle.setKommentar("Brücke Isar");
        zaehlstelle.setCustomSuchwoerter(List.of("Freitext", "Freitext", " "));
        // Folgende Felder sind NICHT Teil der Suggestions:
        zaehlstelle.setStadtbezirk("Altstadt-Lehel");
        zaehlstelle.setSuchwoerter(List.of("Altstadt", "Lehel"));

        assertThat(SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlstelle))
                .containsExactly("Freitext", "Z-123", "Brücke Isar");
    }

    /**
     * Prüft die relevanten Suggestion-Werte einer Zählung einschließlich vollständiger Straßennamen.
     * <p>
     * Geographie, Wetter und reguläre Suchwörter dürfen nicht in den Suggestions enthalten sein.
     */
    @Test
    void testForZaehlung_IncludesOnlyRelevantFieldsAndKeepsWholeTextValues() {
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setCustomSuchwoerter(List.of("Freitext"));
        zaehlung.setProjektName("Projekt Isar 2025");
        zaehlung.setProjektNummer("P1");
        zaehlung.setKreuzungsname("Kreuzung");
        zaehlung.setKommentar("Kommentar");
        zaehlung.setZaehlsituation("Situation");
        zaehlung.setZaehlsituationErweitert("Erweiterte Situation");
        zaehlung.setKnotenarme(List.of(knotenarm("Isarstraße"), knotenarm("Brienner Straße")));
        // Folgende Felder sind NICHT Teil der Suggestions:
        zaehlung.setGeographie(List.of("Kfz"));
        zaehlung.setWetter(de.muenchen.dave.domain.enums.Wetter.SUNNY);
        zaehlung.setSuchwoerter(List.of("Sommer", "Sonderzählung"));

        assertThat(SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlung))
                .containsExactly(
                        "Freitext",
                        "Projekt Isar 2025",
                        "P1",
                        "Kreuzung",
                        "Kommentar",
                        "Situation",
                        "Erweiterte Situation",
                        "Isarstraße",
                        "Brienner Straße",
                        "Querschnitt zweiarmig");
    }

    /**
     * Prüft, dass für eine Messstelle ID, Name und benutzerdefinierte Suchwörter verwendet werden,
     * während Filterdaten und reguläre Suchwörter ausgeschlossen bleiben.
     */
    @Test
    void testForMessstelle_IncludesIdNameAndCustomWordsButNotFilterDataOrRegularWords() {
        final var messstelle = new MessstelleEntity();
        messstelle.setMstId("MST-123");
        messstelle.setName("Messstelle Isartor");
        messstelle.setCustomSuchwoerter(List.of("Freitext"));
        // Folgende Felder sind NICHT Teil der Suggestions:
        messstelle.setStadtbezirkNummer(1);
        messstelle.setDetektierteVerkehrsart(de.muenchen.dave.domain.enums.Verkehrsart.KFZ);
        messstelle.setSuchwoerter(List.of("Altstadt"));

        assertThat(SuchwoerterNeuGenerator.generateSuchwoerterNeu(messstelle))
                .containsExactly("MST-123", "Messstelle Isartor", "Freitext");
    }

    @Test
    void testGenerateSuchwoerterNeu_forNullEntity_returnsEmptySet() {
        assertThat(SuchwoerterNeuGenerator.generateSuchwoerterNeu((ZaehlstelleEntity) null)).isEmpty();
        assertThat(SuchwoerterNeuGenerator.generateSuchwoerterNeu((ZaehlungEntity) null)).isEmpty();
        assertThat(SuchwoerterNeuGenerator.generateSuchwoerterNeu((MessstelleEntity) null)).isEmpty();
    }

    private static KnotenarmEntity knotenarm(final String strassenname) {
        final var knotenarm = new KnotenarmEntity();
        knotenarm.setStrassenname(strassenname);
        return knotenarm;
    }
}
