package de.muenchen.dave.relational.repository;

import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ZaehlstellenIndexRepository extends JpaRepository<ZaehlstelleEntity, UUID>, ZaehlstellenIndexRepositoryCustom {

    Optional<ZaehlstelleEntity> findByNummer(String nummer);

    List<ZaehlstelleEntity> findAllByZaehlungenJahr(String jahr);

    Optional<ZaehlstelleEntity> findByZaehlungenId(UUID id);

    List<ZaehlstelleEntity> findAllByNummerStartsWithAndStadtbezirkNummer(String nummer, Integer stadtbezirksnummer);

    List<ZaehlstelleEntity> findAllByZaehlungenStatus(Status status);

    List<ZaehlstelleEntity> findAllByZaehlungenUnreadMessagesMobilitaetsreferatTrue();

    List<ZaehlstelleEntity> findAllByZaehlungenUnreadMessagesDienstleisterTrue();

    @Query(
            value = """
                    SELECT DISTINCT z
                    FROM ZaehlstelleEntity z JOIN z.zaehlungen zaehlung
                    WHERE zaehlung.status IN :status
                    """,
            countQuery = """
                    SELECT COUNT(DISTINCT z.id)
                    FROM ZaehlstelleEntity z JOIN z.zaehlungen zaehlung
                    WHERE zaehlung.status IN :status
                    """
    )
    Page<ZaehlstelleEntity> findAllByStatusIn(@Param("status") List<Status> status, Pageable pageable);

}
