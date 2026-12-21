package de.muenchen.dave.spring.services;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.domain.dtos.BearbeiteZaehlstelleDTORandomFactory;
import de.muenchen.dave.domain.dtos.NextZaehlstellennummerDTO;
import de.muenchen.dave.domain.dtos.OpenZaehlungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlstelleDTO;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.mapper.ZaehlstelleMapper;
import de.muenchen.dave.domain.testdatafactories.ZaehlstelleRandomFactory;
import de.muenchen.dave.domain.testdatafactories.ZaehlungRandomFactory;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.repositories.MessstellenRepository;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import de.muenchen.dave.services.StadtbezirkService;
import de.muenchen.dave.services.ZaehlstelleService;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
        classes = { DaveBackendApplication.class }, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
                "spring.datasource.url=jdbc:h2:mem:dave;DB_CLOSE_ON_EXIT=FALSE;INIT=CREATE SCHEMA IF NOT EXISTS DAVE" }
)
@ActiveProfiles(profiles = { SPRING_TEST_PROFILE, SPRING_NO_SECURITY_PROFILE })
@Slf4j
public class ZaehlstelleIndexServiceSpringTest {

    // Necessary for initialization migration beans of the test
    @MockitoBean
    private ZaehlstelleIndex elasticsearchZaehlstelleIndex;

    @MockitoBean
    private MessstelleIndex elasticsearchMessstelleIndex;

    @MockitoBean
    private CustomSuggestIndex customSuggestIndex;

    // Being tested
    @MockitoBean
    private MessstellenRepository messstellenRepository;

    @MockitoBean
    private ZaehlstellenRepository zaehlstellenRepository;

    @MockitoBean
    private PkwEinheit pkwEinheit;

    @Autowired
    private ZaehlstelleService zaehlstelleService;

    @MockitoBean
    private ZaehlstelleMapper zaehlstelleMapper;

    @MockitoBean
    private StadtbezirkService stadtbezirkService;

    @Test
    public void getOpenZaehlungen() throws BrokenInfrastructureException {
        final ZaehlstelleEntity zaehlstelle1 = ZaehlstelleRandomFactory.getOne();
        zaehlstelle1.setZaehlungen(new ArrayList<>());
        final ZaehlungEntity zaehlung1 = ZaehlungRandomFactory.getOne();
        zaehlung1.setStatus(Status.ACCOMPLISHED);
        zaehlstelle1.getZaehlungen().add(zaehlung1);

        final ZaehlstelleEntity zaehlstelle2 = ZaehlstelleRandomFactory.getOne();
        zaehlstelle2.setZaehlungen(new ArrayList<>());
        final ZaehlungEntity zaehlung2 = ZaehlungRandomFactory.getOne();
        zaehlung2.setStatus(Status.ACTIVE);
        zaehlstelle2.getZaehlungen().add(zaehlung2);

        final ZaehlstelleEntity zaehlstelle3 = ZaehlstelleRandomFactory.getOne();
        zaehlstelle3.setZaehlungen(new ArrayList<>());
        final ZaehlungEntity zaehlung3 = ZaehlungRandomFactory.getOne();
        zaehlung3.setStatus(Status.INSTRUCTED);
        zaehlstelle3.getZaehlungen().add(zaehlung3);

        final Page<ZaehlstelleEntity> resultFindAllByStatus = new PageImpl<>(Arrays.asList(
                zaehlstelle1,
                zaehlstelle2,
                zaehlstelle3));
        when(zaehlstellenRepository.findAllByStatus(any(), any())).thenReturn(resultFindAllByStatus);

        final List<OpenZaehlungDTO> openZaehlungen = this.zaehlstelleService.getOpenZaehlungen();

        verify(zaehlstellenRepository).findAllByStatus(
                eq(List.of(Status.CREATED, Status.INSTRUCTED, Status.COUNTING, Status.ACCOMPLISHED, Status.CORRECTION)), any());
        assertThat(openZaehlungen.size(), is(2));

        openZaehlungen.forEach(openZaehlungDTO -> {
            if (openZaehlungDTO.getStatus().equalsIgnoreCase(zaehlung1.getStatus().name())) {
                assertThat(openZaehlungDTO.getProjektName(), is(zaehlung1.getProjektName()));
                assertThat(openZaehlungDTO.getProjektNummer(), is(zaehlung1.getProjektNummer()));
                assertThat(openZaehlungDTO.getZaehlstellenNummer(), is(zaehlstelle1.getNummer()));
            }
            if (openZaehlungDTO.getStatus().equalsIgnoreCase(zaehlung2.getStatus().name())) {
                assertThat(openZaehlungDTO.getProjektName(), is(zaehlung2.getProjektName()));
                assertThat(openZaehlungDTO.getProjektNummer(), is(zaehlung2.getProjektNummer()));
                assertThat(openZaehlungDTO.getZaehlstellenNummer(), is(zaehlstelle2.getNummer()));
            }
        });
    }

    @Test
    public void erstelleZaehlstelle() throws BrokenInfrastructureException {
        final BearbeiteZaehlstelleDTO dto = BearbeiteZaehlstelleDTORandomFactory.getOne();
        final ZaehlstelleEntity zaehlstelle1 = ZaehlstelleRandomFactory.getOne();

        when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing");
        when(zaehlstelleMapper.bearbeiteDto2bean(dto, stadtbezirkService)).thenReturn(zaehlstelle1);
        when(zaehlstellenRepository.save(any())).thenReturn(zaehlstelle1);

        UUID id = this.zaehlstelleService.erstelleZaehlstelle(dto);

        assertThat(id, is(notNullValue()));
        assertThat(id.toString().length(), is(36));
    }

    @Test
    public void getNextZaehlstellennummer() {
        final ZaehlstelleEntity zaehlstelle1 = ZaehlstelleRandomFactory.getOne();
        zaehlstelle1.setNummer("120105");
        zaehlstelle1.setStadtbezirkNummer(12);
        when(zaehlstellenRepository.findAllByNummerStartsWithAndStadtbezirkNummer("1201", 12)).thenReturn(List.of(zaehlstelle1));
        final NextZaehlstellennummerDTO nextCurrentNumber = this.zaehlstelleService.getNextZaehlstellennummer("1201", 12);
        assertThat(nextCurrentNumber, is(notNullValue()));
        assertThat(nextCurrentNumber.getNummer(), is(equalTo("120106")));
    }

}
