package de.muenchen.dave.services;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.mapper.HochrechnungsfaktorMapperImpl;
import de.muenchen.dave.relational.repository.HochrechnungsfaktorRepository;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class HochrechnungsfaktorServiceTest {

    @Test
    void setDtoDataToEntity() {
        final Hochrechnungsfaktor entity = new Hochrechnungsfaktor();
        final HochrechnungsfaktorDTO dto = new HochrechnungsfaktorDTO();
        dto.setMatrix("MATRIX");
        dto.setKfz(99.9);
        dto.setGv(55.5);
        dto.setSv(11.1);
        dto.setActive(true);
        dto.setDefaultFaktor(true);

        final Hochrechnungsfaktor expected = new Hochrechnungsfaktor();
        expected.setMatrix("MATRIX");
        expected.setKfz(99.9);
        expected.setGv(55.5);
        expected.setSv(11.1);
        expected.setActive(true);
        expected.setDefaultFaktor(true);

        final Hochrechnungsfaktor result = HochrechnungsfaktorService.setDtoDataToEntity(dto, entity);

        assertThat(result, is(expected));
    }

    @Test
    void saveHochrechnungsfaktorOhneId() throws Exception {
        final var repository = mock(HochrechnungsfaktorRepository.class);
        final var id = UUID.randomUUID();
        when(repository.saveAndFlush(any(Hochrechnungsfaktor.class))).thenAnswer(invocation -> {
            final Hochrechnungsfaktor faktor = invocation.getArgument(0);
            faktor.setId(id);
            return faktor;
        });
        final var service = new HochrechnungsfaktorService(repository, new HochrechnungsfaktorMapperImpl());
        final var dto = new HochrechnungsfaktorDTO();
        dto.setMatrix("HA3");

        final var saved = service.saveHochrechnungsfaktor(dto);

        assertThat(saved.getId(), is(id));
        assertThat(saved.getMatrix(), is("HA3"));
    }

}
