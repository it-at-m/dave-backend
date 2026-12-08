package de.muenchen.dave.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.enums.Verkehrsart;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

class MessstellenRepositoryCustomImplTest {

    private static final String SEARCH_QUERY = "hauptstraße ost";

    private final EntityManager entityManager = mock(EntityManager.class);
    private final Query nativeQuery = mock(Query.class);
    private final CriteriaBuilder criteriaBuilder = mock(CriteriaBuilder.class);
    private final CriteriaQuery<MessstelleEntity> criteriaQuery = mock(CriteriaQuery.class);
    // Abfragewurzel
    private final Root<MessstelleEntity> root = mock(Root.class);
    // Pfade zu einem Attribut einer Entität
    private final Path<Object> idPath = mock(Path.class);
    private final Path<Object> stadtbezirkPath = mock(Path.class);
    private final Path<Object> verkehrsartPath = mock(Path.class);
    private final Path<Object> namePath = mock(Path.class);
    private final Predicate predicate = mock(Predicate.class);
    private final Order order = mock(Order.class);
    private final TypedQuery<MessstelleEntity> typedQuery = mock(TypedQuery.class);

    private MessstellenRepositoryCustomImpl repository;

    /** Initialisiert das Repository und das Standardverhalten der gemockten JPA-Komponenten. */
    @BeforeEach
    void setUp() {
        repository = new MessstellenRepositoryCustomImpl(entityManager, "test\"schema");

        when(entityManager.createNativeQuery(anyString())).thenReturn(nativeQuery);
        when(nativeQuery.setParameter("query", SEARCH_QUERY)).thenReturn(nativeQuery);
        when(nativeQuery.getResultList()).thenReturn(List.of());

        when(entityManager.getCriteriaBuilder()).thenReturn(criteriaBuilder);
        when(criteriaBuilder.createQuery(MessstelleEntity.class)).thenReturn(criteriaQuery);
        when(criteriaQuery.from(MessstelleEntity.class)).thenReturn(root);
        when(root.get("id")).thenReturn(idPath);
        when(root.get("stadtbezirkNummer")).thenReturn(stadtbezirkPath);
        when(root.get("detektierteVerkehrsart")).thenReturn(verkehrsartPath);
        when(root.get("name")).thenReturn(namePath);
        when(idPath.in(anyCollection())).thenReturn(predicate);
        when(stadtbezirkPath.in(anyCollection())).thenReturn(predicate);
        when(verkehrsartPath.in(anyCollection())).thenReturn(predicate);
        when(criteriaBuilder.and(any(Predicate[].class))).thenReturn(predicate);
        when(criteriaQuery.select(root)).thenReturn(criteriaQuery);
        when(criteriaQuery.where(predicate)).thenReturn(criteriaQuery);
        when(criteriaQuery.orderBy(List.of(order))).thenReturn(criteriaQuery);
        when(criteriaBuilder.desc(namePath)).thenReturn(order);
        when(entityManager.createQuery(criteriaQuery)).thenReturn(typedQuery);
        when(typedQuery.getResultList()).thenReturn(List.of());
    }

    /** Prüft, dass bei leeren Volltexttreffern keine Criteria-Abfrage erstellt wird. */
    @Test
    void testSuggestSearch_returnsEmptyListWithoutCriteriaQueryWhenFullTextResultsAreEmpty() {
        final List<MessstelleEntity> results = repository.suggestSearch(
                SEARCH_QUERY, new SearchAndFilterOptionsDTO(), Pageable.unpaged());

        assertThat(results).isEmpty();
        verify(entityManager).createNativeQuery(anyString());
        verify(nativeQuery).setParameter("query", SEARCH_QUERY);
        verify(entityManager, never()).getCriteriaBuilder();
        verify(entityManager, never()).createQuery(criteriaQuery);
    }

    /** Prüft Verkehrsart- und Stadtbezirksfilter sowie Paging. */
    @Test
    void testSuggestSearch_appliesFiltersSortingAndPagingToMatches() {
        final UUID matchingId = UUID.randomUUID();
        final MessstelleEntity matchingEntity = new MessstelleEntity();
        when(nativeQuery.getResultList()).thenReturn(List.of(matchingId.toString()));
        when(typedQuery.getResultList()).thenReturn(List.of(matchingEntity));
        final SearchAndFilterOptionsDTO options = new SearchAndFilterOptionsDTO();
        options.setStadtbezirkNummern(List.of(1, 5));
        options.setMessstelleVerkehrsart(List.of(Verkehrsart.KFZ, Verkehrsart.RAD));
        final Pageable pageable = PageRequest.of(2, 7, Sort.by(Sort.Direction.DESC, "name"));

        final List<MessstelleEntity> results = repository.suggestSearch(SEARCH_QUERY, options, pageable);

        // Das Ergebnis wird auf den Volltext-Treffer und die angegebenen Stadtbezirke
        // eingeschränkt.
        assertThat(results).containsExactly(matchingEntity);
        verify(idPath).in(List.of(matchingId));
        verify(stadtbezirkPath).in(List.of(1, 5));
        verify(verkehrsartPath).in(List.of(Verkehrsart.KFZ, Verkehrsart.RAD));
        // Seite 2 mit Seitengröße 7 beginnt bei Offset 14 und liefert höchstens 7 Einträge.
        verify(typedQuery).setFirstResult(14);
        verify(typedQuery).setMaxResults(7);
    }

    /** Prüft, dass bei nicht gesetzten oder leeren Listenfiltern keine Filterprädikate entstehen. */
    @Test
    void testSuggestSearch_skipsOptionalFiltersWhenListsAreNullOrEmpty() {
        final UUID matchingId = UUID.randomUUID();
        when(nativeQuery.getResultList()).thenReturn(List.of(matchingId));
        final SearchAndFilterOptionsDTO nullOptions = new SearchAndFilterOptionsDTO();
        final SearchAndFilterOptionsDTO emptyOptions = new SearchAndFilterOptionsDTO();
        emptyOptions.setStadtbezirkNummern(List.of());
        emptyOptions.setMessstelleVerkehrsart(List.of());

        // Bei null-Listen wird kein Join für Zählungsfilter erstellt.
        repository.suggestSearch(SEARCH_QUERY, nullOptions, Pageable.unpaged());
        // Dasselbe gilt, wenn alle Listenfilter explizit leer sind.
        repository.suggestSearch(SEARCH_QUERY, emptyOptions, Pageable.unpaged());

        verify(root, never()).get("stadtbezirkNummer");
        verify(root, never()).get("detektierteVerkehrsart");
        // Bei unpaged-Abfragen wird kein Startoffset gesetzt.
        verify(typedQuery, never()).setFirstResult(any(Integer.class));
        // Bei unpaged-Abfragen wird keine maximale Ergebnisanzahl gesetzt.
        verify(typedQuery, never()).setMaxResults(any(Integer.class));
    }
}
