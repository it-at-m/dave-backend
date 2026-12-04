package de.muenchen.dave.relational.repository;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.relational.messtellen.MessstelleEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessstellenIndexRepository extends JpaRepository<MessstelleEntity, UUID> {

    List<MessstelleEntity> findAllBySichtbarDatenportalIsTrue();

    Optional<MessstelleEntity> findByMstId(String mstId);

    default Page<MessstelleEntity> suggestSearch( // TODO
            final String query,
            final SearchAndFilterOptionsDTO searchAndFilterOptions,
            final Pageable pageable) {
        return Page.empty(pageable);
    }

}
