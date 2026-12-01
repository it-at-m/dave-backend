package de.muenchen.dave.services;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;

import com.google.common.collect.Lists;
import de.muenchen.dave.domain.dtos.ZaehlartenKarteDTO;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.enums.Wetter;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.util.SuchwortUtil;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

@Slf4j
public class SucheServiceTest {

    private final SucheService service = new SucheService(
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);

    @Test
    public void mapZaehlungenToZaehlartenKarte() {
        List<ZaehlungEntity> zaehlungen = null;
        assertThat(SucheService.mapZaehlungenToZaehlartenKarte(zaehlungen), is(new HashSet<>()));

        zaehlungen = new ArrayList<>();
        assertThat(SucheService.mapZaehlungenToZaehlartenKarte(zaehlungen), is(new HashSet<>()));

        ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setZaehlart(Zaehlart.FJS);
        zaehlung.setLatitude(1D);
        zaehlung.setLongitude(2D);
        zaehlungen.add(zaehlung);

        zaehlung = new ZaehlungEntity();
        zaehlung.setZaehlart(Zaehlart.QJS);
        zaehlung.setLatitude(3D);
        zaehlung.setLongitude(4D);
        zaehlungen.add(zaehlung);

        zaehlung = new ZaehlungEntity();
        zaehlung.setZaehlart(Zaehlart.N);
        zaehlung.setLatitude(3D);
        zaehlung.setLongitude(4D);
        zaehlungen.add(zaehlung);

        zaehlung = new ZaehlungEntity();
        zaehlung.setZaehlart(Zaehlart.T);
        zaehlung.setLatitude(3D);
        zaehlung.setLongitude(4D);
        zaehlungen.add(zaehlung);

        Set<ZaehlartenKarteDTO> expected = new HashSet<>();
        ZaehlartenKarteDTO zaehlartenKarte = new ZaehlartenKarteDTO();
        zaehlartenKarte.setLatitude(1.0);
        zaehlartenKarte.setLongitude(2.0);
        zaehlartenKarte.setZaehlarten(new TreeSet<>(List.of("FjS")));
        expected.add(zaehlartenKarte);

        zaehlartenKarte = new ZaehlartenKarteDTO();
        zaehlartenKarte.setLatitude(3.0);
        zaehlartenKarte.setLongitude(4.0);
        zaehlartenKarte.setZaehlarten(new TreeSet<>(Arrays.asList("K", "QjS", "T")));
        expected.add(zaehlartenKarte);

        assertThat(SucheService.mapZaehlungenToZaehlartenKarte(zaehlungen), is(expected));
    }

    @Test
    public void testIsDate() {
        assertThat(this.service.isDate("01.01.01"), is(true));
        assertThat(this.service.isDate("01.01.2001"), is(true));
        assertThat(this.service.isDate("01.1.01"), is(true));
        assertThat(this.service.isDate("01.1.2001"), is(true));
        assertThat(this.service.isDate("1.01.01"), is(true));
        assertThat(this.service.isDate("1.01.2001"), is(true));
        assertThat(this.service.isDate("1.1.01"), is(true));
        assertThat(this.service.isDate("1.1.2001"), is(true));

        assertThat(this.service.isDate("1.1.2011"), is(true));
        assertThat(this.service.isDate("1.12.11"), is(true));
        assertThat(this.service.isDate("Datum"), is(false));
    }

    @Test
    public void testCreateQueryString() {
        assertThat(this.service.createQueryString("foo bar"), is(equalTo("foo* bar*")));
        assertThat(this.service.createQueryString("foo bar 1.12"), is(equalTo("foo* bar* 01.12.*")));
    }

    @Test
    public void testCleanseDateAndReturnIfWordIsDateOrJustReturnWord() {
        String d1 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("12.1.16");
        assertThat(d1, is(equalTo("12.01.2016")));

        String d2 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("foo");
        assertThat(d2, is(equalTo("foo")));

        String d3 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("12.3");
        assertThat(d3, is(equalTo("12.03.")));

        String d4 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("12");
        assertThat(d4, is(equalTo("12")));

        String d5 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("1");
        assertThat(d5, is(equalTo("1")));

        String d6 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("3.");
        assertThat(d6, is(equalTo("03.")));

        String d7 = this.service.cleanseDateAndReturnIfWordIsDateOrJustReturnWord("12.1.90");
        assertThat(d7, is(equalTo("12.01.1990")));
    }

    @Test
    public void testFilterZaehlung() {
        ZaehlungEntity z1 = new ZaehlungEntity();
        z1.setDatum(LocalDate.parse("2017-04-03"));
        z1.setProjektName("Foobla");
        z1.setWetter(Wetter.SUNNY);
        z1.setGeographie(List.of());
        z1.setSuchwoerter(new ArrayList<>(SuchwortUtil.generateSuchworteOfZaehlung(z1)));

        ArrayList<String> w1 = Lists.newArrayList("Moosach", "Foo");
        assertThat(this.service.filterZaehlung(w1, z1), is(true));

        ArrayList<String> w2 = Lists.newArrayList("Moosach", "Bar", "3.");
        assertThat(this.service.filterZaehlung(w2, z1), is(true));

        ArrayList<String> w3 = Lists.newArrayList("Moosach", "Bar", "3");
        assertThat(this.service.filterZaehlung(w3, z1), is(false));

        ArrayList<String> w4 = Lists.newArrayList("Moosach", "Bar", "4.");
        assertThat(this.service.filterZaehlung(w4, z1), is(false));
    }

    @Test
    public void testCheckZaehlstelleForZaehlung() {
        ZaehlstelleEntity zs1 = new ZaehlstelleEntity();
        ZaehlungEntity z1 = new ZaehlungEntity();
        z1.setDatum(LocalDate.parse("2017-04-03"));
        z1.setProjektName("Foobla");
        z1.setWetter(Wetter.SUNNY);
        z1.setGeographie(List.of());
        z1.setSuchwoerter(new ArrayList<>(SuchwortUtil.generateSuchworteOfZaehlung(z1)));
        ZaehlungEntity z2 = new ZaehlungEntity();
        z2.setDatum(LocalDate.parse("2014-07-20"));
        z2.setProjektName("foo");
        z2.setSuchwoerter(new ArrayList<>(SuchwortUtil.generateSuchworteOfZaehlung(z2)));
        ZaehlungEntity z3 = new ZaehlungEntity();
        z3.setDatum(LocalDate.parse("2019-08-04"));
        z3.setProjektName("bar");
        z3.setSuchwoerter(new ArrayList<>(SuchwortUtil.generateSuchworteOfZaehlung(z3)));
        zs1.setZaehlungen(Lists.newArrayList(z1, z2, z3));

        // Test mit Datum
        Optional<ZaehlungEntity> optionalZaehlung1 = this.service.checkZaehlstelleForZaehlung(zs1, "Nymphenburg 20 bla");
        assertThat(optionalZaehlung1.isPresent(), is(true));
        assertThat(optionalZaehlung1.get(), is(equalTo(z2)));

        // Test mit falschem Datum
        Optional<ZaehlungEntity> optionalZaehlung2 = this.service.checkZaehlstelleForZaehlung(zs1, "Nymphenburg 27.03.2018");
        assertThat(optionalZaehlung2.isPresent(), is(false));

        // Test mit "Foo" (groß)
        Optional<ZaehlungEntity> optionalZaehlung3 = this.service.checkZaehlstelleForZaehlung(zs1, "Nymphenburg Foo Bla");
        assertThat(optionalZaehlung3.isPresent(), is(true));
        assertThat(optionalZaehlung3.get(), is(equalTo(z1)));

        // Test mit "foo" (klein)
        Optional<ZaehlungEntity> optionalZaehlung4 = this.service.checkZaehlstelleForZaehlung(zs1, "Nymphenburg foo Bla");
        assertThat(optionalZaehlung4.isPresent(), is(true));
        assertThat(optionalZaehlung4.get(), is(equalTo(z1)));

        // Test mit falschem Text
        Optional<ZaehlungEntity> optionalZaehlung5 = this.service.checkZaehlstelleForZaehlung(zs1, "Nymphenburg Foobar Bla");
        assertThat(optionalZaehlung5.isPresent(), is(false));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void testGetNeuesteErlaubteZaehlungOhneZaehlungen(final boolean isRoleAdmin) {
        assertThat(SucheService.getNeuesteErlaubteZaehlung(null, isRoleAdmin), is(nullValue()));
        assertThat(SucheService.getNeuesteErlaubteZaehlung(List.of(), isRoleAdmin), is(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void testGetNeuesteErlaubteZaehlungOhneErlaubtenStatus(final boolean isRoleAdmin) {
        final List<ZaehlungEntity> zaehlungen = List.of(
                createZaehlung(Status.CREATED, LocalDate.of(2025, 1, 1)),
                createZaehlung(Status.INACTIVE, LocalDate.of(2025, 2, 1)));

        assertThat(SucheService.getNeuesteErlaubteZaehlung(zaehlungen, isRoleAdmin), is(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void testGetNeuesteErlaubteZaehlungMitEinzelnerAktiverZaehlung(final boolean isRoleAdmin) {
        final ZaehlungEntity zaehlung = createZaehlung(Status.ACTIVE, LocalDate.of(2025, 1, 1));

        assertThat(SucheService.getNeuesteErlaubteZaehlung(List.of(zaehlung), isRoleAdmin), is(sameInstance(zaehlung)));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void testGetNeuesteErlaubteZaehlungMitEinzelnerAbgeschlossenerZaehlung(final boolean isRoleAdmin) {
        final ZaehlungEntity zaehlung = createZaehlung(Status.ACCOMPLISHED, LocalDate.of(2025, 1, 1));

        if (isRoleAdmin) {
            assertThat(SucheService.getNeuesteErlaubteZaehlung(List.of(zaehlung), true), is(sameInstance(zaehlung)));
        } else {
            assertThat(SucheService.getNeuesteErlaubteZaehlung(List.of(zaehlung), false), is(nullValue()));
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void testGetNeuesteErlaubteZaehlungAusUnsortierterListe(final boolean isRoleAdmin) {
        final ZaehlungEntity aeltereAktiveZaehlung = createZaehlung(Status.ACTIVE, LocalDate.of(2025, 1, 1));
        final ZaehlungEntity neuereAktiveZaehlung = createZaehlung(Status.ACTIVE, LocalDate.of(2025, 2, 1));
        final ZaehlungEntity abgeschlosseneZaehlung = createZaehlung(Status.ACCOMPLISHED, LocalDate.of(2025, 3, 1));
        final ZaehlungEntity inaktiveZaehlung = createZaehlung(Status.INACTIVE, LocalDate.of(2025, 4, 1));
        final List<ZaehlungEntity> zaehlungen = List.of(
                neuereAktiveZaehlung, inaktiveZaehlung, aeltereAktiveZaehlung, abgeschlosseneZaehlung);
        final ZaehlungEntity expected = isRoleAdmin ? abgeschlosseneZaehlung : neuereAktiveZaehlung;

        assertThat(SucheService.getNeuesteErlaubteZaehlung(zaehlungen, isRoleAdmin), is(sameInstance(expected)));
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    public void testGetNeuesteErlaubteZaehlungBevorzugtNeuereAktiveZaehlung(final boolean isRoleAdmin) {
        final ZaehlungEntity abgeschlosseneZaehlung = createZaehlung(Status.ACCOMPLISHED, LocalDate.of(2025, 1, 1));
        final ZaehlungEntity aktiveZaehlung = createZaehlung(Status.ACTIVE, LocalDate.of(2025, 2, 1));

        assertThat(SucheService.getNeuesteErlaubteZaehlung(List.of(aktiveZaehlung, abgeschlosseneZaehlung), isRoleAdmin),
                is(sameInstance(aktiveZaehlung)));
    }

    @ParameterizedTest
    @CsvSource(
        {
                "ACTIVE, false, true",
                "ACTIVE, true, true",
                "ACCOMPLISHED, false, false",
                "ACCOMPLISHED, true, true",
                "CREATED, false, false",
                "CREATED, true, false",
                "INSTRUCTED, false, false",
                "INSTRUCTED, true, false",
                "COUNTING, false, false",
                "COUNTING, true, false",
                "CORRECTION, false, false",
                "CORRECTION, true, false",
                "INACTIVE, false, false",
                "INACTIVE, true, false",
                "active, false, true",
                "aCtIvE, true, true",
                "accomplished, false, false",
                "aCcOmPlIsHeD, true, true",
                "UNKNOWN, false, false",
                "UNKNOWN, true, false"
        }
    )
    public void testIsZaehlungsstatusErlaubt(final Status status, final boolean isRoleAdmin, final boolean expected) {
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setStatus(status);

        assertThat(SucheService.isZaehlungsstatusErlaubt(zaehlung, isRoleAdmin), is(expected));
    }

    @ParameterizedTest(name = "[{index}] Anwender={0}, Sonderzählung={1}, erlaubt={2}")
    @CsvSource(
            value = {
                    "true, true, false",
                    "true, false, true",
                    "true, NULL, true",
                    "false, true, true",
                    "false, false, true",
                    "false, NULL, true"
            }, nullValues = "NULL"
    )
    public void testIsSonderzaehlungErlaubt(final boolean isRoleAnwender, final Boolean sonderzaehlung, final boolean expectedErlaubt) {
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setSonderzaehlung(sonderzaehlung);

        assertThat(SucheService.isSonderzaehlungErlaubt(zaehlung, isRoleAnwender), is(expectedErlaubt));
    }

    private static ZaehlungEntity createZaehlung(final Status status, final LocalDate datum) {
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setStatus(status);
        zaehlung.setDatum(datum);
        return zaehlung;
    }

}
