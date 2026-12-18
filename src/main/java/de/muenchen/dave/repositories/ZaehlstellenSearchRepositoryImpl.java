package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.suche.SearchAndFilterOptionsZaehlstelle;
import de.muenchen.dave.domain.suche.ZaehlstelleSuggestSearchResult;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Tuple;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementierung der hybriden Suche für Zählstellen: PostgreSQL-Volltextsuche ermittelt passende
 * IDs, anschließend wendet die Criteria API die strukturellen Filter und die Seitenauswahl an.
 */
@Repository
public class ZaehlstellenSearchRepositoryImpl implements ZaehlstellenSearchRepository {

    private final EntityManager entityManager;
    private final String schema;

    /**
     * Erstellt das Repository mit dem JPA-EntityManager und dem konfigurierten Datenbankschema.
     *
     * @param entityManager EntityManager für native und Criteria-Abfragen
     * @param schema konfigurierter Schema-Name
     */
    public ZaehlstellenSearchRepositoryImpl(
            final EntityManager entityManager,
            @Value("${db.schema}") final String schema) {
        this.entityManager = entityManager;
        this.schema = "\"" + schema.replace("\"", "\"\"") + "\"";
    }

    /**
     * Sucht Zählstellen zunächst per Volltextsuche und filtert anschließend mit der Criteria API.
     * Paging und Sortierung werden auf die gefilterten Zählstellen angewendet.
     *
     * @param query Suchausdruck im PostgreSQL-tsquery-Format
     * @param searchAndFilterOptions optionale Filter für Stadtbezirk und Zählungen
     * @param pageable Seitengröße, Offset und Sortierung
     * @return passende Zählstellen für die angeforderte Seite
     */
    @Override
    @Transactional(readOnly = true)
    public List<ZaehlstelleEntity> suggestSearch(
            final String query,
            final SearchAndFilterOptionsZaehlstelle searchAndFilterOptions,
            final Pageable pageable) {
        final boolean hasSearchText = StringUtils.isNotEmpty(query);
        final List<UUID> matchingIds = hasSearchText ? this.findIdsMatchingFullText(query) : List.of();
        if (hasSearchText && matchingIds.isEmpty()) {
            return List.of();
        }

        final CriteriaBuilder criteriaBuilder = this.entityManager.getCriteriaBuilder();
        final CriteriaQuery<ZaehlstelleEntity> criteriaQuery = criteriaBuilder.createQuery(ZaehlstelleEntity.class);
        final Root<ZaehlstelleEntity> zaehlstelle = criteriaQuery.from(ZaehlstelleEntity.class);
        final List<Predicate> predicates = new ArrayList<>();
        if (hasSearchText) {
            predicates.add(zaehlstelle.get("id").in(matchingIds));
        }

        if (searchAndFilterOptions.getStadtbezirkNummern() != null && !searchAndFilterOptions.getStadtbezirkNummern().isEmpty()) {
            predicates.add(zaehlstelle.get("stadtbezirkNummer").in(searchAndFilterOptions.getStadtbezirkNummern()));
        }

        if (hasZaehlungFilters(searchAndFilterOptions)) {
            final Join<ZaehlstelleEntity, ZaehlungEntity> zaehlung = zaehlstelle.join("zaehlungen", JoinType.INNER);
            addZaehlungPredicates(criteriaBuilder, zaehlung, searchAndFilterOptions, predicates);
            criteriaQuery.distinct(true);
        }

        criteriaQuery
                .select(zaehlstelle)
                .where(criteriaBuilder.and(predicates.toArray(Predicate[]::new)));

        // Übernimmt die Sortierung aus dem Pageable in die Criteria-Abfrage; bei fehlender Sortierung
        // bleibt die Datenbankreihenfolge unverändert.
        final List<Order> orders = pageable.getSort().stream()
                .map(sort -> sort.isAscending()
                        ? criteriaBuilder.asc(zaehlstelle.get(sort.getProperty()))
                        : criteriaBuilder.desc(zaehlstelle.get(sort.getProperty())))
                .toList();
        if (!orders.isEmpty()) {
            criteriaQuery.orderBy(orders);
        }

        final TypedQuery<ZaehlstelleEntity> typedQuery = this.entityManager.createQuery(criteriaQuery);
        if (pageable.isPaged()) {
            typedQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
            typedQuery.setMaxResults(pageable.getPageSize());
        }
        return typedQuery.getResultList();
    }

    /**
     * Sucht Zählstellen wie
     * {@link #suggestSearch(String, SearchAndFilterOptionsZaehlstelle, Pageable)}.
     * Gesetzte Zählungsfilter erfordern immer mindestens eine filterpassende Zählung, auch wenn der
     * Volltexttreffer im Vektor der Zählstelle liegt. Zusätzlich werden passende Zählungen ermittelt.
     *
     * @param query Suchausdruck im PostgreSQL-tsquery-Format
     * @param searchAndFilterOptions optionale Filter für Stadtbezirk und Zählungen
     * @param pageable Seitengröße, Offset und Sortierung
     * @return gefundene Zählstellen samt passenden Zählungen
     */
    @Override
    @Transactional(readOnly = true)
    public List<ZaehlstelleSuggestSearchResult> suggestSearchWithMatchingZaehlungen(
            final String query,
            final SearchAndFilterOptionsZaehlstelle searchAndFilterOptions,
            final Pageable pageable) {
        final List<ZaehlstelleEntity> zaehlstellen = this.suggestSearch(query, searchAndFilterOptions, pageable);
        if (zaehlstellen.isEmpty()) {
            return List.of();
        }

        final boolean hasSearchText = query != null && !query.isBlank();
        final List<UUID> matchingZaehlungIds = hasSearchText ? this.findIdsMatchingZaehlungenFullText(query) : List.of();
        if (hasSearchText && matchingZaehlungIds.isEmpty()) {
            return zaehlstellen.stream()
                    .map(zaehlstelle -> new ZaehlstelleSuggestSearchResult(zaehlstelle, List.of()))
                    .toList();
        }

        // Lädt die passenden Zählungen, die
        // 1) zu den bereits paginierten Zählstellen passen,
        // 2) den Volltexttreffer enthalten
        // 3) die Zählungsfilter erfüllen
        final CriteriaBuilder criteriaBuilder = this.entityManager.getCriteriaBuilder();
        final CriteriaQuery<Tuple> criteriaQuery = criteriaBuilder.createTupleQuery();
        final Root<ZaehlstelleEntity> zaehlstelle = criteriaQuery.from(ZaehlstelleEntity.class);
        final Join<ZaehlstelleEntity, ZaehlungEntity> zaehlung = zaehlstelle.join("zaehlungen", JoinType.INNER);
        final List<Predicate> predicates = new ArrayList<>();
        // Treffer muss Teil der in suggestSearch gefundenen Zählstellen sein
        predicates.add(
                zaehlstelle.get("id").in(
                        zaehlstellen.stream().map(ZaehlstelleEntity::getId).toList()));
        if (hasSearchText) {
            // Treffer muss Teil der matchingZaehlungIds sein
            predicates.add(
                    zaehlung.get("id").in(matchingZaehlungIds));
        }
        addZaehlungPredicates(criteriaBuilder, zaehlung, searchAndFilterOptions, predicates);
        criteriaQuery
                .multiselect(zaehlstelle.get("id"), zaehlung)
                .where(criteriaBuilder.and(predicates.toArray(Predicate[]::new)));

        // Gruppiert die passenden Zählungen nach der ID ihrer Zählstelle.
        final Map<UUID, List<ZaehlungEntity>> matchingZaehlungenByZaehlstelle = new HashMap<>();
        this.entityManager.createQuery(
                criteriaQuery).getResultList().forEach(
                        result -> matchingZaehlungenByZaehlstelle
                                .computeIfAbsent(result.get(0, UUID.class), ignored -> new ArrayList<>())
                                .add(result.get(1, ZaehlungEntity.class)));

        return zaehlstellen.stream()
                .map(zaehlstelleEntity -> new ZaehlstelleSuggestSearchResult(
                        zaehlstelleEntity,
                        matchingZaehlungenByZaehlstelle.getOrDefault(zaehlstelleEntity.getId(), List.of())))
                .toList();
    }

    /**
     * Ermittelt die IDs der Zählstellen, deren Volltextvektor oder zugehörige Zählungen zum
     * Suchausdruck passen. Das Schema wird aus der Anwendungskonfiguration verwendet.
     * Für tssearch ist eine native Query besser geeignet als die Criteria API
     *
     * @param query Suchausdruck im PostgreSQL-tsquery-Format
     * @return IDs der Zählstellen mit mindestens einem Volltexttreffer
     */
    private List<UUID> findIdsMatchingFullText(final String query) {
        final String sql = """
                SELECT z.id::uuid
                FROM %s.zaehlstelle z
                --  Leerzeichen durch & ersetzen
                WHERE z.suchwoerter_neu @@ to_tsquery('simple', regexp_replace(:query, '[[:space:]]+', ' & ', 'g'))
                   -- Zugehörige Zählungen mit durchsuchen
                   OR EXISTS (
                       SELECT 1
                       FROM %s.zaehlung za
                       WHERE za.zaehlstelle_id = z.id
                         AND za.suchwoerter_neu @@ to_tsquery('simple', regexp_replace(:query, '[[:space:]]+', ' & ', 'g'))
                   )
                """.formatted(this.schema, this.schema);
        final List<?> results = this.entityManager.createNativeQuery(sql)
                .setParameter("query", query)
                .getResultList();
        return results.stream()
                .map(id -> id instanceof UUID uuid ? uuid : UUID.fromString(id.toString()))
                .toList();
    }

    /**
     * Ermittelt die IDs der Zählungen, deren Volltextvektor zum Suchausdruck passt.
     *
     * @param query Suchausdruck im PostgreSQL-tsquery-Format
     * @return IDs der passenden Zählungen
     */
    private List<UUID> findIdsMatchingZaehlungenFullText(final String query) {
        final String sql = """
                SELECT za.id::uuid
                FROM %s.zaehlung za
                WHERE za.suchwoerter_neu @@ to_tsquery('simple', regexp_replace(:query, '[[:space:]]+', ' & ', 'g'))
                """.formatted(this.schema);
        final List<?> results = this.entityManager.createNativeQuery(sql)
                .setParameter("query", query)
                .getResultList();
        return results.stream()
                .map(id -> id instanceof UUID uuid ? uuid : UUID.fromString(id.toString()))
                .toList();
    }

    /**
     * Prüft, ob mindestens ein Filter auf Eigenschaften einer Zählung gesetzt ist.
     *
     * @param options Such- und Filteroptionen
     * @return {@code true}, wenn mindestens ein Zählungsfilter aktiv ist
     */
    private static boolean hasZaehlungFilters(final SearchAndFilterOptionsZaehlstelle options) {
        return options.isKreisverkehr()
                || options.isSonderzaehlung()
                || CollectionUtils.isNotEmpty(options.getZaehlarten())
                || CollectionUtils.isNotEmpty(options.getZaehldauern())
                || options.getZaehldatumVon() != null
                || options.getZaehldatumBis() != null
                || CollectionUtils.isNotEmpty(options.getZaehlJahreszeiten())
                || CollectionUtils.isNotEmpty(options.getZaehlMonate())
                || options.getTagesTyp() != null
                || CollectionUtils.isNotEmpty(options.getWetter());
    }

    /**
     * Ergänzt die Criteria-Abfrage um alle gesetzten Filter, die sich auf eine Zählung beziehen.
     *
     * @param criteriaBuilder Builder für Criteria-Prädikate
     * @param zaehlung Join von einer Zählstelle zu ihren Zählungen
     * @param options Such- und Filteroptionen
     * @param predicates Liste, in der die erzeugten Bedingungen gesammelt werden
     */
    private static void addZaehlungPredicates(
            final CriteriaBuilder criteriaBuilder,
            final Join<ZaehlstelleEntity, ZaehlungEntity> zaehlung,
            final SearchAndFilterOptionsZaehlstelle options,
            final List<Predicate> predicates) {
        if (options.isKreisverkehr()) {
            predicates.add(criteriaBuilder.isTrue(zaehlung.get("kreisverkehr")));
        }
        if (options.isSonderzaehlung()) {
            predicates.add(criteriaBuilder.isTrue(zaehlung.get("sonderzaehlung")));
        }
        if (CollectionUtils.isNotEmpty(options.getZaehlarten())) {
            predicates.add(zaehlung.get("zaehlart").in(options.getZaehlarten()));
        }
        if (CollectionUtils.isNotEmpty(options.getZaehldauern())) {
            predicates.add(zaehlung.get("zaehldauer").in(options.getZaehldauern()));
        }
        if (options.getZaehldatumVon() != null) {
            predicates.add(criteriaBuilder.greaterThanOrEqualTo(zaehlung.get("datum"), options.getZaehldatumVon()));
        }
        if (options.getZaehldatumBis() != null) {
            predicates.add(criteriaBuilder.lessThanOrEqualTo(zaehlung.get("datum"), options.getZaehldatumBis()));
        }
        if (CollectionUtils.isNotEmpty(options.getZaehlJahreszeiten())) {
            predicates.add(zaehlung.get("jahreszeit").in(options.getZaehlJahreszeiten()));
        }
        if (CollectionUtils.isNotEmpty(options.getZaehlMonate())) {
            predicates.add(zaehlung.get("monat").in(options.getZaehlMonate()));
        }
        if (options.getTagesTyp() != null) {
            predicates.add(criteriaBuilder.equal(zaehlung.get("tagesTyp"), options.getTagesTyp()));
        }
        if (CollectionUtils.isNotEmpty(options.getWetter())) {
            predicates.add(zaehlung.get("wetter").in(options.getWetter()));
        }
    }

}
