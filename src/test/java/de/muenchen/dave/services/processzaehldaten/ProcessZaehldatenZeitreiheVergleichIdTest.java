package de.muenchen.dave.services.processzaehldaten;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.dtos.OptionsDTO;
import de.muenchen.dave.domain.dtos.laden.ZeitauswahlDTO;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.enums.Zaehldauer;
import de.muenchen.dave.domain.enums.Zeitblock;
import de.muenchen.dave.domain.pdf.components.ZusatzinformationenZeitreihePdfComponent;
import de.muenchen.dave.domain.pdf.templates.ZeitreihePdf;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.ZeitauswahlService;
import de.muenchen.dave.services.pdfgenerator.FillZeitreihePdfBeanService;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ProcessZaehldatenZeitreiheVergleichIdTest {

    private static final UUID ALT_ID = UUID.fromString("abcdef00-0000-4000-8000-000000000001");
    private static final UUID VERGLEICH_ID = UUID.fromString("abcdef00-0000-4000-8000-000000000002");
    private static final UUID AKTUELL_ID = UUID.fromString("abcdef00-0000-4000-8000-000000000003");

    @Test
    void ermitteltDatumFuerUuidUnabhaengigVonGrossUndKleinschreibung() {
        final var stelle = zaehlstelle();
        final var options = new OptionsDTO();
        options.setIdVergleichszaehlungZeitreihe(VERGLEICH_ID.toString());
        assertThat(ProcessZaehldatenZeitreiheService.calculateOldestDate(stelle, AKTUELL_ID, options))
                .isEqualTo(LocalDate.of(2020, 1, 1));

        options.setIdVergleichszaehlungZeitreihe(VERGLEICH_ID.toString().toUpperCase(Locale.ROOT));
        assertThat(ProcessZaehldatenZeitreiheService.calculateOldestDate(stelle, AKTUELL_ID, options))
                .isEqualTo(LocalDate.of(2020, 1, 1));
    }

    @Test
    void ohneVergleichsIdBleibtDieBisherigeAuswahlErhalten() {
        assertThat(ProcessZaehldatenZeitreiheService.calculateOldestDate(zaehlstelle(), AKTUELL_ID, new OptionsDTO()))
                .isEqualTo(LocalDate.of(2015, 1, 1));
    }

    @Test
    void unbekannteOderUngueltigeIdFuehrtWeiterhinZuNoSuchElementException() {
        final var stelle = zaehlstelle();
        stelle.getZaehlungen().getFirst().setId(null);
        final var options = new OptionsDTO();
        options.setIdVergleichszaehlungZeitreihe(UUID.randomUUID().toString());
        assertThrows(NoSuchElementException.class, () -> ProcessZaehldatenZeitreiheService.calculateOldestDate(stelle, AKTUELL_ID, options));

        options.setIdVergleichszaehlungZeitreihe("keine-uuid");
        assertThrows(NoSuchElementException.class, () -> ProcessZaehldatenZeitreiheService.calculateOldestDate(stelle, AKTUELL_ID, options));
    }

    @Test
    void vergleichszaehlungBegrenztZeitreiheUndPdfKommentare() {
        final var stelle = zaehlstelle();
        final var aktuell = stelle.getZaehlungen().getLast();
        final var options = new OptionsDTO();
        options.setIdVergleichszaehlungZeitreihe(VERGLEICH_ID.toString());
        options.setZeitblock(Zeitblock.ZB_00_24);

        final var zeitauswahl = new ZeitauswahlDTO();
        zeitauswahl.setBlocks(Set.of(Zeitblock.ZB_00_24));
        zeitauswahl.setHours(Set.of());
        final var zeitauswahlService = mock(ZeitauswahlService.class);
        when(zeitauswahlService.determinePossibleZeitauswahl(anyString(), anyString())).thenReturn(zeitauswahl);
        final var zeitreiheService = new ProcessZaehldatenZeitreiheService(null, null, zeitauswahlService, null);

        assertThat(zeitreiheService.getFilteredAndSortedZaehlungenForZeitreihe(stelle, aktuell, options).toList())
                .extracting(ZaehlungEntity::getId).containsExactly(VERGLEICH_ID, AKTUELL_ID);

        final var pdf = new ZeitreihePdf();
        new FillZeitreihePdfBeanService(null, zeitreiheService, null, zeitauswahlService)
                .fillZusatzinformationenZeitreihe(pdf, aktuell, options, stelle);
        assertThat(pdf.getZusatzinformationenZeitreihe())
                .extracting(ZusatzinformationenZeitreihePdfComponent::getComment)
                .containsExactly("Vergleich", "Aktuell");
    }

    private static ZaehlstelleEntity zaehlstelle() {
        final var stelle = new ZaehlstelleEntity();
        stelle.setZaehlungen(List.of(
                zaehlung(ALT_ID, LocalDate.of(2015, 1, 1), "Alt"),
                zaehlung(VERGLEICH_ID, LocalDate.of(2020, 1, 1), "Vergleich"),
                zaehlung(AKTUELL_ID, LocalDate.of(2024, 1, 1), "Aktuell")));
        return stelle;
    }

    private static ZaehlungEntity zaehlung(final UUID id, final LocalDate datum, final String kommentar) {
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDatum(datum);
        zaehlung.setZaehlart(Zaehlart.N);
        zaehlung.setZaehldauer(Zaehldauer.DAUER_24_STUNDEN);
        zaehlung.setStatus(Status.ACTIVE);
        zaehlung.setSonderzaehlung(false);
        zaehlung.setKommentar(kommentar);
        return zaehlung;
    }
}
