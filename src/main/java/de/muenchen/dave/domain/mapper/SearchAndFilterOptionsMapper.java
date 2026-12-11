package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsDTO;
import de.muenchen.dave.domain.dtos.suche.SearchAndFilterOptionsZaehlstelle;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface SearchAndFilterOptionsMapper {

    SearchAndFilterOptionsZaehlstelle toSearchAndFilterOptionsZaehlstelle(final SearchAndFilterOptionsDTO searchAndFilterOptions);
}
