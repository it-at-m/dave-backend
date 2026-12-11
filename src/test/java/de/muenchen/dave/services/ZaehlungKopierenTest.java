package de.muenchen.dave.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteBewegungsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteLaengsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteQuerungsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.mapper.BewegungsbeziehungMapperImpl;
import de.muenchen.dave.domain.mapper.ZaehlungMapperImpl;
import de.muenchen.dave.domain.zaehlstellen.HochrechnungsfaktorCopy;
import de.muenchen.dave.domain.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.MappedBewegungsbeziehung;
import de.muenchen.dave.domain.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.repositories.HochrechnungsfaktorRepository;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import de.muenchen.dave.services.persist.BewegungsbeziehungSynchronisierungsService;
import de.muenchen.dave.services.persist.KnotenarmSynchronisierungsService;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class ZaehlungKopierenTest {

    @Test
    void kopieWirdOhneStammdatenIdAlsDtoAbgebildet() {
        final var faktor = new Hochrechnungsfaktor();
        faktor.setId(UUID.randomUUID());
        faktor.setMatrix("M");
        faktor.setKfz(2.0);
        faktor.setActive(true);
        faktor.setDefaultFaktor(true);
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(faktor));
        final var mapper = new BewegungsbeziehungMapperImpl();
        final var dto = mapper.bean2Dto(beziehung);
        assertThat(dto.getHochrechnungsfaktor().getId()).isNull();
        assertThat(dto.getHochrechnungsfaktor().getKfz()).isEqualTo(2.0);
        assertThat(dto.getHochrechnungsfaktor().getDefaultFaktor()).isTrue();
        assertThat(mapper.dto2Bean(dto).getHochrechnungsfaktor()).isEqualTo(beziehung.getHochrechnungsfaktor());
    }

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void erstelltKopieMitNeuenBeziehungenUndUnabhaengigenFaktoren(final String zaehlart) throws Exception {
        final var mapper = new ZaehlungMapperImpl();
        final var entityManager = mock(EntityManager.class);
        final var faktorRepository = mock(HochrechnungsfaktorRepository.class);
        final var zaehlstellenRepository = mock(ZaehlstellenRepository.class);
        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlstelleId = UUID.randomUUID();
        when(zaehlstellenRepository.findById(zaehlstelleId)).thenReturn(Optional.of(zaehlstelle));
        when(zaehlstellenRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

        final var faktor = new Hochrechnungsfaktor();
        faktor.setId(UUID.randomUUID());
        faktor.setMatrix("Original");
        faktor.setKfz(2.0);
        when(faktorRepository.findById(faktor.getId())).thenReturn(Optional.of(faktor));
        final var faktorDto = new HochrechnungsfaktorDTO();
        faktorDto.setId(faktor.getId());
        faktorDto.setMatrix("Nicht übernehmen");

        final var synchronize = new BewegungsbeziehungSynchronisierungsService(mapper, faktorRepository);
        final var service = new ZaehlstelleIndexService(null, null, mock(CustomSuggestService.class), mapper,
                zaehlstellenRepository, null, null, null, synchronize, mock(KnotenarmSynchronisierungsService.class), entityManager);
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        dto.setDatum(LocalDate.of(2025, 5, 20));
        dto.setWetter("NO_INFORMATION");
        dto.setKnotenarme(List.of());
        final var alteId = UUID.randomUUID().toString();
        setBeziehungen(dto, zaehlart, Arrays.asList(null, "", " ", alteId), faktorDto);

        final var kopie = service.erstelleZaehlung(dto, zaehlstelleId);

        final var beziehungen = beziehungen(kopie, zaehlart);
        assertThat(beziehungen).hasSize(4);
        assertThat(beziehungen).allSatisfy(beziehung -> {
            assertThat(beziehung.getId()).isNull();
            assertThat(beziehung.getHochrechnungsfaktor().getMatrix()).isEqualTo("Original");
            assertThat(beziehung.getHochrechnungsfaktor().getKfz()).isEqualTo(2.0);
        });
        assertThat(faktor.getMatrix()).isEqualTo("Original");
        assertThat(faktor.getKfz()).isEqualTo(2.0);
        if ("FJS".equals(zaehlart)) {
            assertThat(kopie.getLaengsverkehre()).allSatisfy(beziehung -> assertThat(beziehung.getKnotenarm()).isEqualTo(3));
        } else if ("QU".equals(zaehlart)) {
            assertThat(kopie.getQuerungsverkehre()).allSatisfy(beziehung -> assertThat(beziehung.getKnotenarm()).isEqualTo(3));
        } else {
            assertThat(kopie.getVerkehrsbeziehungen()).allSatisfy(beziehung -> assertThat(beziehung.getVon()).isEqualTo(3));
        }
        assertThat(zaehlstelle.getZaehlungen()).containsExactly(kopie);
        verify(entityManager).persist(kopie);
    }

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void aktualisierungAkzeptiertLeereIdUndErhaeltBestehendeBeziehungen(final String zaehlart) throws Exception {
        final var mapper = new ZaehlungMapperImpl();
        final var service = new BewegungsbeziehungSynchronisierungsService(mapper, mock(HochrechnungsfaktorRepository.class));
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        final var zaehlung = new ZaehlungEntity();
        final var bestehend = neueBeziehung(zaehlart);
        final var id = UUID.randomUUID();
        bestehend.setId(id);
        fuegeBeziehungHinzu(zaehlung, zaehlart, bestehend);
        setBeziehungen(dto, zaehlart, Arrays.asList(id.toString(), "", " ", null), null);

        service.synchronize(dto, zaehlung);

        assertThat(beziehungen(zaehlung, zaehlart)).hasSize(4);
        assertThat(beziehungen(zaehlung, zaehlart).get(0)).isSameAs(bestehend);
        assertThat(beziehungen(zaehlung, zaehlart).subList(1, 4)).allSatisfy(beziehung -> assertThat(beziehung.getId()).isNull());
    }

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void ungueltigeNichtleereIdWirdNichtAlsNeuBehandelt(final String zaehlart) {
        final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), mock(HochrechnungsfaktorRepository.class));
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        setBeziehungen(dto, zaehlart, List.of("keine-uuid"), null);
        assertThatThrownBy(() -> service.synchronizeNewZaehlung(dto, new ZaehlungEntity()))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.synchronize(dto, new ZaehlungEntity()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void unbekannterFaktorWirdBeimAnlegenAbgelehnt(final String zaehlart) {
        final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), mock(HochrechnungsfaktorRepository.class));
        final var faktorDto = new HochrechnungsfaktorDTO();
        faktorDto.setMatrix("Neuer Faktor");
        faktorDto.setKfz(1.5);
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        setBeziehungen(dto, zaehlart, List.of(""), faktorDto);
        final var zaehlung = new ZaehlungEntity();

        assertThatThrownBy(() -> service.synchronizeNewZaehlung(dto, zaehlung))
                .isInstanceOf(DataNotFoundException.class)
                .hasMessageContaining("Neuer Faktor");
    }

    @ParameterizedTest
    @CsvSource({ "N,true", "N,false", "FJS,true", "FJS,false", "QU,true", "QU,false" })
    void faktorOhneIdWirdUeberMatrixWiederverwendet(final String zaehlart, final boolean neueZaehlung) throws Exception {
        final var repository = mock(HochrechnungsfaktorRepository.class);
        final var faktor = new Hochrechnungsfaktor();
        faktor.setId(UUID.randomUUID());
        faktor.setMatrix("HA3");
        faktor.setKfz(1.5);
        faktor.setActive(false);
        when(repository.findByMatrix("HA3")).thenReturn(Optional.of(faktor));
        final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), repository);
        final var faktorDto = new HochrechnungsfaktorDTO();
        faktorDto.setMatrix("HA3");
        faktorDto.setKfz(99.0);
        faktorDto.setActive(true);
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        setBeziehungen(dto, zaehlart, List.of("", ""), faktorDto);
        final var zaehlung = new ZaehlungEntity();

        if (neueZaehlung) {
            service.synchronizeNewZaehlung(dto, zaehlung);
        } else {
            service.synchronize(dto, zaehlung);
        }

        assertThat(beziehungen(zaehlung, zaehlart)).hasSize(2)
                .allSatisfy(beziehung -> assertThat(beziehung.getHochrechnungsfaktor().getKfz()).isEqualTo(neueZaehlung ? 1.5 : 99.0));
        assertThat(beziehungen(zaehlung, zaehlart).get(0).getHochrechnungsfaktor())
                .isNotSameAs(beziehungen(zaehlung, zaehlart).get(1).getHochrechnungsfaktor());
        assertThat(faktor.getKfz()).isEqualTo(1.5);
        assertThat(faktor.isActive()).isFalse();
        verify(repository, never()).save(any());
    }

    @ParameterizedTest
    @CsvSource({ "N,true", "N,false", "FJS,true", "FJS,false", "QU,true", "QU,false" })
    void faktorMitIdWirdOhneAenderungZugeteilt(final String zaehlart, final boolean neueZaehlung) throws Exception {
        final var repository = mock(HochrechnungsfaktorRepository.class);
        final var faktor = new Hochrechnungsfaktor();
        faktor.setId(UUID.randomUUID());
        faktor.setMatrix("HA3");
        faktor.setKfz(1.5);
        when(repository.findById(faktor.getId())).thenReturn(Optional.of(faktor));
        final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), repository);
        final var faktorDto = new HochrechnungsfaktorDTO();
        faktorDto.setId(faktor.getId());
        faktorDto.setMatrix("Veralteter Wert");
        faktorDto.setKfz(99.0);
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        setBeziehungen(dto, zaehlart, List.of(""), faktorDto);
        final var zaehlung = new ZaehlungEntity();

        if (neueZaehlung) {
            service.synchronizeNewZaehlung(dto, zaehlung);
        } else {
            service.synchronize(dto, zaehlung);
        }

        assertThat(beziehungen(zaehlung, zaehlart).getFirst().getHochrechnungsfaktor().getKfz()).isEqualTo(neueZaehlung ? 1.5 : 99.0);
        assertThat(faktor.getMatrix()).isEqualTo("HA3");
        assertThat(faktor.getKfz()).isEqualTo(1.5);
        verify(repository, never()).findByMatrix(any());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { " " })
    void faktorOhneIdUndMatrixWirdAbgelehnt(final String matrix) {
        final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), mock(HochrechnungsfaktorRepository.class));
        final var faktorDto = new HochrechnungsfaktorDTO();
        faktorDto.setMatrix(matrix);
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart("N");
        setBeziehungen(dto, "N", List.of(""), faktorDto);

        assertThatThrownBy(() -> service.synchronizeNewZaehlung(dto, new ZaehlungEntity()))
                .isInstanceOf(DataNotFoundException.class)
                .hasMessageContaining("ID oder Matrix");
    }

    @ParameterizedTest
    @ValueSource(booleans = { true })
    void unbekannteFaktorIdWirdNichtDurchMatrixErsetzt(final boolean neueZaehlung) {
        final var repository = mock(HochrechnungsfaktorRepository.class);
        final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), repository);
        final var faktorDto = new HochrechnungsfaktorDTO();
        faktorDto.setId(UUID.randomUUID());
        faktorDto.setMatrix("HA3");
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart("N");
        setBeziehungen(dto, "N", List.of(""), faktorDto);

        assertThatThrownBy(() -> {
            if (neueZaehlung) {
                service.synchronizeNewZaehlung(dto, new ZaehlungEntity());
            } else {
                service.synchronize(dto, new ZaehlungEntity());
            }
        }).isInstanceOf(DataNotFoundException.class).hasMessageContaining(faktorDto.getId().toString());
        verify(repository, never()).findByMatrix(any());
    }

    private static void setBeziehungen(final BearbeiteZaehlungDTO dto, final String zaehlart, final List<String> ids,
            final HochrechnungsfaktorDTO faktor) {
        if ("FJS".equals(zaehlart)) {
            dto.setLaengsverkehr(ids.stream().map(id -> initialisiere(new BearbeiteLaengsverkehrDTO(), id, faktor)).toList());
        } else if ("QU".equals(zaehlart)) {
            dto.setQuerungsverkehr(ids.stream().map(id -> initialisiere(new BearbeiteQuerungsverkehrDTO(), id, faktor)).toList());
        } else {
            dto.setVerkehrsbeziehungen(ids.stream().map(id -> initialisiere(new BearbeiteVerkehrsbeziehungDTO(), id, faktor)).toList());
        }
    }

    private static <T extends BearbeiteBewegungsbeziehungDTO> T initialisiere(final T dto, final String id, final HochrechnungsfaktorDTO faktor) {
        dto.setId(id);
        dto.setHochrechnungsfaktor(faktor);
        if (dto instanceof BearbeiteLaengsverkehrDTO laengsverkehr) {
            laengsverkehr.setKnotenarm(3);
        } else if (dto instanceof BearbeiteQuerungsverkehrDTO querungsverkehr) {
            querungsverkehr.setKnotenarm(3);
        } else if (dto instanceof BearbeiteVerkehrsbeziehungDTO verkehrsbeziehung) {
            verkehrsbeziehung.setVon(3);
        }
        return dto;
    }

    private static List<? extends MappedBewegungsbeziehung> beziehungen(final ZaehlungEntity zaehlung, final String zaehlart) {
        if ("FJS".equals(zaehlart)) return zaehlung.getLaengsverkehre();
        if ("QU".equals(zaehlart)) return zaehlung.getQuerungsverkehre();
        return zaehlung.getVerkehrsbeziehungen();
    }

    private static MappedBewegungsbeziehung neueBeziehung(final String zaehlart) {
        if ("FJS".equals(zaehlart)) return new LaengsverkehrEntity();
        if ("QU".equals(zaehlart)) return new QuerungsverkehrEntity();
        return new VerkehrsbeziehungEntity();
    }

    private static void fuegeBeziehungHinzu(final ZaehlungEntity zaehlung, final String zaehlart, final MappedBewegungsbeziehung beziehung) {
        if ("FJS".equals(zaehlart)) {
            zaehlung.getLaengsverkehre().add((LaengsverkehrEntity) beziehung);
        } else if ("QU".equals(zaehlart)) {
            zaehlung.getQuerungsverkehre().add((QuerungsverkehrEntity) beziehung);
        } else {
            zaehlung.getVerkehrsbeziehungen().add((VerkehrsbeziehungEntity) beziehung);
        }
    }
}
