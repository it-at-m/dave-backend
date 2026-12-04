package de.muenchen.dave.relational.repository;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface ZaehlstellenIndexRepositoryCustom {

    List<ZaehlstelleEntity> suggestSearch(String query, SearchAndFilterOptionsDTO searchAndFilterOptions, Pageable pageable);

}
