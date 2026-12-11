package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.suche.SearchAndFilterOptionsZaehlstelle;
import de.muenchen.dave.domain.suche.ZaehlstelleSuggestSearchResult;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface ZaehlstellenRepositoryCustom {

    List<ZaehlstelleEntity> suggestSearch(String query, SearchAndFilterOptionsZaehlstelle searchAndFilterOptions, Pageable pageable);

    List<ZaehlstelleSuggestSearchResult> suggestSearchWithMatchingZaehlungen(
            String query,
            SearchAndFilterOptionsZaehlstelle searchAndFilterOptions,
            Pageable pageable);

}
