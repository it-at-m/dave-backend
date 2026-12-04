package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessstellenRepository extends JpaRepository<MessstelleEntity, UUID> {

    List<MessstelleEntity> findAllBySichtbarDatenportalIsTrue();

    Optional<MessstelleEntity> findByMstId(String mstId);

    default Page<MessstelleEntity> suggestSearch( // TODO
            final String query,
            final SearchAndFilterOptionsDTO searchAndFilterOptions,
            final Pageable pageable) {
        return Page.empty(pageable);
    }

}
