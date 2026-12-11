package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.suche.SearchAndFilterOptionsMessstelle;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface MessstellenRepositoryCustom {

    List<MessstelleEntity> suggestSearch(String query, SearchAndFilterOptionsMessstelle searchAndFilterOptions, Pageable pageable);

}
