package de.muenchen.dave.domain.mapper;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.mockito.ArgumentMatchers.any;

import com.google.common.base.Splitter;
import de.muenchen.dave.domain.dtos.BearbeiteZaehlstelleDTORandomFactory;
import de.muenchen.dave.domain.dtos.GeoPointDTOAdapter;
import de.muenchen.dave.domain.dtos.LeseZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.laden.LadeAuswertungZaehlstelleKoordinateDTO;
import de.muenchen.dave.domain.dtos.suche.SucheZaehlstelleSuggestDTO;
import de.muenchen.dave.domain.testdatafactories.ZaehlstelleRandomFactory;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.StadtbezirkService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

@Slf4j
public class ZaehlstelleMapperTests {

    private final ZaehlstelleMapper mapper = new ZaehlstelleMapperImpl();

    @Test
    public void testBearbeiteDto2bean() {
        BearbeiteZaehlstelleDTO dto = BearbeiteZaehlstelleDTORandomFactory.getOne();
        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        Mockito.when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing-West");
        ZaehlstelleEntity bean = this.mapper.bearbeiteDto2bean(dto, stadtbezirkService);

        final Set<String> stadtbezirke = new HashSet<>(Splitter.on("-").omitEmptyStrings().trimResults().splitToList(bean.getStadtbezirk()));
        final List<String> expected = new ArrayList<>(dto.getCustomSuchwoerter());
        if (stadtbezirke.size() > 1) {
            expected.addAll(stadtbezirke);
        }
        expected.add(bean.getStadtbezirk());
        assertThat(bean, hasProperty("nummer", equalTo(dto.getNummer())));
        assertThat(bean, hasProperty("stadtbezirkNummer", equalTo(dto.getStadtbezirkNummer())));

        assertThat(bean, hasProperty("suchwoerter", containsInAnyOrder(expected.toArray(new String[0]))));
        assertThat(bean, hasProperty("latitude", equalTo(dto.getPunkt().getLat())));
        assertThat(bean, hasProperty("longitude", equalTo(dto.getPunkt().getLon())));

        dto.setPunkt(null);
        bean = this.mapper.bearbeiteDto2bean(dto, stadtbezirkService);
        var punkt = new GeoPointDTOAdapter(dto.getLat(), dto.getLng());
        assertThat(bean, hasProperty("latitude", equalTo(punkt.getLat())));
        assertThat(bean, hasProperty("longitude", equalTo(punkt.getLon())));

        assertThat(bean, hasProperty("zaehlungen", notNullValue()));
        assertThat(bean.getZaehlungen().size(), equalTo(dto.getZaehlungen().size()));
        assertThat(bean.getZaehlungen().get(0).getKreuzungsname(), equalTo(dto.getZaehlungen().get(0).getKreuzungsname()));
    }

    @Test
    public void testBearbeiteDto2beanUsesStadtbezirkService() {
        final BearbeiteZaehlstelleDTO dto = new BearbeiteZaehlstelleDTO();
        dto.setStadtbezirkNummer(12);
        dto.setStadtbezirk("Abweichender Name");
        dto.setCustomSuchwoerter(List.of("Eigener Suchbegriff"));
        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        Mockito.when(stadtbezirkService.getStadtbezirkName(12)).thenReturn("Schwabing-West");

        final ZaehlstelleEntity bean = mapper.bearbeiteDto2bean(dto, stadtbezirkService);

        assertThat(bean.getStadtbezirk(), is("Schwabing-West"));
        assertThat(bean.getSuchwoerter(), containsInAnyOrder("Schwabing", "West", "Schwabing-West", "Eigener Suchbegriff"));
        Mockito.verify(stadtbezirkService).getStadtbezirkName(12);
    }

    @Test
    public void testBean2BearbeiteDto() {
        ZaehlstelleEntity bean = ZaehlstelleRandomFactory.getOne();

        final BearbeiteZaehlstelleDTO dto = this.mapper.bean2bearbeiteDto(bean);

        assertThat(dto, hasProperty("nummer", equalTo(bean.getNummer())));
        assertThat(dto, hasProperty("stadtbezirkNummer", equalTo(bean.getStadtbezirkNummer())));
        assertThat(dto, hasProperty("customSuchwoerter", equalTo(bean.getCustomSuchwoerter())));
        assertThat(dto, hasProperty("punkt", hasProperty("lat", equalTo(bean.getLatitude()))));
        assertThat(dto, hasProperty("punkt", hasProperty("lon", equalTo(bean.getLongitude()))));

        assertThat(dto, hasProperty("zaehlungen", notNullValue()));
        assertThat(dto.getZaehlungen().size(), equalTo(bean.getZaehlungen().size()));
        assertThat(dto.getZaehlungen().get(0).getKreuzungsname(), equalTo(bean.getZaehlungen().get(0).getKreuzungsname()));
    }

    @Test
    public void testToSucheCounterSuggestDto() {
        ZaehlstelleEntity bean = ZaehlstelleRandomFactory.getOne();
        SucheZaehlstelleSuggestDTO dto = this.mapper.bean2SucheZaehlstelleSuggestDto(bean);

        assertThat(dto, hasProperty("id", equalTo(bean.getId().toString())));
        assertThat(dto, hasProperty("text", equalTo(bean.getNummer() + StringUtils.SPACE + bean.getStadtbezirk())));
    }

    @Test
    public void testBean2LeseZaehlstelleDto() {
        ZaehlstelleEntity bean = ZaehlstelleRandomFactory.getOne();
        LeseZaehlstelleDTO dto = this.mapper.bean2LeseZaehlstelleDto(bean);

        // Check Zählstelle
        assertThat(dto.getId(), is(equalTo(bean.getId().toString())));
        assertThat(dto.getNummer(), is(equalTo(bean.getNummer())));
        assertThat(dto.getStadtbezirk(), is(equalTo(bean.getStadtbezirk())));
        assertThat(dto.getStadtbezirkNummer(), is(equalTo(bean.getStadtbezirkNummer())));
        assertThat(dto.getLat(), is(equalTo(bean.getLatitude())));
        assertThat(dto.getLng(), is(equalTo(bean.getLongitude())));

        // Check Zählungen
        assertThat(dto.getZaehlungen().size(), is(equalTo(bean.getZaehlungen().size())));

    }

    @Test
    public void bean2LadeAuswertungZaehlstelleKoordinateDto() {
        final ZaehlstelleEntity zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setZaehlungen(new ArrayList<>());
        zaehlstelle.setNummer("123456");
        zaehlstelle.setKommentar("Ein Kommentar");
        zaehlstelle.setLatitude(48.1234567);
        zaehlstelle.setLongitude(10.1234567);
        ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setDatum(LocalDate.of(2019, 1, 1));
        zaehlstelle.getZaehlungen().add(zaehlung);

        final LadeAuswertungZaehlstelleKoordinateDTO result = mapper.bean2LadeAuswertungZaehlstelleKoordinateDto(zaehlstelle);
        final LadeAuswertungZaehlstelleKoordinateDTO expected = new LadeAuswertungZaehlstelleKoordinateDTO();
        expected.setNummer("123456");
        expected.setKommentar("Ein Kommentar");
        expected.setLetzteZaehlung(LocalDate.of(2019, 1, 1));
        expected.setLat(48.1234567);
        expected.setLng(10.1234567);
        assertThat(result, is(expected));
    }

}
