package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsMessstelle;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface MessstellenRepositoryCustom {

    List<MessstelleEntity> suggestSearch(String query, SearchAndFilterOptionsMessstelle searchAndFilterOptions, Pageable pageable);

}
