package de.muenchen.dave.domain.mapper;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasProperty;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;

import de.muenchen.dave.domain.dtos.BearbeiteZaehlungDTORandomFactory;
import de.muenchen.dave.domain.dtos.GeoPointDTOAdapter;
import de.muenchen.dave.domain.dtos.PkwEinheitDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.dtos.suche.SucheZaehlungSuggestDTO;
import de.muenchen.dave.domain.elasticsearch.ZaehlungRandomFactory;
import de.muenchen.dave.domain.enums.Fahrzeug;
import de.muenchen.dave.domain.enums.Wetter;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.enums.Zaehldauer;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.IndexServiceUtils;
import de.muenchen.dave.util.DaveConstants;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.Test;

@Slf4j
public class ZaehlungMapperTests {

    private final ZaehlungMapper mapper = new ZaehlungMapperImpl();

    @Test
    public void pkwEinheitWirdAlsUnabhaengigeKopieGespeichertUndZurueckgelesen() {
        final var dto = BearbeiteZaehlungDTORandomFactory.getOne();
        final var pkwEinheit = new PkwEinheitDTO();
        pkwEinheit.setPkw(new BigDecimal("1.00"));
        pkwEinheit.setLkw(new BigDecimal("2.00"));
        pkwEinheit.setLastzuege(new BigDecimal("4.00"));
        pkwEinheit.setBusse(new BigDecimal("3.50"));
        pkwEinheit.setKraftraeder(new BigDecimal("0.50"));
        pkwEinheit.setFahrradfahrer(new BigDecimal("0.30"));
        pkwEinheit.setFussgaenger(new BigDecimal("0.10"));
        dto.setPkwEinheit(pkwEinheit);

        final var zaehlung = mapper.bearbeiteDto2bean(dto);
        final var zaehlstelle = new ZaehlstelleEntity();
        zaehlstelle.setLatitude(48.0);
        zaehlstelle.setLongitude(11.0);
        zaehlstelle.setZaehlungen(List.of(zaehlung));
        final var zurueckgelesen = new ZaehlstelleMapperImpl()
                .bean2bearbeiteDto(zaehlstelle, null).getZaehlungen().getFirst().getPkwEinheit();

        assertEquals(pkwEinheit, zurueckgelesen);
        assertNotSame(pkwEinheit, zurueckgelesen);
        pkwEinheit.setPkw(BigDecimal.TEN);
        assertEquals(new BigDecimal("1.00"), zaehlung.getPkwEinheit().getPkw());
    }

    @Test
    public void pkwEinheitBleibtBeimUpdateOhnePkwEinheitErhalten() {
        final var dto = BearbeiteZaehlungDTORandomFactory.getOne();
        final var pkwEinheit = new PkwEinheitDTO();
        pkwEinheit.setPkw(BigDecimal.ONE);
        dto.setPkwEinheit(pkwEinheit);
        final var zaehlung = mapper.bearbeiteDto2bean(dto);

        dto.setPkwEinheit(null);
        mapper.updateEntity(dto, zaehlung);
        assertEquals(BigDecimal.ONE, zaehlung.getPkwEinheit().getPkw());

        pkwEinheit.setPkw(BigDecimal.TEN);
        dto.setPkwEinheit(pkwEinheit);
        mapper.updateEntity(dto, zaehlung);
        assertEquals(BigDecimal.TEN, zaehlung.getPkwEinheit().getPkw());
        assertNull(zaehlung.getPkwEinheit().getLkw());
    }

    @Test
    public void testBearbeiteDto2bean() {
        BearbeiteZaehlungDTO dto = BearbeiteZaehlungDTORandomFactory.getOne();
        ZaehlungEntity bean = this.mapper.bearbeiteDto2bean(dto);

        assertThat(bean, hasProperty("datum", equalTo(dto.getDatum())));
        assertThat(bean, hasProperty("zaehlart", equalTo(Zaehlart.valueOf(dto.getZaehlart()))));
        assertThat(bean, hasProperty("tagesTyp", equalTo("Wochenende")));
        assertThat(bean, hasProperty("projektNummer", equalTo(dto.getProjektNummer())));
        assertThat(bean, hasProperty("projektName", equalTo(dto.getProjektName())));
        assertThat(bean, hasProperty("kategorien", containsInAnyOrder(dto.getKategorien().stream().map(Fahrzeug::toString).toArray())));
        assertThat(bean, hasProperty("zaehlsituation", equalTo(dto.getZaehlsituation())));
        assertThat(bean, hasProperty("zaehlsituationErweitert", equalTo(dto.getZaehlsituationErweitert())));
        assertThat(bean, hasProperty("zaehlIntervall", equalTo(dto.getZaehlIntervall())));
        assertThat(bean, hasProperty("wetter", equalTo(Wetter.valueOf(dto.getWetter()))));
        assertThat(bean, hasProperty("latitude", equalTo(dto.getPunkt().getLat())));
        assertThat(bean, hasProperty("longitude", equalTo(dto.getPunkt().getLon())));

        assertThat(bean, hasProperty("zaehldauer", equalTo(Zaehldauer.valueOf(dto.getZaehldauer()))));
        assertThat(bean, hasProperty("schulZeiten", equalTo(dto.getSchulZeiten())));
        final List<String> expected = new ArrayList<>(dto.getCustomSuchwoerter());
        expected.addAll(bean.getWetter().getSuchwoerter());
        expected.addAll(bean.getZaehldauer().getSuchwoerter());
        expected.addAll(bean.getGeographie());
        expected.add(bean.getJahreszeit());
        expected.add(bean.getProjektName());
        expected.add(bean.getJahr());
        expected.add(bean.getMonat());
        expected.add(bean.getTagesTyp());
        expected.add(bean.getDatum().format(IndexServiceUtils.DDMMYYYY));
        expected.add(bean.getDatum().getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.GERMANY));

        if (bean.getSonderzaehlung()) {
            expected.add("Sonderzählung");
        }

        assertThat(bean, hasProperty("suchwoerter", containsInAnyOrder(expected.toArray(new String[0]))));

        // Datum mappings (TODO)
        assertThat(bean, hasProperty("jahr", equalTo(String.valueOf(dto.getDatum().getYear()))));
        assertThat(bean, hasProperty("monat", notNullValue()));
        assertThat(bean, hasProperty("jahreszeit", notNullValue()));

        // Sonderzählung mapping
        assertThat(bean, hasProperty("sonderzaehlung", is(dto.isSonderzaehlung())));

        dto.setPunkt(null);
        bean = this.mapper.bearbeiteDto2bean(dto);
        assertThat(bean, hasProperty("latitude", equalTo(dto.getLat())));
        assertThat(bean, hasProperty("longitude", equalTo(dto.getLng())));
    }

    @Test
    public void testBearbeiteDto2bean_punktHasPriorityOverLatLng() {
        final BearbeiteZaehlungDTO dto = BearbeiteZaehlungDTORandomFactory.getOne();
        dto.setLat(48.0);
        dto.setLng(11.0);
        dto.setPunkt(new GeoPointDTOAdapter(48.1, 11.1));

        final ZaehlungEntity bean = this.mapper.bearbeiteDto2bean(dto);

        assertThat(bean, hasProperty("latitude", equalTo(dto.getPunkt().getLat())));
        assertThat(bean, hasProperty("longitude", equalTo(dto.getPunkt().getLon())));
    }

    @Test
    public void testBean2SucheZaehlungsSuggestDto() {
        ZaehlungEntity bean = ZaehlungRandomFactory.getOne();
        SucheZaehlungSuggestDTO dto = this.mapper.bean2SucheZaehlungSuggestDto(bean);

        assertThat(dto, hasProperty("id", equalTo(bean.getId().toString())));
        assertThat(dto, hasProperty("text",
                equalTo(bean.getDatum().format(DateTimeFormatter.ofPattern(DaveConstants.DATE_FORMAT)) + StringUtils.SPACE + bean.getProjektName())));
    }
}
