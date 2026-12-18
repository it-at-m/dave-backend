package de.muenchen.dave.domain.mapper;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.google.common.base.Splitter;
import de.muenchen.dave.domain.enums.Fahrzeugklasse;
import de.muenchen.dave.domain.enums.MessstelleStatus;
import de.muenchen.dave.domain.mapper.detektor.MessstelleReceiverMapper;
import de.muenchen.dave.domain.mapper.detektor.MessstelleReceiverMapperImpl;
import de.muenchen.dave.domain.messtellen.MessfaehigkeitEntity;
import de.muenchen.dave.domain.messtellen.MessquerschnittEntity;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.testdatafactories.MessquerschnittRandomFactory;
import de.muenchen.dave.domain.testdatafactories.MessstelleRandomFactory;
import de.muenchen.dave.geodateneai.gen.model.MessfaehigkeitDto;
import de.muenchen.dave.geodateneai.gen.model.MessquerschnittDto;
import de.muenchen.dave.geodateneai.gen.model.MessstelleDto;
import de.muenchen.dave.services.StadtbezirkService;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mockito;

@Slf4j
class MessstelleReceiverMapperTests {

    private MessstelleReceiverMapper mapper;

    @BeforeEach
    void beforeEach() throws IllegalAccessException {
        mapper = new MessstelleReceiverMapperImpl();
        FieldUtils.writeField(mapper, "fahrzeugklassenMapper", new FahrzeugklassenMapperImpl(), true);
        FieldUtils.writeField(mapper, "verkehrsartMapper", new VerkehrsartMapperImpl(), true);
    }

    @Test
    void testCreateMessstelle() {
        final MessstelleDto dto = MessstelleRandomFactory.getMessstelleDto();

        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing-West");
        final MessstelleEntity expected = new MessstelleEntity();
        expected.setMstId(dto.getMstId());
        expected.setName(dto.getName());
        expected.setStatus(MessstelleStatus.valueOf(dto.getStatus().getValue()));
        expected.setRealisierungsdatum(dto.getRealisierungsdatum());
        expected.setAbbaudatum(dto.getAbbaudatum());
        expected.setStadtbezirkNummer(dto.getStadtbezirkNummer());
        expected.setBemerkung(dto.getBemerkung());
        expected.setDatumLetztePlausibleMessung(dto.getDatumLetztePlausibleMessung());
        expected.setLatitude(dto.getLatitude());
        expected.setLongitude(dto.getLongitude());
        expected.setSichtbarDatenportal(false);
        expected.setGeprueft(false);
        expected.setSuchwoerter(new ArrayList<>());
        expected.setHersteller(dto.getHersteller());
        expected.setFahrzeugklasse(new FahrzeugklassenMapperImpl().map(dto.getFahrzeugklasse()));
        expected.setDetektierteVerkehrsart(new VerkehrsartMapperImpl().map(dto.getDetektierteVerkehrsart()));
        final String stadtbezirkBezeichnung = "Schwabing-West";
        final Set<String> stadtbezirke = new HashSet<>(Splitter.on("-").omitEmptyStrings().trimResults().splitToList(stadtbezirkBezeichnung));
        expected.getSuchwoerter().addAll(stadtbezirke);
        if (CollectionUtils.isNotEmpty(stadtbezirke) && stadtbezirke.size() > 1) {
            expected.getSuchwoerter().add(stadtbezirkBezeichnung);
        }
        expected.getSuchwoerter().add(dto.getName());
        expected.getSuchwoerter().add(dto.getMstId());

        expected.setMessquerschnitte(mapper.createMessquerschnitte(dto.getMessquerschnitte()));
        expected.setMessfaehigkeiten(mapper.createMessfaehigkeit(dto.getMessfaehigkeiten()));

        final Set<Fahrzeugklasse> distinctFahrzeugklassenOfMessfaehigkeiten = expected.getMessfaehigkeiten().stream()
                .map(MessfaehigkeitEntity::getFahrzeugklasse)
                .collect(Collectors.toSet());
        if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.ACHT_PLUS_EINS)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.ACHT_PLUS_EINS);
        } else if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.ZWEI_PLUS_EINS)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.ZWEI_PLUS_EINS);
        } else if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.SUMME_KFZ)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.SUMME_KFZ);
        } else if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.RAD)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.RAD);
        }

        final MessstelleEntity messstelle = this.mapper.createMessstelle(dto, stadtbezirkService);
        Assertions.assertThat(messstelle)
                .isNotNull()
                .usingRecursiveComparison()
                .ignoringCollectionOrderInFieldsMatchingRegexes(".*")
                .ignoringFields("id", "messquerschnitte.id")
                .isEqualTo(expected);
        Assertions.assertThat(messstelle.getId())
                .isNotNull();
        messstelle.getMessquerschnitte().forEach(messquerschnitt -> Assertions.assertThat(messquerschnitt.getId())
                .isNotNull());
    }

    @Test
    void testDtoToMessquerschnitt() {
        final MessquerschnittDto dto = MessquerschnittRandomFactory.getMessquerschnittDto();
        final MessquerschnittEntity expected = new MessquerschnittEntity();
        expected.setMqId(dto.getMqId());
        expected.setLongitude(dto.getLongitude());
        expected.setLatitude(dto.getLatitude());
        expected.setStrassenname(dto.getStrassenname());
        expected.setLageMessquerschnitt(dto.getLageMessquerschnitt());
        expected.setFahrtrichtung(dto.getFahrtrichtung());
        expected.setAnzahlFahrspuren(dto.getAnzahlFahrspuren());
        expected.setAnzahlDetektoren(dto.getAnzahlDetektoren());

        final MessquerschnittEntity actual = this.mapper.createMessquerschnitt(dto);
        Assertions.assertThat(actual)
                .isNotNull()
                .usingRecursiveComparison()
                .ignoringFields("id", "punkt")
                .isEqualTo(expected);

        Assertions.assertThat(actual.getLatitude()).isEqualTo(dto.getLatitude());
        Assertions.assertThat(actual.getLongitude()).isEqualTo(dto.getLongitude());
        Assertions.assertThat(actual.getId())
                .isNotNull();
    }

    @Test
    void testUpdateMessquerschnittPreservesExistingCoordinates() {
        final MessquerschnittEntity existing = new MessquerschnittEntity();
        existing.setLatitude(48.1);
        existing.setLongitude(11.5);
        existing.setStandort("Alter Standort");
        final MessquerschnittDto dto = new MessquerschnittDto();
        dto.setLatitude(48.2);
        dto.setLongitude(11.6);
        dto.setStrassenname("Neue Straße");

        final MessquerschnittEntity actual = mapper.updateMessquerschnitt(existing, dto, null);

        Assertions.assertThat(actual.getLatitude()).isEqualTo(48.1);
        Assertions.assertThat(actual.getLongitude()).isEqualTo(11.5);
        Assertions.assertThat(actual.getStandort()).isEqualTo("Alter Standort");
        Assertions.assertThat(actual.getStrassenname()).isEqualTo("Neue Straße");
    }

    @Test
    void testUpdateMessquerschnittFillsMissingCoordinates() {
        final MessquerschnittEntity existing = new MessquerschnittEntity();
        final MessquerschnittDto dto = new MessquerschnittDto();
        dto.setLatitude(48.2);
        dto.setLongitude(11.6);

        final MessquerschnittEntity actual = mapper.updateMessquerschnitt(existing, dto, null);

        Assertions.assertThat(actual.getLatitude()).isEqualTo(48.2);
        Assertions.assertThat(actual.getLongitude()).isEqualTo(11.6);
    }

    @Test
    void testUpdateMessquerschnittDoesNotReplacePartialCoordinates() {
        final MessquerschnittEntity existing = new MessquerschnittEntity();
        existing.setLatitude(48.1);
        final MessquerschnittDto dto = new MessquerschnittDto();
        dto.setLatitude(48.2);
        dto.setLongitude(11.6);

        final MessquerschnittEntity actual = mapper.updateMessquerschnitt(existing, dto, null);

        Assertions.assertThat(actual.getLatitude()).isEqualTo(48.1);
        Assertions.assertThat(actual.getLongitude()).isNull();
    }

    @Test
    void testUpdateMessquerschnittDoesNotCopyPartialDtoCoordinates() {
        final MessquerschnittEntity existing = new MessquerschnittEntity();
        final MessquerschnittDto dto = new MessquerschnittDto();
        dto.setLatitude(48.2);

        final MessquerschnittEntity actual = mapper.updateMessquerschnitt(existing, dto, null);

        Assertions.assertThat(actual.getLatitude()).isNull();
        Assertions.assertThat(actual.getLongitude()).isNull();
    }

    @Test
    void testUpdateMessstelle() {
        final MessstelleEntity bean = MessstelleRandomFactory.getMessstelle();

        final MessstelleDto updatedData = MessstelleRandomFactory.getMessstelleDto();

        final MessstelleEntity expected = new MessstelleEntity();
        //geandert
        expected.setMstId(updatedData.getMstId());
        expected.setName(updatedData.getName());
        expected.setStatus(MessstelleStatus.valueOf(updatedData.getStatus().getValue()));
        expected.setBemerkung(updatedData.getBemerkung());
        expected.setStadtbezirkNummer(updatedData.getStadtbezirkNummer());
        expected.setRealisierungsdatum(updatedData.getRealisierungsdatum());
        expected.setAbbaudatum(updatedData.getAbbaudatum());
        expected.setHersteller(updatedData.getHersteller());
        expected.setFahrzeugklasse(bean.getFahrzeugklasse());
        expected.setDetektierteVerkehrsart(new VerkehrsartMapperImpl().map(updatedData.getDetektierteVerkehrsart()));
        expected.setSuchwoerter(new ArrayList<>());
        expected.getSuchwoerter().addAll(bean.getCustomSuchwoerter());
        expected.getSuchwoerter().add(updatedData.getMstId());
        expected.getSuchwoerter().add(updatedData.getName());
        final String stadtbezirk = "Schwabing-West";
        final Set<String> stadtbezirke = new HashSet<>(Splitter.on("-").omitEmptyStrings().trimResults().splitToList(stadtbezirk));
        expected.getSuchwoerter().addAll(stadtbezirke);
        if (CollectionUtils.isNotEmpty(stadtbezirke) && stadtbezirke.size() > 1) {
            expected.getSuchwoerter().add(stadtbezirk);
        }
        expected.setMessfaehigkeiten(this.mapper.createMessfaehigkeit(updatedData.getMessfaehigkeiten()));
        expected.setDatumLetztePlausibleMessung(updatedData.getDatumLetztePlausibleMessung());

        // unveraendert
        expected.setId(bean.getId());
        expected.setSichtbarDatenportal(bean.getSichtbarDatenportal());
        expected.setGeprueft(bean.getGeprueft());
        expected.setLageplanVorhanden(bean.getLageplanVorhanden());
        expected.setKommentar(bean.getKommentar());
        expected.setStandort(bean.getStandort());
        expected.setCustomSuchwoerter(bean.getCustomSuchwoerter());
        expected.setLatitude(bean.getLatitude());
        expected.setLongitude(bean.getLongitude());
        expected.setMessquerschnitte(bean.getMessquerschnitte());

        final Set<Fahrzeugklasse> distinctFahrzeugklassenOfMessfaehigkeiten = expected.getMessfaehigkeiten().stream()
                .map(MessfaehigkeitEntity::getFahrzeugklasse)
                .collect(Collectors.toSet());
        if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.ACHT_PLUS_EINS)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.ACHT_PLUS_EINS);
        } else if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.ZWEI_PLUS_EINS)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.ZWEI_PLUS_EINS);
        } else if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.SUMME_KFZ)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.SUMME_KFZ);
        } else if (distinctFahrzeugklassenOfMessfaehigkeiten.contains(Fahrzeugklasse.RAD)) {
            expected.setFahrzeugklasse(Fahrzeugklasse.RAD);
        }

        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing-West");
        final MessstelleEntity actual = this.mapper.updateMessstelle(bean, updatedData, stadtbezirkService);
        Assertions.assertThat(actual)
                .isNotNull()
                .usingRecursiveComparison()
                .ignoringCollectionOrderInFieldsMatchingRegexes(".*")
                .isEqualTo(expected);
    }

    @Test
    void testUpdateMessstelle_keepsFahrzeugklasseWhenMessfaehigkeitenAreUnknown() {
        final MessstelleEntity bean = MessstelleRandomFactory.getMessstelle();
        bean.setFahrzeugklasse(Fahrzeugklasse.ACHT_PLUS_EINS);
        final MessstelleDto updatedData = MessstelleRandomFactory.getMessstelleDto();
        updatedData.setFahrzeugklasse(MessstelleDto.FahrzeugklasseEnum.ZWEI_PLUS_EINS);
        updatedData.getMessfaehigkeiten()
                .forEach(messfaehigkeit -> messfaehigkeit.setFahrzeugklasse(MessfaehigkeitDto.FahrzeugklasseEnum.UNBEKANNT));

        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing-West");

        final MessstelleEntity actual = mapper.updateMessstelle(bean, updatedData, stadtbezirkService);

        Assertions.assertThat(actual.getFahrzeugklasse()).isEqualTo(Fahrzeugklasse.ACHT_PLUS_EINS);
        Assertions.assertThat(actual.getMessfaehigkeiten())
                .extracting(MessfaehigkeitEntity::getFahrzeugklasse)
                .containsOnlyNulls();
    }

    @ParameterizedTest
    @CsvSource(
        {
                "ACHT_PLUS_EINS, ZWEI_PLUS_EINS, ACHT_PLUS_EINS",
                "ZWEI_PLUS_EINS, SUMME_KFZ, ZWEI_PLUS_EINS",
                "SUMME_KFZ, RAD, SUMME_KFZ",
                "RAD, UNBEKANNT, RAD"
        }
    )
    void testUpdateMessstelleUsesHighestFahrzeugklasse(
            final MessfaehigkeitDto.FahrzeugklasseEnum first,
            final MessfaehigkeitDto.FahrzeugklasseEnum second,
            final Fahrzeugklasse expected) {
        final MessstelleEntity bean = MessstelleRandomFactory.getMessstelle();
        bean.setFahrzeugklasse(Fahrzeugklasse.ACHT_PLUS_EINS);
        final MessstelleDto updatedData = MessstelleRandomFactory.getMessstelleDto();
        updatedData.setFahrzeugklasse(MessstelleDto.FahrzeugklasseEnum.UNBEKANNT);
        final MessfaehigkeitDto firstMessfaehigkeit = new MessfaehigkeitDto();
        firstMessfaehigkeit.setFahrzeugklasse(first);
        final MessfaehigkeitDto secondMessfaehigkeit = new MessfaehigkeitDto();
        secondMessfaehigkeit.setFahrzeugklasse(second);
        updatedData.setMessfaehigkeiten(List.of(firstMessfaehigkeit, secondMessfaehigkeit));
        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing-West");

        final MessstelleEntity actual = mapper.updateMessstelle(bean, updatedData, stadtbezirkService);

        Assertions.assertThat(actual.getFahrzeugklasse()).isEqualTo(expected);
    }

    @Test
    void statusMapping() {
        final MessstelleDto messstelleDto = MessstelleRandomFactory.getMessstelleDto();
        final StadtbezirkService stadtbezirkService = Mockito.mock(StadtbezirkService.class);
        when(stadtbezirkService.getStadtbezirkName(any())).thenReturn("Schwabing-West");
        messstelleDto.setStatus(MessstelleDto.StatusEnum.IN_BESTAND);
        final MessstelleEntity messstelle = mapper.createMessstelle(messstelleDto, stadtbezirkService);
        Assertions.assertThat(messstelle.getStatus()).isEqualTo(MessstelleStatus.IN_BESTAND);
    }
}
