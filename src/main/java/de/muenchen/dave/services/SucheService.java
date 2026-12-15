package de.muenchen.dave.services;

import de.muenchen.dave.configuration.CachingConfiguration;
import de.muenchen.dave.domain.dtos.ErhebungsstelleKarteDTO;
import de.muenchen.dave.domain.dtos.ZaehlartenKarteDTO;
import de.muenchen.dave.domain.dtos.ZaehlstelleKarteDTO;
import de.muenchen.dave.domain.dtos.messstelle.MessstelleKarteDTO;
import de.muenchen.dave.domain.dtos.suche.*;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.mapper.SearchAndFilterOptionsMapper;
import de.muenchen.dave.domain.mapper.StadtbezirkMapper;
import de.muenchen.dave.domain.mapper.SucheMapper;
import de.muenchen.dave.domain.mapper.ZaehlstelleMapper;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.domain.mapper.detektor.MessstelleMapper;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsMessstelle;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsZaehlstelle;
import de.muenchen.dave.domain.suche.ZaehlstelleSuggestSearchResult;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.CustomSuggestRepository;
import de.muenchen.dave.repositories.MessstellenRepository;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.ListUtils;
import org.apache.commons.lang3.ArrayUtils;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
@Slf4j
public class SucheService {

    private final ZaehlstellenRepository zaehlstellenRepository;

    private final ZaehlstelleMapper zaehlstelleMapper;

    private final MessstellenRepository messstellenRepository;

    private final CustomSuggestRepository customSuggestRepository;

    private final MessstelleMapper messstelleMapper;

    private final ZaehlungMapper zaehlungMapper;

    private final SucheMapper sucheMapper;

    private final SearchAndFilterOptionsMapper searchAndFilterOptionsMapper;

    private final StadtbezirkMapper stadtbezirkMapper;

    private final SecurityContextInformationExtractorService securityContextInformationExtractorService;

    /**
     * Bündelt die Kürzel bekannter Zählarten der Zählungen nach deren Koordinaten für die
     * Kartendarstellung.
     * Zählungen mit unbekannter Zählart werden ignoriert.
     *
     * @param zaehlungen zu verarbeitende Zählungen
     * @return Zählarten, gruppiert nach Koordinaten
     */
    public static Set<ZaehlartenKarteDTO> mapZaehlungenToZaehlartenKarte(final List<ZaehlungEntity> zaehlungen) {
        final Set<ZaehlartenKarteDTO> zaehlartenKarteSet = new HashSet<>();
        CollectionUtils.emptyIfNull(zaehlungen).forEach(zaehlung -> {
            log.debug("ZaehlungEntity: {}", zaehlung.toString());
            final var zaehlartenKarte = new ZaehlartenKarteDTO();
            zaehlartenKarte.setLatitude(zaehlung.getLatitude());
            zaehlartenKarte.setLongitude(zaehlung.getLongitude());
            final Optional<ZaehlartenKarteDTO> optZaehlartenKarte = zaehlartenKarteSet.stream()
                    .filter(zaehlartenKarteDTO -> zaehlartenKarteDTO.equals(zaehlartenKarte))
                    .findFirst();
            final var kuerzelZaehlart = Zaehlart.getKuerzelForZaehlartOrNullIfZaehlartNotExisting(String.valueOf(zaehlung.getZaehlart()));
            if (!Objects.isNull(kuerzelZaehlart)) {
                if (optZaehlartenKarte.isPresent()) {
                    optZaehlartenKarte.get().getZaehlarten().add(kuerzelZaehlart);
                } else {
                    final var zaehlarten = new TreeSet<String>();
                    zaehlarten.add(kuerzelZaehlart);
                    zaehlartenKarte.setZaehlarten(zaehlarten);
                    zaehlartenKarteSet.add(zaehlartenKarte);
                }
            }
        });
        return zaehlartenKarteSet;
    }

    /**
     * Ermittelt Suchvorschläge für das Datenportal und entfernt alle explizit als nicht sichtbar
     * markierten Zählstellen-, Zählungs- und Messstellenvorschläge.
     *
     * @param query Suchquery
     * @param searchAndFilterOptions Filteroptionen
     * @return sichtbare Suchvorschläge
     */
    public SucheComplexSuggestsDTO getComplexSuggestSichtbarDatenportal(
            final String query,
            final SearchAndFilterOptionsDTO searchAndFilterOptions) {
        final var sucheComplexSuggests = this.getComplexSuggest(query, searchAndFilterOptions, false);
        final var zaehlstellenSuggests = ListUtils.emptyIfNull(sucheComplexSuggests.getZaehlstellenSuggests())
                .stream()
                .filter(sucheZaehlstelleSuggest -> ObjectUtils.isEmpty(sucheZaehlstelleSuggest.getSichtbarDatenportal())
                        || sucheZaehlstelleSuggest.getSichtbarDatenportal())
                .collect(Collectors.toList());
        sucheComplexSuggests.setZaehlstellenSuggests(zaehlstellenSuggests);
        final var zaehlungenSuggests = ListUtils.emptyIfNull(sucheComplexSuggests.getZaehlungenSuggests())
                .stream()
                .filter(sucheZaehlungSuggest -> ObjectUtils.isEmpty(sucheZaehlungSuggest.getSichtbarDatenportal())
                        || sucheZaehlungSuggest.getSichtbarDatenportal())
                .collect(Collectors.toList());
        sucheComplexSuggests.setZaehlungenSuggests(zaehlungenSuggests);
        final var messstellenSuggests = ListUtils.emptyIfNull(sucheComplexSuggests.getMessstellenSuggests())
                .stream()
                .filter(sucheMessstelleSuggest -> ObjectUtils.isEmpty(sucheMessstelleSuggest.getSichtbarDatenportal())
                        || sucheMessstelleSuggest.getSichtbarDatenportal())
                .collect(Collectors.toList());
        sucheComplexSuggests.setMessstellenSuggests(messstellenSuggests);
        return sucheComplexSuggests;
    }

    /**
     * Erstellt eine Vorschlagsliste für die "search as you type" Suche. Diese besteht aus
     * Suchvorschlägen, Vorschläge für eine bestimmte Suchstelle und
     * Vorschläge für eine bestimmte Zählung.
     *
     * @param query Suchquery
     * @param searchAndFilterOptionsDto Filteroptionen
     * @param isForAdminportal Ist true, wenn die Anfrage für das Adminportal ausgeführt wird, sonst
     *            false
     * @return DTO mit alle Suchvorschlaegen
     */
    public SucheComplexSuggestsDTO getComplexSuggest(
            final String query,
            final SearchAndFilterOptionsDTO searchAndFilterOptionsDto,
            final boolean isForAdminportal) {
        final String formattedQuery = StringUtils.isBlank(query) ? StringUtils.EMPTY : this.createQueryString(query);
        log.debug("query '{}'", formattedQuery);

        // query besteht aus nicht gültigen Zeichen
        final SucheComplexSuggestsDTO dto = new SucheComplexSuggestsDTO();
        if (StringUtils.isNotBlank(query) && formattedQuery.isBlank()) {
            return dto;
        }

        if (searchAndFilterOptionsDto.isSearchInZaehlstellen()) {
            // Zählstellen
            final var searchAndFilterOptions = this.searchAndFilterOptionsMapper
                    .toSearchAndFilterOptionsZaehlstelle(searchAndFilterOptionsDto);
            final List<ZaehlstelleSuggestSearchResult> zaehlstellenSuchtreffer = this.zaehlstellenRepository
                    .suggestSearchWithMatchingZaehlungen(formattedQuery, searchAndFilterOptions, PageRequest.of(0, 3));
            final List<ZaehlstelleEntity> zaehlstellen = zaehlstellenSuchtreffer.stream()
                    .map(ZaehlstelleSuggestSearchResult::getZaehlstelle)
                    .toList();

            final List<SucheZaehlstelleSuggestDTO> sucheZaehlstelleSuggestDTOS = this
                    .filterZaehlungenForEachZaehlstelle(zaehlstellen, isForAdminportal)
                    .stream()
                    .map(this.zaehlstelleMapper::bean2SucheZaehlstelleSuggestDto)
                    .collect(Collectors.toList());

            dto.setZaehlstellenSuggests(sucheZaehlstelleSuggestDTOS);

            // Zählungen
            final List<ZaehlungEntity> zaehlungen = new ArrayList<>();
            final Map<UUID, ZaehlstelleEntity> zaehlstelleByZaehlungId = new HashMap<>();
            // Ausfiltern der nicht sichtbaren und nicht erlaubten Zählungen:
            zaehlstellenSuchtreffer.forEach(suchtreffer -> {
                final ZaehlstelleEntity zaehlstelle = suchtreffer.getZaehlstelle();
                final Set<UUID> erlaubteZaehlungIds = CollectionUtils.emptyIfNull(zaehlstelle.getZaehlungen())
                        .stream()
                        .map(ZaehlungEntity::getId)
                        .collect(Collectors.toSet());
                suchtreffer.getMatchingZaehlungen().stream()
                        .filter(zaehlung -> erlaubteZaehlungIds.contains(zaehlung.getId()))
                        .findAny()
                        .ifPresent(zaehlung -> {
                            zaehlungen.add(zaehlung);
                            zaehlstelleByZaehlungId.put(zaehlung.getId(), zaehlstelle);
                        });
            });
            final List<SucheZaehlungSuggestDTO> sucheZaehlungSuggestDtos = zaehlungen.stream()
                    .map(this.zaehlungMapper::bean2SucheZaehlungSuggestDto)
                    .collect(Collectors.toList());

            // Zählungs-Suggests um deren Zählstellen-Infos anreichern
            sucheZaehlungSuggestDtos.forEach(zaehlung -> {
                final ZaehlstelleEntity zaehlstelle = zaehlstelleByZaehlungId.get(UUID.fromString(zaehlung.getId()));
                if (zaehlstelle != null) {
                    zaehlung.setZaehlstelleId(String.valueOf(zaehlstelle.getId()));
                    zaehlung.setSichtbarDatenportal(zaehlstelle.getSichtbarDatenportal());
                }
            });

            dto.setZaehlungenSuggests(sucheZaehlungSuggestDtos);
        }

        // Wörter
        dto.setWordSuggests(this.getWordSuggestions(query));

        if (searchAndFilterOptionsDto.isSearchInMessstellen()) {
            // Messstellen
            final var searchAndFilterOptions = new SearchAndFilterOptionsMessstelle(searchAndFilterOptionsDto.getStadtbezirkNummern(),
                    searchAndFilterOptionsDto.getFahrzeugklassen());
            dto.setMessstellenSuggests(getMessstellenSuggest(formattedQuery, searchAndFilterOptions));
        }

        return dto;
    }

    /**
     * Sucht Erhebungsstellen für das Datenportal.
     * <p>
     * Fachadmins erhalten auch Erhebungsstellen, deren Attribut {@code sichtbarDatenportal} auf
     * {@code false} gesetzt ist. Für alle anderen Benutzer werden diese aus dem Ergebnis entfernt.
     *
     * @param query Suchquery
     * @param searchAndFilterOptions Filteroptionen
     * @return passende Zaehl-/Messstellen
     */
    @Cacheable(
            value = CachingConfiguration.SUCHE_ERHEBUNGSSTELLE_DATENPORTAL, key = "{" +
                    "#p0, " +
                    "#p1, " +
                    "@securityContextInformationExtractorService.isFachadmin(), " +
                    "@securityContextInformationExtractorService.isAnwender()}"
    )
    public Set<ErhebungsstelleKarteDTO> sucheErhebungsstellenForKarteDatenportal(
            final String query,
            final SearchAndFilterOptionsDTO searchAndFilterOptions) {
        log.debug("Zugriff auf den Service #sucheErhebungsstelleSichtbarDatenportal");
        final Set<ErhebungsstelleKarteDTO> searchResult = sucheErhebungsstellenForKarte(query, searchAndFilterOptions, false);
        final boolean isRoleAdmin = securityContextInformationExtractorService.isFachadmin();
        if (isRoleAdmin) {
            return searchResult;
        } else {
            return searchResult
                    .stream()
                    .filter(erhebungsstelleKarteDTO -> BooleanUtils.isNotFalse(erhebungsstelleKarteDTO.getSichtbarDatenportal()))
                    .collect(Collectors.toSet());
        }
    }

    /**
     * Sucht Zähl- und Messstellen für die Karte gemäß den Such- und Filteroptionen.
     * Fachadmins im Adminportal erhalten Zählstellen und ihre Zählungen ungefiltert. Andernfalls
     * werden die Zählungen abhängig von der Benutzerrolle gefiltert und Zählstellen ohne Zählungen
     * entfernt. Messstellen werden nach der ausgewählten Verkehrsart gefiltert.
     *
     * @param query Suchanfrage; bei einer leeren Suchanfrage werden alle Erhebungsstellen
     *            berücksichtigt
     * @param searchAndFilterOptionsDto Auswahl der zu durchsuchenden Erhebungsstellenarten und
     *            Verkehrsarten der Messstellen
     * @param isForAdminportal {@code true}, wenn die Anfrage für das Adminportal ausgeführt wird,
     *            sonst {@code false}
     * @return Karten-DTOs der passenden Zähl- und Messstellen
     */
    @Cacheable(
            value = CachingConfiguration.SUCHE_ERHEBUNGSSTELLE, key = "{" +
                    "#p0, " +
                    "#p1, " +
                    "#p2, " +
                    "@securityContextInformationExtractorService.isFachadmin(), " +
                    "@securityContextInformationExtractorService.isAnwender()}"
    )
    public Set<ErhebungsstelleKarteDTO> sucheErhebungsstellenForKarte(
            final String query,
            final SearchAndFilterOptionsDTO searchAndFilterOptionsDto,
            final boolean isForAdminportal) {
        log.debug("Zugriff auf den Service #sucheErhebungsstelle");
        final Set<ErhebungsstelleKarteDTO> searchResult = new HashSet<>();
        // query besteht aus nicht gültigen Zeichen
        if (StringUtils.isNotBlank(query) && this.createQueryString(query).isBlank()) {
            return searchResult;
        }
        if (searchAndFilterOptionsDto.isSearchInMessstellen()) {
            final var searchAndFilterOptions = new SearchAndFilterOptionsMessstelle(searchAndFilterOptionsDto.getStadtbezirkNummern(),
                    searchAndFilterOptionsDto.getFahrzeugklassen());
            final Set<MessstelleKarteDTO> messstellen = sucheMessstellenForKarte(query, searchAndFilterOptions);
            searchResult.addAll(messstellen);
        }
        if (searchAndFilterOptionsDto.isSearchInZaehlstellen()) {
            final var searchAndFilterOptions = this.searchAndFilterOptionsMapper
                    .toSearchAndFilterOptionsZaehlstelle(searchAndFilterOptionsDto);
            final Set<ZaehlstelleKarteDTO> zaehlstellen = sucheZaehlstellenForKarte(query, searchAndFilterOptions, isForAdminportal);
            searchResult.addAll(zaehlstellen);
        }
        return searchResult;
    }

    /**
     * Sucht Zählstellen für die Karte per Volltext und filtert ihre Zählungen
     * abhängig von Portal und Benutzerrolle.
     *
     * @param query Suchanfrage; bei leerer Anfrage werden alle Zählstellen berücksichtigt
     * @param isForAdminportal ob die Anfrage vom Adminportal stammt
     * @return Karten-DTOs der passenden Zählstellen
     */
    private Set<ZaehlstelleKarteDTO> sucheZaehlstellenForKarte(final String query, final SearchAndFilterOptionsZaehlstelle searchAndFilterOptions,
            final boolean isForAdminportal) {
        final Pageable pageable = StringUtils.isBlank(query) ? Pageable.unpaged() : PageRequest.of(0, 10000);
        final String q = StringUtils.isBlank(query) ? StringUtils.EMPTY : this.createQueryString(query);
        final List<ZaehlstelleEntity> zaehlstellen = this.zaehlstellenRepository.suggestSearch(q, searchAndFilterOptions, pageable);
        return this.filterZaehlstellenKarte(zaehlstellen, isForAdminportal);
    }

    /**
     * Ermittelt bis zu drei Messstellenvorschläge, filtert sie nach Verkehrsart und wandelt sie in
     * Suggest-DTOs um.
     *
     * @param query Suchanfrage
     * @param searchAndFilterOptions Filteroptionen für die Verkehrsart
     * @return passende Messstellenvorschläge
     */
    private List<SucheMessstelleSuggestDTO> getMessstellenSuggest(final String query, final SearchAndFilterOptionsMessstelle searchAndFilterOptions) {
        final List<MessstelleEntity> messstellen = this.messstellenRepository.suggestSearch(query, searchAndFilterOptions, PageRequest.of(0, 3));
        final List<SucheMessstelleSuggestDTO> sucheMessstelleSuggestDTOS = messstellen.stream()
                .map(this.messstelleMapper::bean2SucheMessstelleSuggestDto)
                .collect(Collectors.toList());
        log.debug("Found {} messstelle(n)", sucheMessstelleSuggestDTOS.size());
        return sucheMessstelleSuggestDTOS;
    }

    /**
     * Sucht Messstellen für die Karte, filtert sie nach Verkehrsart und wandelt sie in Karten-DTOs um.
     *
     * @param query Suchanfrage; bei leerer Anfrage werden alle Messstellen berücksichtigt
     * @param searchAndFilterOptions Filteroptionen für die Verkehrsart
     * @return Karten-DTOs der passenden Messstellen
     */
    private Set<MessstelleKarteDTO> sucheMessstellenForKarte(final String query, final SearchAndFilterOptionsMessstelle searchAndFilterOptions) {
        final Pageable pageable = StringUtils.isBlank(query) ? Pageable.unpaged() : PageRequest.of(0, 10000);
        final String q = StringUtils.isBlank(query) ? StringUtils.EMPTY : this.createQueryString(query);
        log.debug("query '{}'", q);
        final List<MessstelleEntity> messstellen = this.messstellenRepository.suggestSearch(q, searchAndFilterOptions, pageable);
        return sucheMapper.messstelleToMessstelleKarteDTO(messstellen, stadtbezirkMapper);
    }

    /**
     * Filtert Zählungen abhängig von Portal und Benutzerrolle und entfernt Zählstellen ohne Zählungen.
     * Fachadmins im Adminportal erhalten alle Zählungen.
     * Andernfalls sind nur Zählungen im Status ACTIVE sichtbar;
     * Fachadmins sehen Zählungen im Status ACCOMPLISHED und Anwender keine Sonderzählungen.
     *
     * @param zaehlstellen zu filternde Zählstellen
     * @param isForAdminportal ob die Anfrage vom Adminportal stammt
     * @return Zählstellen mit erlaubten Zählungen
     */
    private List<ZaehlstelleEntity> filterZaehlungenForEachZaehlstelle(final List<ZaehlstelleEntity> zaehlstellen, final boolean isForAdminportal) {

        final boolean isRoleAdmin = securityContextInformationExtractorService.isFachadmin();

        // Für das Adminportal wird nichts gefiltert => Fachadmin ist angemeldet
        if (isForAdminportal && isRoleAdmin) {
            return zaehlstellen;
        }

        final boolean isRoleAnwender = securityContextInformationExtractorService.isAnwender();

        // Nur die sichtbaren Zaehlstellen durchsuchen
        zaehlstellen.stream()
                .filter(ZaehlstelleEntity::getSichtbarDatenportal)
                .forEach(zaehlstelle -> zaehlstelle.setZaehlungen(
                        zaehlstelle.getZaehlungen().stream()
                                // Zählungen im Status ACTIVE dürfen alle sehen.
                                // Fachadmins dürfen zusätzlich Zählungen im Status ACCOMPLISHED sehen.
                                .filter(zaehlung -> isZaehlungsstatusErlaubt(zaehlung, isRoleAdmin))
                                // Alle Zaehlungen ausfiltern, die Sonderzaehlungen sind, wenn es sich um einen Anwender handelt
                                .filter(zaehlung -> isSonderzaehlungErlaubt(zaehlung, isRoleAnwender))
                                .collect(Collectors.toList())));
        // Alle Zählstelle ausfiltern, die keine Zaehlungen mehr enthalten
        return zaehlstellen.stream()
                .filter(zaehlstelle -> CollectionUtils.isNotEmpty(zaehlstelle.getZaehlungen()))
                .collect(Collectors.toList());
    }

    /**
     * Filtert Zählstellen und ihre Zählungen abhängig von Portal und Benutzerrolle
     * und ergänzt die Karten-DTOs um Tooltip, letzte Zählung und Zählarten.
     *
     * @param zaehlstellen zu filternde Zählstellen
     * @param isForAdminportal ob die Anfrage vom Adminportal stammt
     * @return Karten-DTOs der erlaubten Zählstellen
     */
    private Set<ZaehlstelleKarteDTO> filterZaehlstellenKarte(final List<ZaehlstelleEntity> zaehlstellen, final boolean isForAdminportal) {
        final Set<ZaehlstelleKarteDTO> zaehlstelleKarteDTOSet = new HashSet<>();

        for (final ZaehlstelleEntity zaehlstelle : this.filterZaehlungenForEachZaehlstelle(zaehlstellen, isForAdminportal)) {
            final boolean isRoleAdmin = securityContextInformationExtractorService.isFachadmin();
            final ZaehlungEntity letzeZaehlung = getNeuesteErlaubteZaehlung(zaehlstelle.getZaehlungen(), isRoleAdmin);

            String kreuzungsname = StringUtils.EMPTY;
            String monatJahrLetzteZaehlung = StringUtils.EMPTY;
            UUID letzteZaehlungId = new UUID(0L, 0L);
            if (!Objects.isNull(letzeZaehlung)) {
                kreuzungsname = letzeZaehlung.getKreuzungsname();
                monatJahrLetzteZaehlung = letzeZaehlung.getMonat() + StringUtils.SPACE + letzeZaehlung.getJahr();
                letzteZaehlungId = letzeZaehlung.getId();
            }

            final String stadtbezirk = zaehlstelle.getStadtbezirk();
            final Integer stadtbezirksnummer = zaehlstelle.getStadtbezirkNummer();
            final String nummer = zaehlstelle.getNummer();
            final Integer anzahlZaehlungen = CollectionUtils.emptyIfNull(zaehlstelle.getZaehlungen()).size();

            final ZaehlstelleKarteDTO zaehlstelleKarteDTO = sucheMapper.zaehlstelleToZaehlstelleKarteDTO(zaehlstelle);
            zaehlstelleKarteDTO.setLetzteZaehlungId(letzteZaehlungId);

            zaehlstelleKarteDTO.setTooltip(
                    sucheMapper.createZaehlstelleTooltip(
                            stadtbezirk,
                            stadtbezirksnummer,
                            nummer,
                            anzahlZaehlungen,
                            monatJahrLetzteZaehlung,
                            kreuzungsname));

            zaehlstelleKarteDTO.setZaehlartenKarte(
                    mapZaehlungenToZaehlartenKarte(zaehlstelle.getZaehlungen()));

            zaehlstelleKarteDTOSet.add(zaehlstelleKarteDTO);
        }

        return zaehlstelleKarteDTOSet;
    }

    /**
     * Holt die Suggestions passend zur Query.
     *
     * @param q text
     * @return Liste an Vorschlaegen
     */
    private List<SucheWordSuggestDTO> getWordSuggestions(final String q) {
        if (StringUtils.isBlank(q)) {
            return List.of();
        }

        final String[] splittedWords = q.split(StringUtils.SPACE);
        final String query = splittedWords[splittedWords.length - 1];
        final String[] wordsForPrefix = ArrayUtils.subarray(splittedWords, 0, splittedWords.length - 1);
        final String prefix = String.join(StringUtils.SPACE, wordsForPrefix)
                .concat(StringUtils.SPACE);

        final String escapedQuery = query
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");

        return this.customSuggestRepository.findSuggestionsStartingWith(escapedQuery, PageRequest.of(0, 3))
                .stream()
                .filter(StringUtils::isNotEmpty)
                .map(suggestedText -> prefix + suggestedText)
                .map(SucheWordSuggestDTO::new)
                .toList();

    }

    /**
     * Erstellt den Query String mit suffix Wildcards. Dadurch muss der Anwender sich gar keine Gedanken
     * machen, ob er jetzt eine Wildcard benötigt, oder nicht. Alle Zeichen außer Unicode-Buchstaben
     * und Ziffern werden als Trenner behandelt. Damit werden insbesondere die PostgreSQL-tsquery-
     * Operatoren {@code &}, {@code |}, {@code !}, {@code <->} und {@code <N>} sowie Gruppierungen mit
     * Klammern und die Operatorzeichen {@code :} und {@code *} nicht als Syntax übernommen.
     *
     * @param query Suchquery
     * @return bereinigte Suchquery mit Präfix-Wildcards; leer, wenn die Eingabe keine Buchstaben oder
     *         Ziffern enthält
     */
    public String createQueryString(final String query) {
        // Nur Buchstaben und Ziffern in die tsquery übernehmen;
        // Operatorzeichen werden zu Trennern.
        final String sanitizedQuery = query.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        if (sanitizedQuery.isEmpty()) {
            return StringUtils.EMPTY;
        }

        final var wildcard = ":* "; // PostgreSQL-Präfixsyntax
        final String[] words = sanitizedQuery.split("\\s+");
        return String.join(wildcard, words)
                .concat(wildcard)
                .trim();
    }

    /**
     * Ermittelt die nach Datum neueste Zählung mit einem für die Benutzerrolle erlaubten Status.
     *
     * @param zaehlungen zu prüfende Zählungen; darf {@code null} sein
     * @param isRoleAdmin ob der Benutzer Fachadmin ist
     * @return neueste erlaubte Zählung oder {@code null}, wenn keine vorhanden ist
     */
    public static ZaehlungEntity getNeuesteErlaubteZaehlung(final List<ZaehlungEntity> zaehlungen, final boolean isRoleAdmin) {
        return CollectionUtils.emptyIfNull(zaehlungen)
                .stream()
                .filter(zaehlung -> isZaehlungsstatusErlaubt(zaehlung, isRoleAdmin))
                .max(Comparator.comparing(ZaehlungEntity::getDatum))
                .orElse(null);
    }

    /**
     * Erlaubt {@code ACTIVE} für alle Benutzer und zusätzlich {@code ACCOMPLISHED} für Fachadmins.
     *
     * @param zaehlung zu prüfende Zählung
     * @param isRoleAdmin ob der Benutzer Fachadmin ist
     * @return {@code true}, wenn der Status für die Benutzerrolle erlaubt ist
     */
    public static boolean isZaehlungsstatusErlaubt(final ZaehlungEntity zaehlung, final boolean isRoleAdmin) {
        final var zaehlungStatus = zaehlung.getStatus();
        return Status.ACTIVE.equals(zaehlungStatus)
                || (isRoleAdmin && Status.ACCOMPLISHED.equals(zaehlungStatus));
    }

    /**
     * Benutzer mit der Rolle Anwender dürfen keine Sonderzählungen sehen, alle anderen schon.
     * Ein {@code null}-Kennzeichen gilt als keine Sonderzählung.
     *
     * @param zaehlung zu prüfende Zählung
     * @param isRoleAnwender ob der Benutzer Anwender ist
     * @return {@code true}, wenn die Zählung hinsichtlich Sonderzählungen erlaubt ist
     */
    public static boolean isSonderzaehlungErlaubt(final ZaehlungEntity zaehlung, final boolean isRoleAnwender) {
        return !(isRoleAnwender && BooleanUtils.isTrue(zaehlung.getSonderzaehlung()));
    }

}
