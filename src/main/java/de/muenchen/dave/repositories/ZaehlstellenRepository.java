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

public interface ZaehlstellenRepository extends JpaRepository<ZaehlstelleEntity, UUID>, ZaehlstellenSearchRepository {

    Optional<ZaehlstelleEntity> findByNummer(String nummer);

    List<ZaehlstelleEntity> findAllByZaehlungenJahr(String jahr);

    Optional<ZaehlstelleEntity> findByZaehlungenId(UUID id);

    List<ZaehlstelleEntity> findAllByNummerStartsWithAndStadtbezirkNummer(String nummer, Integer stadtbezirksnummer);

    List<ZaehlstelleEntity> findAllByZaehlungenStatus(Status status);

    List<ZaehlstelleEntity> findAllByZaehlungenUnreadMessagesMobilitaetsreferatTrue();

    List<ZaehlstelleEntity> findAllByZaehlungenUnreadMessagesDienstleisterTrue();

    @Query(
            value = """
                    SELECT z.*
                    FROM {h-schema}zaehlstelle z
                    WHERE EXISTS (
                            SELECT 1
                            FROM {h-schema}zaehlung za
                            WHERE za.zaehlstelle_id = z.id
                              AND za.status = ANY (
                                  regexp_split_to_array(replace(:query, 'zaehlungen.status:', ''), '\\s+OR\\s+')
                              )
                       )
                    """,
            countQuery = """
                    SELECT count(*)
                    FROM {h-schema}zaehlstelle z
                    WHERE EXISTS (
                            SELECT 1
                            FROM {h-schema}zaehlung za
                            WHERE za.zaehlstelle_id = z.id
                              AND za.status = ANY (
                                  regexp_split_to_array(replace(:query, 'zaehlungen.status:', ''), '\\s+OR\\s+')
                              )
                       )
                    """,
            nativeQuery = true
    )
    Page<ZaehlstelleEntity> findAllByStatus(@Param("query") String query, Pageable pageable);

}
