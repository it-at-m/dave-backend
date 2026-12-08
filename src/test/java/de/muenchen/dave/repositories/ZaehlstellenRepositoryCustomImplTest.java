package de.muenchen.dave.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.enums.Wetter;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.enums.Zaehldauer;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public class ZaehlstellenRepositoryCustomImplTest {

    private static final String SEARCH_QUERY = "hauptstraße ost";

    private final EntityManager entityManager = mock(EntityManager.class);
    private final Query nativeQuery = mock(Query.class);
    private final CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
    private final CriteriaQuery<ZaehlstelleEntity> criteriaQuery = mock(CriteriaQuery.class);
    // Abfragewurzel
    private final Root<ZaehlstelleEntity> root = mock(Root.class);
    // Pfade zu einem Attribut einer Entität
    private final Path<Object> rootPath = mock(Path.class);
    private final Path<Object> idPath = mock(Path.class);
    private final Path<Object> stadtbezirkPath = mock(Path.class);
    private final Path<Object> zaehlungPath = mock(Path.class);
    private final Path<Object> zaehlartPath = mock(Path.class);
    private final Path<Object> zaehldauerPath = mock(Path.class);
    private final Path<Object> tagesTypPath = mock(Path.class);
    private final Path<Object> jahreszeitPath = mock(Path.class);
    private final Path<Object> monatPath = mock(Path.class);
    private final Path<Object> wetterPath = mock(Path.class);
    private final Path<LocalDate> datumPath = mock(Path.class);
    private final Predicate predicate = mock(Predicate.class);
    private final TypedQuery<ZaehlstelleEntity> typedQuery = mock(TypedQuery.class);

    private ZaehlstellenRepositoryCustomImpl repository;

    /** Initialisiert das Repository und das Standardverhalten der gemockten JPA-Komponenten. */
    @BeforeEach
    void setUp() {
        repository = new ZaehlstellenRepositoryCustomImpl(entityManager, "test\"schema");

        when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        when(nativeQuery.setParameter("query", SEARCH_QUERY)).thenReturn(nativeQuery);
        when(nativeQuery.getResultList()).thenReturn(List.of());

        when(entityManager.getCriteriaBuilder()).thenReturn(criteriaBuilder);
        when(criteriaBuilder.createQuery(ZaehlstelleEntity.class)).thenReturn(criteriaQuery);
        when(criteriaQuery.from(ZaehlstelleEntity.class)).thenReturn(root);
        when(root.get(anyString())).thenReturn(rootPath);
        when(root.get("id")).thenReturn(idPath);
        when(root.get("stadtbezirkNummer")).thenReturn(stadtbezirkPath);
        when(rootPath.in(anyCollection())).thenReturn(predicate);
        when(idPath.in(anyCollection())).thenReturn(predicate);
        when(stadtbezirkPath.in(anyCollection())).thenReturn(predicate);
        when(criteriaBuilder.and(any(Predicate[].class))).thenReturn(predicate);
        when(criteriaQuery.select(root)).thenReturn(criteriaQuery);
        when(criteriaQuery.where(predicate)).thenReturn(criteriaQuery);
        when(entityManager.createQuery(criteriaQuery)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());
    }

    /** Prüft, dass bei leeren Volltexttreffern keine Criteria-Abfrage erstellt wird. */
    @Test
    void testSuggestSearch_returnsEmptyListWithoutCriteriaQueryWhenFullTextResultsAreEmpty() {
        final List<ZaehlstelleEntity> results = repository.suggestSearch(
                SEARCH_QUERY, new SearchAndFilterOptionsDTO(), Pageable.unpaged());

        assertThat(results).isEmpty();
        verify(entityManager).createNativeQuery(anyString());
        verify(nativeQuery).setParameter("query", SEARCH_QUERY);
        verify(entityManager, never()).getCriteriaBuilder();
        verify(entityManager, never()).createQuery(criteriaQuery);
    }

    /** Prüft Stadtbezirks- und ID-Filter sowie die Seitennavigation der Suchergebnisse. */
    @Test
    void testSuggestSearch_appliesStadtbezirkFilterAndPagingToMatches() {
        final UUID matchingId = UUID.randomUUID();
        final ZaehlstelleEntity matchingEntity = new ZaehlstelleEntity();
        matchingEntity.setId(UUID.randomUUID());
        when(nativeQuery.getResultList()).thenReturn(List.of(matchingId.toString()));
        when(typedQuery.getResultList()).thenReturn(List.of(matchingEntity));
        final SearchAndFilterOptionsDTO options = new SearchAndFilterOptionsDTO();
        options.setStadtbezirkNummern(List.of(1, 5));
        final Pageable pageable = PageRequest.of(2, 7);

        final List<ZaehlstelleEntity> results = repository.suggestSearch(SEARCH_QUERY, options, pageable);

        // Das Ergebnis wird auf den Volltext-Treffer und die angegebenen Stadtbezirke
        // eingeschränkt.
        assertThat(results).containsExactly(matchingEntity);
        verify(idPath).in(List.of(matchingId));
        verify(stadtbezirkPath).in(List.of(1, 5));
        // Seite 2 mit Seitengröße 7 beginnt bei Offset 14 und liefert höchstens 7 Einträge.
        verify(typedQuery).setFirstResult(14);
        verify(typedQuery).setMaxResults(7);
    }

    /** Prüft, dass alle angegebenen Zählungsfilter über einen Join angewendet werden. */
    @Test
    void testSuggestSearch_appliesAllCountingFiltersAndStadtbezirkJoin() {
        final UUID matchingId = UUID.randomUUID();
        when(nativeQuery.getResultList()).thenReturn(List.of(matchingId));
        final Join<ZaehlstelleEntity, ZaehlungEntity> join = mock(Join.class);
        doReturn(join).when(root).join("zaehlungen", JoinType.INNER);
        when(join.get(anyString())).thenReturn(zaehlungPath);
        when(join.<LocalDate>get("datum")).thenReturn(datumPath);
        when(join.get("zaehlart")).thenReturn(zaehlartPath);
        when(join.get("zaehldauer")).thenReturn(zaehldauerPath);
        when(join.get("tagesTyp")).thenReturn(tagesTypPath);
        when(join.get("jahreszeit")).thenReturn(jahreszeitPath);
        when(join.get("monat")).thenReturn(monatPath);
        when(join.get("wetter")).thenReturn(wetterPath);
        when(zaehlungPath.in(anyCollection())).thenReturn(predicate);
        when(zaehlartPath.in(anyCollection())).thenReturn(predicate);
        when(zaehldauerPath.in(anyCollection())).thenReturn(predicate);
        when(jahreszeitPath.in(anyCollection())).thenReturn(predicate);
        when(monatPath.in(anyCollection())).thenReturn(predicate);
        when(wetterPath.in(anyCollection())).thenReturn(predicate);

        final LocalDate dateFrom = LocalDate.of(2024, 1, 1);
        final LocalDate dateTo = LocalDate.of(2025, 12, 31);
        final SearchAndFilterOptionsDTO options = new SearchAndFilterOptionsDTO();
        options.setKreisverkehr(true);
        options.setSonderzaehlung(true);
        options.setZaehlarten(List.of(Zaehlart.N));
        options.setZaehldauern(List.of(Zaehldauer.DAUER_24_STUNDEN));
        options.setZaehldatumVon(dateFrom);
        options.setZaehldatumBis(dateTo);
        options.setZaehlJahreszeiten(List.of("Sommer"));
        options.setZaehlMonate(List.of("Juni"));
        options.setTagesTyp("Werktag");
        options.setWetter(List.of(Wetter.SUNNY));

        repository.suggestSearch(SEARCH_QUERY, options, Pageable.unpaged());

        // Die Zählungen werden einbezogen.
        verify(root).join("zaehlungen", JoinType.INNER);
        // Mehrere passende Zählungen dürfen keine doppelten Zählstellen erzeugen.
        verify(criteriaQuery).distinct(true);
        // Die Filter Kreisverkehr und Sonderzählung werden geprüft.
        verify(criteriaBuilder, times(2)).isTrue(any(Expression.class));
        // Die Zählart wird mit dem angegebenen Wert gefiltert.
        verify(zaehlartPath).in(List.of(Zaehlart.N));
        // Die Zähldauer wird mit dem angegebenen Wert gefiltert.
        verify(zaehldauerPath).in(List.of(Zaehldauer.DAUER_24_STUNDEN));
        // Die Jahreszeit wird mit dem angegebenen Wert gefiltert.
        verify(jahreszeitPath).in(List.of("Sommer"));
        // Der Monat wird mit dem angegebenen Wert gefiltert.
        verify(monatPath).in(List.of("Juni"));
        // Das Wetter wird mit dem angegebenen Wert gefiltert.
        verify(wetterPath).in(List.of(Wetter.SUNNY));
        // Das Zähldatum wird auf das angegebene Startdatum begrenzt.
        verify(criteriaBuilder).greaterThanOrEqualTo(datumPath, dateFrom);
        // Das Zähldatum wird auf das angegebene Enddatum begrenzt.
        verify(criteriaBuilder).lessThanOrEqualTo(datumPath, dateTo);
        // Der Zählungstyp wird auf den angegebenen Tages-Typ begrenzt.
        verify(criteriaBuilder).equal(tagesTypPath, "Werktag");
        // Kreisverkehr-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("kreisverkehr");
        // Sonderzählungs-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("sonderzaehlung");
        // Zählart-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("zaehlart");
        // Zähldauer-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("zaehldauer");
        // Das Datum wird für Start- und Endgrenze verwendet.
        verify(join, times(2)).<LocalDate>get("datum");
        // Jahreszeiten-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("jahreszeit");
        // Monats-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("monat");
        // Tages-Typ-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("tagesTyp");
        // Wetter-Filter wird an das entsprechende Attribut gebunden.
        verify(join).get("wetter");
        // Bei unpaged-Abfragen wird kein Startoffset gesetzt.
        verify(typedQuery, never()).setFirstResult(any(Integer.class));
        // Bei unpaged-Abfragen wird keine maximale Ergebnisanzahl gesetzt.
        verify(typedQuery, never()).setMaxResults(any(Integer.class));
    }

    /** Prüft, dass bei leeren Zählungsfiltern kein Join auf Zählungen erstellt wird. */
    @Test
    void testSuggestSearch_skipsCountingJoinWhenCountingListsAreNullOrEmpty() {
        final UUID matchingId = UUID.randomUUID();
        when(nativeQuery.getResultList()).thenReturn(List.of(matchingId));
        final SearchAndFilterOptionsDTO nullOptions = new SearchAndFilterOptionsDTO();
        final SearchAndFilterOptionsDTO emptyOptions = new SearchAndFilterOptionsDTO();
        emptyOptions.setZaehlarten(List.of());
        emptyOptions.setZaehldauern(List.of());
        emptyOptions.setZaehlJahreszeiten(List.of());
        emptyOptions.setZaehlMonate(List.of());
        emptyOptions.setWetter(List.of());

        // Bei null-Listen wird kein Join für Zählungsfilter erstellt.
        repository.suggestSearch(SEARCH_QUERY, nullOptions, Pageable.unpaged());
        // Dasselbe gilt, wenn alle Listenfilter explizit leer sind.
        repository.suggestSearch(SEARCH_QUERY, emptyOptions, Pageable.unpaged());

        verify(root, never()).join(anyString(), eq(JoinType.INNER));
        verify(criteriaQuery, never()).distinct(true);
    }
}
