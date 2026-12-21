package de.muenchen.dave.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.mapper.ZaehlstelleMapper;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.PageImpl;

class ExternalZaehlungKoordinatenTest {

    private final ZaehlstellenRepository repository = mock(ZaehlstellenRepository.class);
    private final ZaehlstelleMapper mapper = Mappers.getMapper(ZaehlstelleMapper.class);
    private final ZaehlstelleService zaehlstelleService = new ZaehlstelleService(
            null, mapper, null, null, repository, null, null, null, null, null, null);

    ExternalZaehlungKoordinatenTest() throws BrokenInfrastructureException {
    }

    @Test
    void uebernimmtDieKoordinatenDerZaehlstelleInDieGefilterteZaehlung() throws Exception {
        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setLatitude(48.14);
        zaehlstelle.setLongitude(11.58);
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setLatitude(48.15);
        zaehlung.setLongitude(11.59);
        zaehlung.setStatus(Status.COUNTING);
        zaehlung.setDienstleisterkennung("dienstleister");
        final ZaehlungEntity nichtRelevant = new ZaehlungEntity();
        nichtRelevant.setStatus(Status.CREATED);
        final ZaehlungEntity ohneStatus = new ZaehlungEntity();
        zaehlstelle.setZaehlungen(List.of(zaehlung, nichtRelevant, ohneStatus));
        when(repository.findAllByStatus(any(), any())).thenReturn(new PageImpl<>(List.of(zaehlstelle)));

        final var result = zaehlstelleService.getZaehlungenForExternal("dienstleister", false);

        verify(repository).findAllByStatus(eq(List.of(Status.COUNTING, Status.CORRECTION, Status.INSTRUCTED)), any());
        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getPunkt()).isNotNull();
        assertThat(result.getFirst().getPunkt().getLat()).isEqualTo(48.15);
        assertThat(result.getFirst().getPunkt().getLon()).isEqualTo(11.59);
        assertThat(result.getFirst().getZaehlstellePunkt()).isNotNull();
        assertThat(result.getFirst().getZaehlstellePunkt().getLat()).isEqualTo(48.14);
        assertThat(result.getFirst().getZaehlstellePunkt().getLon()).isEqualTo(11.58);
    }

    @Test
    void unvollstaendigeZaehlstellenkoordinatenErgebenKeinenZaehlstellenpunkt() throws Exception {
        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setLatitude(48.14);
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setStatus(Status.INSTRUCTED);
        zaehlstelle.setZaehlungen(List.of(zaehlung));
        when(repository.findAllByStatus(any(), any())).thenReturn(new PageImpl<>(List.of(zaehlstelle)));

        final var result = zaehlstelleService.getZaehlungenForExternal(null, true);

        assertThat(result).hasSize(1);
        assertThat(result.getFirst().getZaehlstellePunkt()).isNull();
    }
}
