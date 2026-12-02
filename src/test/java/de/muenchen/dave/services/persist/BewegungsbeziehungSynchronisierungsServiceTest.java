package de.muenchen.dave.services.persist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.relational.repository.HochrechnungsfaktorRepository;
import de.muenchen.dave.relational.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.relational.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.relational.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class BewegungsbeziehungSynchronisierungsServiceTest {

    private final BewegungsbeziehungSynchronisierungsService service = new BewegungsbeziehungSynchronisierungsService(
            mock(ZaehlungMapper.class), mock(HochrechnungsfaktorRepository.class));

    @Test
    void entferntNichtMehrUebermittelteVerkehrsbeziehungen() throws Exception {
        final var zaehlung = new ZaehlungEntity();
        final var verbleibend = new VerkehrsbeziehungEntity();
        verbleibend.setId(UUID.randomUUID());
        final var entfernt = new VerkehrsbeziehungEntity();
        entfernt.setId(UUID.randomUUID());
        zaehlung.getVerkehrsbeziehungen().addAll(List.of(verbleibend, entfernt));

        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart("N");
        final var vorhandeneBeziehung = new BearbeiteVerkehrsbeziehungDTO();
        vorhandeneBeziehung.setId(verbleibend.getId().toString());
        final var neueBeziehung = new BearbeiteVerkehrsbeziehungDTO();
        dto.setVerkehrsbeziehungen(List.of(vorhandeneBeziehung, neueBeziehung));

        service.synchronize(dto, zaehlung);

        assertThat(zaehlung.getVerkehrsbeziehungen()).hasSize(2);
        assertThat(zaehlung.getVerkehrsbeziehungen().get(0)).isSameAs(verbleibend);
        assertThat(zaehlung.getVerkehrsbeziehungen().get(1).getId()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void leereListeEntferntAlleBeziehungenDesZaehlarttyps(final String zaehlart) throws Exception {
        final var zaehlung = zaehlungMitAllenBeziehungstypen();
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        dto.setVerkehrsbeziehungen(List.of());
        dto.setLaengsverkehr(List.of());
        dto.setQuerungsverkehr(List.of());

        service.synchronize(dto, zaehlung);

        assertThat(zaehlung.getVerkehrsbeziehungen()).hasSize("N".equals(zaehlart) ? 0 : 1);
        assertThat(zaehlung.getLaengsverkehre()).hasSize("FJS".equals(zaehlart) ? 0 : 1);
        assertThat(zaehlung.getQuerungsverkehre()).hasSize("QU".equals(zaehlart) ? 0 : 1);
    }

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void nichtUebermittelteListeBleibtUnveraendert(final String zaehlart) throws Exception {
        final var zaehlung = zaehlungMitAllenBeziehungstypen();
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);

        service.synchronize(dto, zaehlung);

        assertThat(zaehlung.getVerkehrsbeziehungen()).hasSize(1);
        assertThat(zaehlung.getLaengsverkehre()).hasSize(1);
        assertThat(zaehlung.getQuerungsverkehre()).hasSize(1);
    }

    private static ZaehlungEntity zaehlungMitAllenBeziehungstypen() {
        final var zaehlung = new ZaehlungEntity();
        final var verkehr = new VerkehrsbeziehungEntity();
        verkehr.setId(UUID.randomUUID());
        final var laengs = new LaengsverkehrEntity();
        laengs.setId(UUID.randomUUID());
        final var quer = new QuerungsverkehrEntity();
        quer.setId(UUID.randomUUID());
        zaehlung.getVerkehrsbeziehungen().add(verkehr);
        zaehlung.getLaengsverkehre().add(laengs);
        zaehlung.getQuerungsverkehre().add(quer);
        return zaehlung;
    }
}
