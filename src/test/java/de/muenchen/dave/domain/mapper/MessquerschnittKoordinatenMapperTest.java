package de.muenchen.dave.domain.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.domain.mapper.detektor.MessstelleReceiverMapper;
import de.muenchen.dave.domain.mapper.detektor.MessstelleReceiverMapperImpl;
import de.muenchen.dave.geodateneai.gen.model.MessquerschnittDto;
import de.muenchen.dave.relational.messtellen.MessquerschnittEntity;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MessquerschnittKoordinatenMapperTest {

    private final MessstelleReceiverMapper mapper = new MessstelleReceiverMapperImpl();

    @Test
    void neueMessquerschnitteErhaltenVollstaendigeKoordinaten() {
        final var entity = mapper.createMessquerschnitt(dto(48.1, 11.5));

        assertThat(entity.getId()).isNotNull();
        assertThat(entity.getLatitude()).isEqualTo(48.1);
        assertThat(entity.getLongitude()).isEqualTo(11.5);
    }

    @ParameterizedTest
    @CsvSource(value = { "48.1, NULL", "NULL, 11.5", "NULL, NULL" }, nullValues = "NULL")
    void neueMessquerschnitteErhaltenKeineUnvollstaendigenKoordinaten(final Double latitude, final Double longitude) {
        final var entity = mapper.createMessquerschnitt(dto(latitude, longitude));

        assertThat(entity.getLatitude()).isNull();
        assertThat(entity.getLongitude()).isNull();
    }

    @Test
    void vorhandeneKoordinatenUndIdentitaetBleibenBeimUpdateErhalten() {
        final var entity = entity(48.1, 11.5);
        final UUID id = entity.getId();
        final var dto = dto(49.2, 12.6);
        dto.setStrassenname("Neue Straße");

        final var result = mapper.updateMessquerschnitt(entity, dto, null);

        assertThat(result).isSameAs(entity);
        assertThat(result.getId()).isEqualTo(id);
        assertThat(result.getLatitude()).isEqualTo(48.1);
        assertThat(result.getLongitude()).isEqualTo(11.5);
        assertThat(result.getStandort()).isEqualTo("Standort");
        assertThat(result.getStrassenname()).isEqualTo("Neue Straße");
    }

    @Test
    void updateErgaenztFehlendeKoordinatenAusVollstaendigemDto() {
        final var entity = entity(null, null);

        mapper.updateMessquerschnitt(entity, dto(48.1, 11.5), null);

        assertThat(entity.getLatitude()).isEqualTo(48.1);
        assertThat(entity.getLongitude()).isEqualTo(11.5);
    }

    @ParameterizedTest
    @CsvSource(value = { "48.1, NULL", "NULL, 11.5", "NULL, NULL" }, nullValues = "NULL")
    void updateErgaenztKeineUnvollstaendigenDtoKoordinaten(final Double latitude, final Double longitude) {
        final var entity = entity(null, null);

        mapper.updateMessquerschnitt(entity, dto(latitude, longitude), null);

        assertThat(entity.getLatitude()).isNull();
        assertThat(entity.getLongitude()).isNull();
    }

    @ParameterizedTest
    @CsvSource(value = { "48.1, NULL", "NULL, 11.5" }, nullValues = "NULL")
    void teilweiseVorhandeneKoordinatenBleibenUnveraendert(final Double latitude, final Double longitude) {
        final var entity = entity(latitude, longitude);

        mapper.updateMessquerschnitt(entity, dto(49.2, 12.6), null);

        assertThat(entity.getLatitude()).isEqualTo(latitude);
        assertThat(entity.getLongitude()).isEqualTo(longitude);
    }

    private static MessquerschnittEntity entity(final Double latitude, final Double longitude) {
        final var entity = new MessquerschnittEntity();
        entity.setId(UUID.randomUUID());
        entity.setLatitude(latitude);
        entity.setLongitude(longitude);
        entity.setStandort("Standort");
        return entity;
    }

    private static MessquerschnittDto dto(final Double latitude, final Double longitude) {
        final var dto = new MessquerschnittDto();
        dto.setMqId("MQ-1");
        dto.setLatitude(latitude);
        dto.setLongitude(longitude);
        return dto;
    }
}
