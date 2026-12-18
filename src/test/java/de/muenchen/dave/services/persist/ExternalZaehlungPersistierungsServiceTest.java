package de.muenchen.dave.services.persist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.Hochrechnung;
import de.muenchen.dave.domain.Laengsverkehr;
import de.muenchen.dave.domain.Querungsverkehr;
import de.muenchen.dave.domain.Verkehrsbeziehung;
import de.muenchen.dave.domain.Zeitintervall;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.external.ExternalKnotenarmDTO;
import de.muenchen.dave.domain.dtos.external.ExternalLaengsverkehrDTO;
import de.muenchen.dave.domain.dtos.external.ExternalQuerungsverkehrDTO;
import de.muenchen.dave.domain.dtos.external.ExternalVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.external.ExternalZaehlungDTO;
import de.muenchen.dave.domain.enums.Bewegungsrichtung;
import de.muenchen.dave.domain.enums.FahrbewegungKreisverkehr;
import de.muenchen.dave.domain.enums.Himmelsrichtung;
import de.muenchen.dave.domain.enums.Wetter;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.enums.Zaehldauer;
import de.muenchen.dave.domain.mapper.ZeitintervallMapper;
import de.muenchen.dave.domain.zaehlstellen.HochrechnungsfaktorCopy;
import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.domain.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.exceptions.InvalidExternalZaehlungException;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import de.muenchen.dave.services.SanitizationService;
import de.muenchen.dave.services.ZaehlstelleService;
import de.muenchen.dave.services.security.AuthorizationService;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

/**
 * Unit-Tests für die Methode setAdditionalDataToZeitintervall der Klasse
 * ExternalZaehlungPersistierungsService.
 *
 * Es werden verschiedene Pfade getestet:
 * - FJS -> Laengsverkehr
 * - QU -> Querungsverkehr
 * - Kreuzung (isKreuzung=true) -> Verkehrsbeziehung mit von/nach/strassenseite
 * - Kreisverkehr ohne gesetzte Fahrbewegungsattribute -> fehlende Fahrbewegung
 */
@ExtendWith(MockitoExtension.class)
class ExternalZaehlungPersistierungsServiceTest {

    @Mock
    private ZaehlstelleService zaehlstelleService;

    @Mock
    private ZeitintervallPersistierungsService zeitintervallPersistierungsService;

    @Mock
    private ZeitintervallMapper zeitintervallMapper;

    private ExternalZaehlungPersistierungsService service;

    @Mock
    private SecurityContextInformationExtractorService securityContextInformationExtractorService;

    @BeforeEach
    void setUp() {
        // Erzeuge ein Spy-Objekt, so dass einzelne Hilfsmethoden (z.B. createHochrechnung)
        // bei Bedarf gestubbt werden können.
        service = Mockito
                .spy(new ExternalZaehlungPersistierungsService(zaehlstelleService, zeitintervallPersistierungsService, zeitintervallMapper,
                        new SanitizationService(), new AuthorizationService(zaehlstelleService, securityContextInformationExtractorService)));
    }

    @Test
    void externeHochrechnungVerwendetGespeicherteKopieStattDto() {
        final var faktor = new HochrechnungsfaktorDTO();
        faktor.setKfz(2.0);
        faktor.setSv(3.0);
        faktor.setGv(4.0);
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setId(UUID.randomUUID());
        beziehung.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(faktor));
        faktor.setKfz(99.0);
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(UUID.randomUUID());
        zaehlung.setZaehlart(Zaehlart.N);
        zaehlung.setZaehldauer(Zaehldauer.DAUER_24_STUNDEN);
        zaehlung.setVerkehrsbeziehungen(List.of(beziehung));
        final var dto = new ExternalVerkehrsbeziehungDTO();
        dto.setId(beziehung.getId().toString());
        dto.setIsKreuzung(true);
        dto.setHochrechnungsfaktor(faktor);
        final var intervall = new Zeitintervall();
        intervall.setPkw(1);
        intervall.setLkw(2);
        intervall.setLastzuege(3);
        intervall.setBusse(4);
        intervall.setKraftraeder(5);
        intervall.setFahrradfahrer(6);
        intervall.setFussgaenger(7);

        final var result = service.setAdditionalDataToZeitintervall(intervall, zaehlung, dto);
        assertEquals(BigDecimal.valueOf(2.0), result.getHochrechnung().getFaktorKfz());
        assertEquals(BigDecimal.valueOf(3.0), result.getHochrechnung().getFaktorSv());
        assertEquals(BigDecimal.valueOf(4.0), result.getHochrechnung().getFaktorGv());
    }

    @Test
    void testSetAdditionalDataToZeitintervall_Laengsverkehr_FJS() {
        // Vorbereitung: Zeitintervall, Zaehlung und ExternalLaengsverkehrDTO vorbereiten
        final var zeitintervall = new Zeitintervall();
        zeitintervall.setStartUhrzeit(LocalDateTime.now());
        zeitintervall.setEndeUhrzeit(LocalDateTime.now().plusHours(1));

        final var zaehlung = new ZaehlungEntity();
        final var zaehlungId = UUID.randomUUID();
        zaehlung.setId(zaehlungId);
        // FJS führt zur Erzeugung von Laengsverkehr
        zaehlung.setZaehlart(Zaehlart.FJS);
        zaehlung.setZaehldauer(Zaehldauer.DAUER_24_STUNDEN);

        final var external = new ExternalLaengsverkehrDTO();
        final var bewegungsbeziehungId = UUID.randomUUID().toString();
        external.setId(bewegungsbeziehungId);
        final var beziehung = new de.muenchen.dave.domain.zaehlstellen.LaengsverkehrEntity();
        beziehung.setId(UUID.fromString(bewegungsbeziehungId));
        zaehlung.setLaengsverkehre(List.of(beziehung));
        external.setKnotenarm(5);
        external.setRichtung(null);
        external.setStrassenseite(null);

        // Stub createHochrechnung, um eine Vorhersagbarkeit der Hochrechnung zu haben
        final var hochrechnung = new Hochrechnung();
        hochrechnung.setFaktorKfz(BigDecimal.valueOf(2.5));
        doReturn(hochrechnung).when(service).createHochrechnung(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

        // Ausführung
        final var result = service.setAdditionalDataToZeitintervall(zeitintervall, zaehlung, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(zaehlungId, result.getZaehlungId());
        assertEquals(UUID.fromString(bewegungsbeziehungId), result.getBewegungsbeziehungId());
        assertSame(hochrechnung, result.getHochrechnung());

        final Laengsverkehr laengs = result.getLaengsverkehr();
        assertNotNull(laengs, "Laengsverkehr sollte für FJS gesetzt werden");
        assertEquals(external.getKnotenarm(), laengs.getKnotenarm());
        assertEquals(external.getRichtung(), laengs.getRichtung());
        assertEquals(external.getStrassenseite(), laengs.getStrassenseite());
    }

    @Test
    void testSetAdditionalDataToZeitintervall_Querungsverkehr_QU() {
        // Vorbereitung: Zeitintervall, Zaehlung und ExternalQuerungsverkehrDTO vorbereiten
        final var zeitintervall = new Zeitintervall();
        zeitintervall.setStartUhrzeit(LocalDateTime.now());
        zeitintervall.setEndeUhrzeit(LocalDateTime.now().plusHours(1));

        final var zaehlung = new ZaehlungEntity();
        final var zaehlungId = UUID.randomUUID();
        zaehlung.setId(zaehlungId);
        // QU führt zur Erzeugung von Querungsverkehr
        zaehlung.setZaehlart(Zaehlart.QU);
        zaehlung.setZaehldauer(Zaehldauer.DAUER_24_STUNDEN);

        final var external = new ExternalQuerungsverkehrDTO();
        final var bewegungsbeziehungId = UUID.randomUUID().toString();
        external.setId(bewegungsbeziehungId);
        final var beziehung = new QuerungsverkehrEntity();
        beziehung.setId(UUID.fromString(bewegungsbeziehungId));
        zaehlung.setQuerungsverkehre(List.of(beziehung));
        external.setKnotenarm(7);
        external.setRichtung(null);

        // Stub createHochrechnung
        final var hochrechnung = new Hochrechnung();
        doReturn(hochrechnung).when(service).createHochrechnung(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

        // Ausführung
        final var result = service.setAdditionalDataToZeitintervall(zeitintervall, zaehlung, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(zaehlungId, result.getZaehlungId());
        assertEquals(UUID.fromString(bewegungsbeziehungId), result.getBewegungsbeziehungId());
        assertSame(hochrechnung, result.getHochrechnung());

        final Querungsverkehr q = result.getQuerungsverkehr();
        assertNotNull(q, "Querungsverkehr sollte für QU gesetzt werden");
        assertEquals(external.getKnotenarm(), q.getKnotenarm());
        assertEquals(external.getRichtung(), q.getRichtung());
    }

    @Test
    void testSetAdditionalDataToZeitintervall_Verkehrsbeziehung_Kreuzung() {
        // Vorbereitung: Zeitintervall, Zaehlung und ExternalVerkehrsbeziehungDTO (Kreuzung)
        final var zeitintervall = new Zeitintervall();
        zeitintervall.setStartUhrzeit(LocalDateTime.now());
        zeitintervall.setEndeUhrzeit(LocalDateTime.now().plusHours(1));

        final var zaehlung = new ZaehlungEntity();
        final var zaehlungId = UUID.randomUUID();
        zaehlung.setId(zaehlungId);
        // Wähle eine Zaehlart, die nicht FJS und nicht QU ist (z.B. "N")
        zaehlung.setZaehlart(Zaehlart.N);
        zaehlung.setZaehldauer(Zaehldauer.DAUER_24_STUNDEN);

        final var external = new ExternalVerkehrsbeziehungDTO();
        final var bewegungsbeziehungId = UUID.randomUUID().toString();
        external.setId(bewegungsbeziehungId);
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setId(UUID.fromString(bewegungsbeziehungId));
        zaehlung.setVerkehrsbeziehungen(List.of(beziehung));
        // Kreuzungspfad
        external.setIsKreuzung(Boolean.TRUE);
        external.setVon(1);
        external.setNach(2);
        external.setStrassenseite(null);

        // Stub createHochrechnung
        final var hochrechnung = new Hochrechnung();
        doReturn(hochrechnung).when(service).createHochrechnung(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

        // Ausführung
        final var result = service.setAdditionalDataToZeitintervall(zeitintervall, zaehlung, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(zaehlungId, result.getZaehlungId());
        assertEquals(UUID.fromString(bewegungsbeziehungId), result.getBewegungsbeziehungId());
        assertSame(hochrechnung, result.getHochrechnung());

        final Verkehrsbeziehung v = result.getVerkehrsbeziehung();
        assertNotNull(v, "Verkehrsbeziehung sollte für Kreuzung gesetzt werden");
        assertEquals(external.getVon(), v.getVon());
        assertEquals(external.getNach(), v.getNach());
        assertEquals(external.getStrassenseite(), v.getStrassenseite());
    }

    @Test
    void testSetAdditionalDataToZeitintervall_Verkehrsbeziehung_Kreisverkehr_KeineFahrbewegung() {
        // Vorbereitung: Zeitintervall, Zaehlung und ExternalVerkehrsbeziehungDTO (Kreisverkehr ohne Flags)
        final var zeitintervall = new Zeitintervall();
        zeitintervall.setStartUhrzeit(LocalDateTime.now());
        zeitintervall.setEndeUhrzeit(LocalDateTime.now().plusHours(1));

        final var zaehlung = new ZaehlungEntity();
        final var zaehlungId = UUID.randomUUID();
        zaehlung.setId(zaehlungId);
        // Wähle eine Zaehlart, die nicht FJS und nicht QU ist (z.B. "N")
        zaehlung.setZaehlart(Zaehlart.N);
        zaehlung.setZaehldauer(Zaehldauer.DAUER_24_STUNDEN);

        final var external = new ExternalVerkehrsbeziehungDTO();
        final var bewegungsbeziehungId = UUID.randomUUID().toString();
        external.setId(bewegungsbeziehungId);
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setId(UUID.fromString(bewegungsbeziehungId));
        zaehlung.setVerkehrsbeziehungen(List.of(beziehung));
        // Kreisverkehrspfad (isKreuzung=false), aber keine Hinein/Heraus/Vorbei Flags gesetzt
        external.setIsKreuzung(Boolean.FALSE);
        external.setKnotenarm(42);
        external.setHinein(Boolean.FALSE);
        external.setHeraus(Boolean.FALSE);
        external.setVorbei(Boolean.FALSE);

        // Stub createHochrechnung
        final var hochrechnung = new Hochrechnung();
        doReturn(hochrechnung).when(service).createHochrechnung(ArgumentMatchers.any(), ArgumentMatchers.any(), ArgumentMatchers.any());

        // Ausführung
        final var result = service.setAdditionalDataToZeitintervall(zeitintervall, zaehlung, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(zaehlungId, result.getZaehlungId());
        assertEquals(UUID.fromString(bewegungsbeziehungId), result.getBewegungsbeziehungId());
        assertSame(hochrechnung, result.getHochrechnung());

        final Verkehrsbeziehung v = result.getVerkehrsbeziehung();
        assertNotNull(v, "Verkehrsbeziehung sollte gesetzt werden (Knotenarm)");
        assertEquals(external.getKnotenarm(), v.getVon());
        // Da keine Fahrbewegung gesetzt wurde, sollte das Attribut fahrbewegungKreisverkehr null sein
        assertNull(v.getFahrbewegungKreisverkehr(), "Keine Fahrbewegung gesetzt -> FahrbewegungKreisverkehr sollte null sein");
    }

    @Test
    void testCreateVerkehrsbeziehungForZeitintervall_KreuzungTrue() {
        // Vorbereitung: Kreuzungspfad (isKreuzung = true)
        final var external = new ExternalVerkehrsbeziehungDTO();
        external.setIsKreuzung(Boolean.TRUE);
        external.setVon(10);
        external.setNach(11);
        external.setStrassenseite(Himmelsrichtung.N);

        // Ausführung
        final var result = service.createVerkehrsbeziehungForZeitintervall(Zaehlart.N, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(external.getVon(), result.getVon());
        assertEquals(external.getNach(), result.getNach());
        assertEquals(external.getStrassenseite(), result.getStrassenseite());
        // Bei Kreuzung darf kein Fahrbewegungswert gesetzt sein
        assertNull(result.getFahrbewegungKreisverkehr());
    }

    @Test
    void testCreateVerkehrsbeziehungForZeitintervall_ZaehlartQJS_TreatedAsKreuzung() {
        // Vorbereitung: Zaehlart QU sollte ebenfalls den Kreuzungspfad verwenden
        final var external = new ExternalVerkehrsbeziehungDTO();
        // isKreuzung bleibt null/false
        external.setVon(20);
        external.setNach(21);
        external.setStrassenseite(Himmelsrichtung.SW);

        // Ausführung
        final var result = service.createVerkehrsbeziehungForZeitintervall(Zaehlart.QJS, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(external.getVon(), result.getVon());
        assertEquals(external.getNach(), result.getNach());
        assertEquals(external.getStrassenseite(), result.getStrassenseite());
        assertNull(result.getFahrbewegungKreisverkehr());
    }

    @Test
    void testCreateVerkehrsbeziehungForZeitintervall_Kreisverkehr_Hinein() {
        // Vorbereitung: Kreisverkehrspfad mit HINEIN gesetzt
        final var external = new ExternalVerkehrsbeziehungDTO();
        external.setIsKreuzung(Boolean.FALSE);
        external.setKnotenarm(99);
        external.setHinein(Boolean.TRUE);
        external.setHeraus(Boolean.FALSE);
        external.setVorbei(Boolean.FALSE);

        // Ausführung
        final var result = service.createVerkehrsbeziehungForZeitintervall(Zaehlart.N, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(external.getKnotenarm(), result.getVon());
        assertEquals(FahrbewegungKreisverkehr.HINEIN, result.getFahrbewegungKreisverkehr());
        // Bei Kreisverkehr ist 'nach' nicht gesetzt
        assertNull(result.getNach());
    }

    @Test
    void testCreateVerkehrsbeziehungForZeitintervall_Kreisverkehr_NoFlags_NullFahrbewegung() {
        // Vorbereitung: Kreisverkehrspfad ohne gesetzte Fahrbewegung
        final var external = new ExternalVerkehrsbeziehungDTO();
        external.setIsKreuzung(Boolean.FALSE);
        external.setKnotenarm(123);
        external.setHinein(Boolean.FALSE);
        external.setHeraus(Boolean.FALSE);
        external.setVorbei(Boolean.FALSE);

        // Ausführung
        final var result = service.createVerkehrsbeziehungForZeitintervall(Zaehlart.N, external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(external.getKnotenarm(), result.getVon());
        // Keine Fahrbewegung gesetzt -> null
        assertNull(result.getFahrbewegungKreisverkehr());
    }

    @Test
    void testCreateLaengsverkehrForZeitintervall_AllFields() {
        // Vorbereitung: Alle Felder gesetzt
        final var external = new ExternalLaengsverkehrDTO();
        external.setKnotenarm(3);
        external.setRichtung(Bewegungsrichtung.EIN);
        external.setStrassenseite(Himmelsrichtung.NO);

        // Ausführung
        final var result = service.createLaengsverkehrForZeitintervall(external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(external.getKnotenarm(), result.getKnotenarm());
        assertEquals(external.getRichtung(), result.getRichtung());
        assertEquals(external.getStrassenseite(), result.getStrassenseite());
    }

    @Test
    void testCreateLaengsverkehrForZeitintervall_NullFields() {
        // Vorbereitung: Alle Felder null
        final var external = new ExternalLaengsverkehrDTO();
        external.setKnotenarm(null);
        external.setRichtung(null);
        external.setStrassenseite(null);

        // Ausführung
        final var result = service.createLaengsverkehrForZeitintervall(external);

        // Überprüfung
        assertNotNull(result);
        assertNull(result.getKnotenarm());
        assertNull(result.getRichtung());
        assertNull(result.getStrassenseite());
    }

    @Test
    void testCreateQuerungsverkehrForZeitintervall_AllFields() {
        // Vorbereitung: Alle Felder gesetzt
        final var external = new ExternalQuerungsverkehrDTO();
        external.setKnotenarm(8);
        external.setRichtung(Himmelsrichtung.S);

        // Ausführung
        final var result = service.createQuerungsverkehrForZeitintervall(external);

        // Überprüfung
        assertNotNull(result);
        assertEquals(external.getKnotenarm(), result.getKnotenarm());
        assertEquals(external.getRichtung(), result.getRichtung());
    }

    @Test
    void testCreateQuerungsverkehrForZeitintervall_NullFields() {
        // Vorbereitung: Alle Felder null
        final var external = new ExternalQuerungsverkehrDTO();
        external.setKnotenarm(null);
        external.setRichtung(null);

        // Ausführung
        final var result = service.createQuerungsverkehrForZeitintervall(external);

        // Überprüfung
        assertNotNull(result);
        assertNull(result.getKnotenarm());
        assertNull(result.getRichtung());
    }

    @Test
    void testSaveZaehlung_noBewegungsbeziehungen_callsErneuereOnly() throws Exception {
        // Vorbereitung
        final var dto = new ExternalZaehlungDTO();
        final var id = UUID.randomUUID();
        dto.setId(id);
        dto.setDatum(null);
        dto.setZaehlart(Zaehlart.N);
        dto.setWetter(Wetter.SUNNY);
        dto.setZaehlsituation("normal");
        dto.setLaengsverkehr(null);
        dto.setQuerungsverkehr(null);
        dto.setVerkehrsbeziehungen(null);

        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlstelle.getZaehlungen().add(zaehlung);

        doReturn(zaehlstelle).when(zaehlstelleService).getZaehlstelleByZaehlungId(id);
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);

        // Ausführung
        final var backend = service.saveZaehlung(dto);

        // Überprüfung
        assertNotNull(backend);
        assertEquals(id, backend.getId());
        // Zaehlung in Zaehlstelle sollte aktualisiert worden sein
        assertEquals(Wetter.SUNNY, zaehlstelle.getZaehlungen().get(0).getWetter());
        assertEquals("normal", zaehlstelle.getZaehlungen().get(0).getZaehlsituation());

        // Verifiziere Interaktionen
        Mockito.verify(zaehlstelleService, times(1)).getZaehlstelleByZaehlungId(id);
        Mockito.verify(zaehlstelleService, times(1)).erneuereZaehlstelle(zaehlstelle);
        Mockito.verifyNoInteractions(zeitintervallPersistierungsService);
    }

    @Test
    void testSaveZaehlung_withBewegungsbeziehungen_persistsAndDeletesZeitintervalle() throws Exception {
        // Vorbereitung
        final var bewegungsId = UUID.randomUUID().toString();
        final var dto = new ExternalZaehlungDTO();
        final var id = UUID.randomUUID();
        dto.setId(id);
        dto.setDatum(null);
        dto.setZaehlart(Zaehlart.N);
        dto.setWetter(Wetter.RAINY);
        dto.setZaehlsituation("changed");

        final var ev = new ExternalVerkehrsbeziehungDTO();
        ev.setId(bewegungsId);
        final var ziDto = new de.muenchen.dave.domain.dtos.ZeitintervallDTO();
        ziDto.setPkw(2);
        ev.setZeitintervalle(java.util.Collections.singletonList(ziDto));
        dto.setVerkehrsbeziehungen(java.util.Collections.singletonList(ev));
        dto.setLaengsverkehr(null);
        dto.setQuerungsverkehr(null);

        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setId(UUID.fromString(bewegungsId));
        zaehlung.getVerkehrsbeziehungen().add(beziehung);
        zaehlstelle.getZaehlungen().add(zaehlung);

        when(zaehlstelleService.getZaehlstelleByZaehlungId(id)).thenReturn(zaehlstelle);
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);

        // Mock: Mapping vom DTO zum Domain-Zeitintervall
        final var mappedZeitintervall = new Zeitintervall();
        mappedZeitintervall.setPkw(2);
        when(zeitintervallMapper.zeitintervallDtoToZeitintervall(ziDto)).thenReturn(mappedZeitintervall);

        // Spy: setAdditionalDataToZeitintervall stubben, um IDs und Hochrechnung zu liefern
        final var persistedZeitintervall = new Zeitintervall();
        persistedZeitintervall.setPkw(2);
        doReturn(persistedZeitintervall).when(service).setAdditionalDataToZeitintervall(mappedZeitintervall, zaehlung, ev);

        // Ausführung
        final var backend = service.saveZaehlung(dto);

        // Überprüfung
        assertNotNull(backend);
        assertEquals(id, backend.getId());

        // Verifiziere, dass delete mit der Liste der Bewegungs-IDs aufgerufen wurde
        Mockito.verify(zeitintervallPersistierungsService, times(1))
                .deleteZeitintervalleByIdOfBewegungsbeziehung(java.util.Collections.singletonList(bewegungsId));
        // Verifiziere, dass persist mit dem erzeugten Zeitintervall aufgerufen wurde
        Mockito.verify(zeitintervallPersistierungsService, times(1)).persistZeitintervalle(java.util.Collections.singletonList(persistedZeitintervall));
        // Verifiziere, dass der Index-Service aktualisiert wurde
        Mockito.verify(zaehlstelleService, times(1)).erneuereZaehlstelle(zaehlstelle);

        // Die Zaehlung in der Zaehlstelle sollte Kategorien basierend auf dem Zeitintervall gesetzt haben
        assertNotNull(zaehlstelle.getZaehlungen().get(0).getKategorien());
        assertFalse(zaehlstelle.getZaehlungen().get(0).getKategorien().isEmpty());
    }

    @Test
    void testSaveZaehlung_withBewegungsbeziehungen_noZeitintervalle_deletesOnly() throws Exception {
        // Vorbereitung
        final var bewegungsId = UUID.randomUUID().toString();
        final var dto = new ExternalZaehlungDTO();
        final var id = UUID.randomUUID();
        dto.setId(id);
        dto.setDatum(null);
        dto.setZaehlart(Zaehlart.N);
        dto.setWetter(Wetter.CLOUDY);

        final var ev = new ExternalVerkehrsbeziehungDTO();
        ev.setId(bewegungsId);
        ev.setZeitintervalle(null); // no zeitintervalle
        dto.setVerkehrsbeziehungen(java.util.Collections.singletonList(ev));

        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setId(UUID.fromString(bewegungsId));
        zaehlung.getVerkehrsbeziehungen().add(beziehung);
        zaehlstelle.getZaehlungen().add(zaehlung);

        when(zaehlstelleService.getZaehlstelleByZaehlungId(id)).thenReturn(zaehlstelle);
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);

        // Ausführung
        final var backend = service.saveZaehlung(dto);

        // Überprüfung
        assertNotNull(backend);
        assertEquals(id, backend.getId());

        // Verifiziere, dass delete mit der Bewegungs-ID aufgerufen wurde
        Mockito.verify(zeitintervallPersistierungsService, times(1))
                .deleteZeitintervalleByIdOfBewegungsbeziehung(java.util.Collections.singletonList(bewegungsId));
        // persistZeitintervalle sollte hingegen nicht aufgerufen werden
        Mockito.verify(zeitintervallPersistierungsService, times(0)).persistZeitintervalle(org.mockito.ArgumentMatchers.anyList());

        Mockito.verify(zaehlstelleService, times(1)).erneuereZaehlstelle(zaehlstelle);
    }

    @Test
    void saveZaehlungAktualisiertNurDateinamenBestehenderKnotenarme() throws Exception {
        final var id = UUID.randomUUID();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        final var knotenarm = new KnotenarmEntity();
        knotenarm.setNummer(1);
        knotenarm.setStrassenname("Alt");
        zaehlung.getKnotenarme().add(knotenarm);
        final var collection = zaehlung.getKnotenarme();
        final var zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.getZaehlungen().add(zaehlung);
        final var armDto = new ExternalKnotenarmDTO();
        armDto.setNummer(1);
        armDto.setStrassenname("Manipuliert");
        armDto.setFilename("neu.csv");
        final var dto = new ExternalZaehlungDTO();
        dto.setId(id);
        dto.setZaehlart(Zaehlart.N);
        dto.setWetter(Wetter.SUNNY);
        dto.setKnotenarme(List.of(armDto));
        when(zaehlstelleService.getZaehlstelleByZaehlungId(id)).thenReturn(zaehlstelle);
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);

        service.saveZaehlung(dto);

        assertSame(collection, zaehlung.getKnotenarme());
        assertSame(knotenarm, collection.getFirst());
        assertEquals("Alt", knotenarm.getStrassenname());
        assertEquals("neu.csv", knotenarm.getFilename());
    }

    @Test
    void saveZaehlungLehntUnbekannteOderDoppelteKnotenarmeAb() throws Exception {
        final var id = UUID.randomUUID();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        final var knotenarm = new KnotenarmEntity();
        knotenarm.setNummer(1);
        knotenarm.setFilename("alt.csv");
        zaehlung.getKnotenarme().add(knotenarm);
        final var zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.getZaehlungen().add(zaehlung);
        final var dto = new ExternalZaehlungDTO();
        dto.setId(id);
        final var armDto = new ExternalKnotenarmDTO();
        armDto.setNummer(1);
        armDto.setFilename("neu.csv");
        final var unbekannt = new ExternalKnotenarmDTO();
        unbekannt.setNummer(2);
        when(zaehlstelleService.getZaehlstelleByZaehlungId(id)).thenReturn(zaehlstelle);
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);

        dto.setKnotenarme(List.of(armDto, unbekannt));
        assertThrows(InvalidExternalZaehlungException.class, () -> service.saveZaehlung(dto));
        dto.setKnotenarme(List.of(armDto, armDto));
        assertThrows(InvalidExternalZaehlungException.class, () -> service.saveZaehlung(dto));
        assertEquals("alt.csv", knotenarm.getFilename());
        Mockito.verifyNoInteractions(zeitintervallPersistierungsService);
    }

    @Test
    void saveZaehlungLehntFremdeUndUngueltigeBewegungsbeziehungenVorDemLoeschenAb() throws Exception {
        final var id = UUID.randomUUID();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        final var zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.getZaehlungen().add(zaehlung);
        final var dto = new ExternalZaehlungDTO();
        dto.setId(id);
        final var beziehung = new ExternalVerkehrsbeziehungDTO();
        dto.setVerkehrsbeziehungen(List.of(beziehung));
        when(zaehlstelleService.getZaehlstelleByZaehlungId(id)).thenReturn(zaehlstelle);
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);

        beziehung.setId(UUID.randomUUID().toString());
        assertThrows(InvalidExternalZaehlungException.class, () -> service.saveZaehlung(dto));
        beziehung.setId("ungueltig");
        assertThrows(InvalidExternalZaehlungException.class, () -> service.saveZaehlung(dto));
        beziehung.setId(null);
        assertThrows(InvalidExternalZaehlungException.class, () -> service.saveZaehlung(dto));
        Mockito.verifyNoInteractions(zeitintervallPersistierungsService);
    }

    @Test
    void testSaveZaehlung_notAuthorizedUser_throwsAccessDeniedException() throws DataNotFoundException {
        // Vorbereitung
        final var bewegungsId = "b3";
        final var dto = new ExternalZaehlungDTO();
        final var id = UUID.randomUUID();
        dto.setId(id);
        dto.setDatum(null);
        dto.setZaehlart(Zaehlart.N);

        final var ev = new ExternalVerkehrsbeziehungDTO();
        ev.setId(bewegungsId);
        ev.setZeitintervalle(null); // no zeitintervalle
        dto.setVerkehrsbeziehungen(java.util.Collections.singletonList(ev));

        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDienstleisterkennung("dl1");
        zaehlstelle.getZaehlungen().add(zaehlung);

        when(zaehlstelleService.getZaehlung(id)).thenReturn(zaehlung);

        // Nutzer mit einem anderen Username als der Dienstleisterkennung der Zählung und ohne Rolle Fachadmin setzen
        when(securityContextInformationExtractorService.getAuthenticatedUsername()).thenReturn("tester");
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(false);

        // Ausführung
        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> service.saveZaehlung(dto));
        assertEquals("Der Dienstleister ist nicht berechtigt, diese Zählung zu ändern.", ex.getMessage());
    }
}
