package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsMessstelle;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Order;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.apache.commons.collections.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/**
 * Implementierung der hybriden Suche für Messstellen: PostgreSQL-Volltextsuche ermittelt passende
 * IDs, anschließend wendet die Criteria API die strukturellen Filter und die Seitenauswahl an.
 */
@Repository
public class MessstellenSearchRepositoryImpl implements MessstellenSearchRepository {

    private final EntityManager entityManager;
    private final String schema;

    /**
     * Erstellt das Repository mit dem JPA-EntityManager und dem konfigurierten Datenbankschema.
     *
     * @param entityManager EntityManager für native und Criteria-Abfragen
     * @param schema konfigurierter Schema-Name
     */
    public MessstellenSearchRepositoryImpl(
            final EntityManager entityManager,
            @Value("${db.schema}") final String schema) {
        this.entityManager = entityManager;
        this.schema = "\"" + schema.replace("\"", "\"\"") + "\"";
    }

    /**
     * Sucht Messstellen zunächst per Volltextsuche und filtert anschließend mit der Criteria API.
     * Paging und Sortierung werden auf die gefilterten Messstellen angewendet.
     *
     * @param query Suchausdruck im PostgreSQL-tsquery-Format
     * @param searchAndFilterOptions optionale Filter für Stadtbezirk und Verkehrsart
     * @param pageable Seitengröße, Offset und Sortierung
     * @return passende Messstellen für die angeforderte Seite
     */
    @Override
    @Transactional(readOnly = true)
    public List<MessstelleEntity> suggestSearch(
            final String query,
            final SearchAndFilterOptionsMessstelle searchAndFilterOptions,
            final Pageable pageable) {
        final boolean hasSearchText = StringUtils.isNotEmpty(query);
        final List<UUID> matchingIds = hasSearchText ? this.findIdsMatchingFullText(query) : List.of();
        if (hasSearchText && matchingIds.isEmpty()) {
            return List.of();
        }

        final CriteriaBuilder criteriaBuilder = this.entityManager.getCriteriaBuilder();
        final CriteriaQuery<MessstelleEntity> criteriaQuery = criteriaBuilder.createQuery(MessstelleEntity.class);
        final Root<MessstelleEntity> messstelle = criteriaQuery.from(MessstelleEntity.class);
        final List<Predicate> predicates = createPredicates(messstelle, searchAndFilterOptions, matchingIds, hasSearchText);

        criteriaQuery
                .select(messstelle)
                .where(criteriaBuilder.and(predicates.toArray(Predicate[]::new)));

        // Übernimmt die Sortierung aus dem Pageable in die Criteria-Abfrage; bei fehlender Sortierung
        // bleibt die Datenbankreihenfolge unverändert.
        final List<Order> orders = pageable.getSort().stream()
                .map(sort -> sort.isAscending()
                        ? criteriaBuilder.asc(messstelle.get(sort.getProperty()))
                        : criteriaBuilder.desc(messstelle.get(sort.getProperty())))
                .toList();
        if (!orders.isEmpty()) {
            criteriaQuery.orderBy(orders);
        }

        final TypedQuery<MessstelleEntity> typedQuery = this.entityManager.createQuery(criteriaQuery);
        if (pageable.isPaged()) {
            typedQuery.setFirstResult(Math.toIntExact(pageable.getOffset()));
            typedQuery.setMaxResults(pageable.getPageSize());
        }
        return typedQuery.getResultList();
    }

    /**
     * Ermittelt die IDs der Messstellen, deren Volltextvektor zum Suchausdruck passt.
     * Das Schema wird aus der Anwendungskonfiguration verwendet.
     * Für tssearch ist eine native Query besser geeignet als die Criteria API
     *
     * @param query Suchausdruck im PostgreSQL-tsquery-Format
     * @return IDs der Messstellen mit mindestens einem Volltexttreffer
     */
    private List<UUID> findIdsMatchingFullText(final String query) {
        final String sql = """
                SELECT m.id::uuid
                FROM %s.messstelle m
                --  Leerzeichen durch & ersetzen
                WHERE m.suchwoerter_neu @@ to_tsquery('simple', regexp_replace(:query, '[[:space:]]+', ' & ', 'g'))
                """.formatted(this.schema);
        final List<?> results = this.entityManager.createNativeQuery(sql)
                .setParameter("query", query)
                .getResultList();
        return results.stream()
                .map(id -> id instanceof UUID uuid ? uuid : UUID.fromString(id.toString()))
                .toList();
    }

    /**
     * Erstellt eine Bedingungen-Liste aus Volltexttreffer und gesetzte Messstellenfilter.
     *
     * @param messstelle Wurzel der Criteria-Abfrage
     * @param options Such- und Filteroptionen
     * @param matchingIds IDs der Messstellen mit Volltexttreffern
     * @return Bedingungen für IDs sowie optionale Filter auf Stadtbezirk und Verkehrsart
     */
    private static List<Predicate> createPredicates(
            final Root<MessstelleEntity> messstelle,
            final SearchAndFilterOptionsMessstelle options,
            final List<UUID> matchingIds,
            final boolean hasSearchText) {
        final List<Predicate> predicates = new ArrayList<>();
        if (hasSearchText) {
            predicates.add(messstelle.get("id").in(matchingIds));
        }
        if (CollectionUtils.isNotEmpty(options.getStadtbezirkNummern())) {
            predicates.add(messstelle.get("stadtbezirkNummer").in(options.getStadtbezirkNummern()));
        }
        if (CollectionUtils.isNotEmpty(options.getFahrzeugklassen())) {
            predicates.add(messstelle.get("fahrzeugklasse").in(options.getFahrzeugklassen()));
        }
        return predicates;
    }

}
