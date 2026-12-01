package de.muenchen.dave.domain.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.domain.dtos.GeoPointDTOAdapter;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

class ZaehlstelleExternalKoordinatenTest {

    private final ZaehlstelleMapper mapper = Mappers.getMapper(ZaehlstelleMapper.class);

    @Test
    void mapptZaehlstellenUndZaehlungskoordinatenGetrennt() {
        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setLatitude(48.14);
        zaehlstelle.setLongitude(11.58);
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setLatitude(48.15);
        zaehlung.setLongitude(11.59);
        zaehlstelle.setZaehlungen(List.of(zaehlung));

        final var result = mapper.bean2ExternalDto(zaehlstelle);

        assertThat(result.getPunkt()).isNotNull();
        assertThat(result.getPunkt().getLat()).isEqualTo(48.14);
        assertThat(result.getPunkt().getLon()).isEqualTo(11.58);
        assertThat(result.getZaehlungen()).hasSize(1);
        assertThat(result.getZaehlungen().getFirst().getPunkt()).isNotNull();
        assertThat(result.getZaehlungen().getFirst().getPunkt().getLat()).isEqualTo(48.15);
        assertThat(result.getZaehlungen().getFirst().getPunkt().getLon()).isEqualTo(11.59);
    }

    @Test
    void unvollstaendigeKoordinatenErgebenKeinenPunkt() {
        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlstelle.setZaehlungen(List.of(zaehlung));

        assertThat(mapper.bean2ExternalDto(zaehlstelle).getPunkt()).isNull();
        assertThat(mapper.bean2ExternalDto(zaehlstelle).getZaehlungen().getFirst().getPunkt()).isNull();

        zaehlstelle.setLatitude(48.14);
        zaehlung.setLongitude(11.59);
        assertThat(mapper.bean2ExternalDto(zaehlstelle).getPunkt()).isNull();
        assertThat(mapper.bean2ExternalDto(zaehlstelle).getZaehlungen().getFirst().getPunkt()).isNull();

        zaehlstelle.setLatitude(null);
        zaehlstelle.setLongitude(11.58);
        zaehlung.setLatitude(48.15);
        zaehlung.setLongitude(null);
        assertThat(mapper.bean2ExternalDto(zaehlstelle).getPunkt()).isNull();
        assertThat(mapper.bean2ExternalDto(zaehlstelle).getZaehlungen().getFirst().getPunkt()).isNull();
    }

    @Test
    void nullGradIstEineGueltigeKoordinate() {
        final var punkt = mapper.toGeoPoint(0.0, 0.0);
        assertThat(punkt).isEqualTo(new GeoPointDTOAdapter(0.0, 0.0));
    }
}
