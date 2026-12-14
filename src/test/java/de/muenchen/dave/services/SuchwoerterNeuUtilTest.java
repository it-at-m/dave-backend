package de.muenchen.dave.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import java.util.List;
import org.junit.jupiter.api.Test;

class SuchwoerterNeuUtilTest {

    /** Prüft die Generierung der neuen Suchwörter für eine Zählstelle. */
    @Test
    void testGenerateSuchwoerterNeu_onZaehlstelleEntity() {
        final KnotenarmEntity knotenarm = new KnotenarmEntity();
        knotenarm.setStrassenname("Straße");

        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setProjektName("Projekt");
        zaehlung.setProjektNummer("P1");
        zaehlung.setKreuzungsname("Kreuzung");
        zaehlung.setKommentar("Zählungskommentar");
        zaehlung.setZaehlsituation("Situation");
        zaehlung.setZaehlsituationErweitert("Erweiterte Situation");
        zaehlung.setKnotenarme(List.of(knotenarm));

        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setNummer("123");
        zaehlstelle.setKommentar("Stellenkommentar");
        zaehlstelle.setSuchwoerter(List.of("Suchwort"));
        zaehlstelle.setCustomSuchwoerter(List.of("benutzerdefiniert"));
        zaehlstelle.setZaehlungen(List.of(zaehlung));

        assertEquals(
                "benutzerdefiniert 123 Stellenkommentar",
                SuchwoerterNeuUtil.generateSuchwoerterNeu(zaehlstelle));
    }

    /** Prüft die Generierung der neuen Suchwörter für eine Messstelle. */
    @Test
    void testGenerateSuchwoerterNeu_onMessstelleEntity() {
        final MessstelleEntity messstelle = new MessstelleEntity();
        messstelle.setMstId("MST-1");
        messstelle.setName("Messstellenname");
        messstelle.setCustomSuchwoerter(List.of("benutzerdefiniert1", "benutzerdefiniert2"));

        assertEquals("MST-1 Messstellenname benutzerdefiniert1 benutzerdefiniert2", SuchwoerterNeuUtil.generateSuchwoerterNeu(messstelle));
    }

    /** Prüft die Generierung der neuen Suchwörter für eine Zählung. */
    @Test
    void testGenerateSuchwoerterNeu_onZaehlungEntity() {
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setCustomSuchwoerter(List.of("benutzerdefiniert"));
        zaehlung.setGeographie(List.of("Geographie"));
        zaehlung.setProjektName("Projekt");
        zaehlung.setProjektNummer("P1");
        zaehlung.setKreuzungsname("Kreuzung");
        zaehlung.setKommentar("Zählungskommentar");
        zaehlung.setZaehlsituation("Situation");
        zaehlung.setZaehlsituationErweitert("Erweiterte Situation");
        final KnotenarmEntity ersterKnotenarm = new KnotenarmEntity();
        ersterKnotenarm.setStrassenname("Straße 1");
        final KnotenarmEntity zweiterKnotenarm = new KnotenarmEntity();
        zweiterKnotenarm.setStrassenname("Straße 2");
        zaehlung.setKnotenarme(List.of(ersterKnotenarm, zweiterKnotenarm));

        assertEquals(
                "benutzerdefiniert Projekt P1 Kreuzung Zählungskommentar Situation Erweiterte Situation Straße 1 Straße 2 Querschnitt zweiarmig",
                SuchwoerterNeuUtil.generateSuchwoerterNeu(zaehlung));
    }

    /** Prüft, dass doppelte Suchwörter bei der Generierung nur einmal vorkommen. */
    @Test
    void testGenerateSuchwoerterNeu_ignoresDuplicateSearchWords() {
        final KnotenarmEntity knotenarm = new KnotenarmEntity();
        knotenarm.setStrassenname("Doppelt");

        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setCustomSuchwoerter(List.of("Doppelt", "Benutzerdefiniert", "Benutzerdefiniert"));
        zaehlung.setGeographie(List.of("Doppelt"));
        zaehlung.setProjektName("Projekt");
        zaehlung.setKreuzungsname("Projekt");
        zaehlung.setKnotenarme(List.of(knotenarm));

        assertEquals("Doppelt Benutzerdefiniert Projekt", SuchwoerterNeuUtil.generateSuchwoerterNeu(zaehlung));
    }

    @Test
    void testGenerateSuchwoerterNeu_returnsNullForNullEntity() {
        assertNull(SuchwoerterNeuUtil.generateSuchwoerterNeu((ZaehlstelleEntity) null));
        assertNull(SuchwoerterNeuUtil.generateSuchwoerterNeu((ZaehlungEntity) null));
        assertNull(SuchwoerterNeuUtil.generateSuchwoerterNeu((MessstelleEntity) null));
    }
}
