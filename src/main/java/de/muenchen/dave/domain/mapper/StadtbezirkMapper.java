package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.StadtbezirkEntity;
import de.muenchen.dave.domain.dtos.StadtbezirkDto;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface StadtbezirkMapper {

    StadtbezirkDto entity2Dto(StadtbezirkEntity entity);

    List<StadtbezirkDto> entities2Dtos(List<StadtbezirkEntity> entities);

}
