package de.muenchen.dave.spring.services.auswertung;

import static de.muenchen.dave.TestConstants.SPRING_NO_SECURITY_PROFILE;
import static de.muenchen.dave.TestConstants.SPRING_TEST_PROFILE;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;

import de.muenchen.dave.DaveBackendApplication;
import de.muenchen.dave.domain.PkwEinheit;
import de.muenchen.dave.domain.dtos.laden.LadeAuswertungZaehlstelleKoordinateDTO;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.elasticsearch.CustomSuggestIndex;
import de.muenchen.dave.repositories.elasticsearch.MessstelleIndex;
import de.muenchen.dave.repositories.elasticsearch.ZaehlstelleIndex;
import de.muenchen.dave.services.ZaehlstelleIndexService;
import de.muenchen.dave.services.auswertung.AuswertungZaehlstellenKoordinateService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(
        classes = { DaveBackendApplication.class }, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
                "spring.datasource.url=jdbc:h2:mem:dave;DB_CLOSE_ON_EXIT=FALSE" }
)
@ActiveProfiles(profiles = { SPRING_TEST_PROFILE, SPRING_NO_SECURITY_PROFILE })
@Slf4j
class AuswertungZaehlstellenKoordinateServiceTest {

    @Autowired
    private AuswertungZaehlstellenKoordinateService auswertungZaehlstellenKoordinateService;

    @MockitoBean
    private ZaehlstelleIndex zaehlstelleIndex;

    @MockitoBean
    private MessstelleIndex messstelleIndex;

    @MockitoBean
    private CustomSuggestIndex customSuggestIndex;

    @MockitoBean
    private ZaehlstelleIndexService indexService;

    @MockitoBean
    private PkwEinheit pkwEinheit;

    @Test
    void getAuswertungZaehlstellenKoordinate() {
        final List<ZaehlstelleEntity> zaehlstellen = new ArrayList<>();

        ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setZaehlungen(new ArrayList<>());
        zaehlstelle.setNummer("654321");
        zaehlstelle.setKommentar("Ein Kommentar");
        zaehlstelle.setLatitude(40.1234567);
        zaehlstelle.setLongitude(9.1234567);
        ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setDatum(LocalDate.of(2018, 1, 1));
        zaehlstelle.getZaehlungen().add(zaehlung);
        zaehlstellen.add(zaehlstelle);

        zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setZaehlungen(new ArrayList<>());
        zaehlstelle.setNummer("123456");
        zaehlstelle.setKommentar("Ein Kommentar");
        zaehlstelle.setLatitude(48.1234567);
        zaehlstelle.setLongitude(10.1234567);
        zaehlung = new ZaehlungEntity();
        zaehlung.setDatum(LocalDate.of(2019, 1, 1));
        zaehlstelle.getZaehlungen().add(zaehlung);
        zaehlstellen.add(zaehlstelle);

        when(indexService.getAllZaehlstellen()).thenReturn(zaehlstellen);

        final List<LadeAuswertungZaehlstelleKoordinateDTO> resultList = auswertungZaehlstellenKoordinateService.getAuswertungZaehlstellenKoordinate();
        final List<LadeAuswertungZaehlstelleKoordinateDTO> expectedList = new ArrayList<>();
        LadeAuswertungZaehlstelleKoordinateDTO expected = new LadeAuswertungZaehlstelleKoordinateDTO();
        expected.setNummer("123456");
        expected.setKommentar("Ein Kommentar");
        expected.setLetzteZaehlung(LocalDate.of(2019, 1, 1));
        expected.setLat(48.1234567);
        expected.setLng(10.1234567);
        expectedList.add(expected);

        expected = new LadeAuswertungZaehlstelleKoordinateDTO();
        expected.setNummer("654321");
        expected.setKommentar("Ein Kommentar");
        expected.setLetzteZaehlung(LocalDate.of(2018, 1, 1));
        expected.setLat(40.1234567);
        expected.setLng(9.1234567);
        expectedList.add(expected);

        assertThat(resultList, is(expectedList));
    }

}
