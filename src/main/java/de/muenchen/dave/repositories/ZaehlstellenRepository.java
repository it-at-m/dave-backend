package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ZaehlstellenRepository extends JpaRepository<ZaehlstelleEntity, UUID> {

    Optional<ZaehlstelleEntity> findByNummer(String nummer);

    List<ZaehlstelleEntity> findAllByZaehlungenJahr(String jahr);

    Optional<ZaehlstelleEntity> findByZaehlungenId(UUID id);

    List<ZaehlstelleEntity> findAllByNummerStartsWithAndStadtbezirkNummer(String nummer, Integer stadtbezirksnummer);

    List<ZaehlstelleEntity> findAllByZaehlungenStatus(Status status);

    List<ZaehlstelleEntity> findAllByZaehlungenUnreadMessagesMobilitaetsreferatTrue();

    List<ZaehlstelleEntity> findAllByZaehlungenUnreadMessagesDienstleisterTrue();

    // Native Queries benötigen den Schema-Platzhalter für hibernate.default_schema.
    @Query(
            value = """
                    SELECT z.*
                    FROM {h-schema}zaehlstelle z
                    WHERE z.nummer ILIKE '%' || :query || '%'
                       OR z.stadtbezirk ILIKE '%' || :query || '%'
                       OR array_to_string(z.suchwoerter, ' ') ILIKE '%' || :query || '%'
                       OR array_to_string(z.custom_suchwoerter, ' ') ILIKE '%' || :query || '%'
                       OR EXISTS (
                            SELECT 1
                            FROM {h-schema}zaehlung za
                            WHERE za.zaehlstelle_id = z.id
                              AND (array_to_string(za.suchwoerter, ' ') ILIKE '%' || :query || '%'
                                OR za.kreuzungsname ILIKE '%' || :query || '%'
                                OR za.zaehlsituation ILIKE '%' || :query || '%'
                                OR za.zaehlsituation_erweitert ILIKE '%' || :query || '%')
                       )
                    """,
            countQuery = """
                    SELECT count(*)
                    FROM {h-schema}zaehlstelle z
                    WHERE z.nummer ILIKE '%' || :query || '%'
                       OR z.stadtbezirk ILIKE '%' || :query || '%'
                       OR array_to_string(z.suchwoerter, ' ') ILIKE '%' || :query || '%'
                       OR array_to_string(z.custom_suchwoerter, ' ') ILIKE '%' || :query || '%'
                       OR EXISTS (
                            SELECT 1
                            FROM {h-schema}zaehlung za
                            WHERE za.zaehlstelle_id = z.id
                              AND (array_to_string(za.suchwoerter, ' ') ILIKE '%' || :query || '%'
                                OR za.kreuzungsname ILIKE '%' || :query || '%'
                                OR za.zaehlsituation ILIKE '%' || :query || '%'
                                OR za.zaehlsituation_erweitert ILIKE '%' || :query || '%')
                       )
                    """,
            nativeQuery = true
    )
    Page<ZaehlstelleEntity> suggestSearch(@Param("query") String query, Pageable pageable);

    @Query(
            value = """
                    SELECT z FROM ZaehlstelleEntity z
                    WHERE EXISTS (SELECT za FROM z.zaehlungen za WHERE za.status IN :status)
                    """,
            countQuery = """
                    SELECT count(z) FROM ZaehlstelleEntity z
                    WHERE EXISTS (SELECT za FROM z.zaehlungen za WHERE za.status IN :status)
                    """
    )
    Page<ZaehlstelleEntity> findAllByStatus(@Param("status") List<Status> status, Pageable pageable);

}
