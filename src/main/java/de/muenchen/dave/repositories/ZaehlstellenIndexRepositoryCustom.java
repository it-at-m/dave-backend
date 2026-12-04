package de.muenchen.dave.relational.repository;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface ZaehlstellenRepositoryCustom {

    List<ZaehlstelleEntity> suggestSearch(String query, SearchAndFilterOptionsDTO searchAndFilterOptions, Pageable pageable);

}
