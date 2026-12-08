package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessstellenRepository extends JpaRepository<MessstelleEntity, UUID>, MessstellenRepositoryCustom {

    List<MessstelleEntity> findAllBySichtbarDatenportalIsTrue();

    Optional<MessstelleEntity> findByMstId(String mstId);

}
