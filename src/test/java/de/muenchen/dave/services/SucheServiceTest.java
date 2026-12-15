package de.muenchen.dave.services;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.hamcrest.Matchers.sameInstance;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.dtos.ZaehlartenKarteDTO;
import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.dtos.suche.SucheWordSuggestDTO;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.mapper.SearchAndFilterOptionsMapper;
import de.muenchen.dave.domain.mapper.ZaehlstelleMapper;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsZaehlstelle;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.CustomSuggestRepository;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.PageRequest;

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
    public void testCreateQueryString() {
        assertThat(this.service.createQueryString("foo bar"), is(equalTo("foo:* bar:*")));
        assertThat(this.service.createQueryString("foo bar 112"), is(equalTo("foo:* bar:* 112:*")));
        assertThat(this.service.createQueryString("bab&"), is(equalTo("bab:*")));
        assertThat(this.service.createQueryString("foo|bar"), is(equalTo("foo:* bar:*")));
        assertThat(this.service.createQueryString("&|!():*<>"), is(equalTo("")));
    }

    @Test
    public void testGetComplexSuggest_WithOnlyIllegalCharacters() {
        final var result = this.service.getComplexSuggest("&|!():*<>", new SearchAndFilterOptionsDTO(), false);

        assertThat(result.getWordSuggests(), is(List.of()));
        assertThat(result.getZaehlstellenSuggests(), is(List.of()));
        assertThat(result.getZaehlungenSuggests(), is(List.of()));
        assertThat(result.getMessstellenSuggests(), is(List.of()));
    }

    @Test
    public void testGetWordSuggestions() {
        final CustomSuggestRepository customSuggestRepository = mock(CustomSuggestRepository.class);
        when(customSuggestRepository.findSuggestionsStartingWith(eq("Mar"), eq(PageRequest.of(0, 3))))
                .thenReturn(List.of("Marienplatz", "Mariahilfplatz"));
        final SucheService sucheService = new SucheService(
                null,
                null,
                null,
                customSuggestRepository,
                null,
                null,
                null,
                null,
                null,
                null);

        final var suggestions = sucheService.getComplexSuggest("München Mar", new SearchAndFilterOptionsDTO(), false)
                .getWordSuggests();

        assertThat(suggestions, is(List.of(
                new SucheWordSuggestDTO("München Marienplatz"),
                new SucheWordSuggestDTO("München Mariahilfplatz"))));
        verify(customSuggestRepository).findSuggestionsStartingWith("Mar", PageRequest.of(0, 3));
    }

    /**
     * Prüft, dass eine reine Whitespace-Query leer an die Repository-Suche übergeben wird und keine
     * Wortvorschläge erzeugt.
     */
    @Test
    public void testGetComplexSuggest_WithBlankQuery() {
        final ZaehlstellenRepository zaehlstellenRepository = mock(ZaehlstellenRepository.class);
        final ZaehlstelleMapper zaehlstelleMapper = mock(ZaehlstelleMapper.class);
        final ZaehlungMapper zaehlungMapper = mock(ZaehlungMapper.class);
        final SearchAndFilterOptionsMapper searchAndFilterOptionsMapper = mock(SearchAndFilterOptionsMapper.class);
        final SecurityContextInformationExtractorService securityContext = mock(SecurityContextInformationExtractorService.class);
        final SearchAndFilterOptionsDTO optionsDto = new SearchAndFilterOptionsDTO();
        optionsDto.setSearchInZaehlstellen(true);
        final SearchAndFilterOptionsZaehlstelle options = new SearchAndFilterOptionsZaehlstelle();

        when(searchAndFilterOptionsMapper.toSearchAndFilterOptionsZaehlstelle(optionsDto)).thenReturn(options);
        when(zaehlstellenRepository.suggestSearchWithMatchingZaehlungen("", options, PageRequest.of(0, 3)))
                .thenReturn(List.of());

        final SucheService sucheService = new SucheService(
                zaehlstellenRepository,
                zaehlstelleMapper,
                null,
                null,
                null,
                zaehlungMapper,
                null,
                searchAndFilterOptionsMapper,
                null,
                securityContext);

        final var result = sucheService.getComplexSuggest("   ", optionsDto, true);

        assertThat(result.getWordSuggests(), is(List.of()));
        verify(zaehlstellenRepository).suggestSearchWithMatchingZaehlungen("", options, PageRequest.of(0, 3));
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
            value = {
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
                    "NULL, false, false",
                    "NULL, true, false"
            }, nullValues = "NULL"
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
