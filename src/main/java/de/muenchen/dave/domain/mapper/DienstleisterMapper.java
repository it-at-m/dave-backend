package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.Dienstleister;
import de.muenchen.dave.domain.dtos.DienstleisterDTO;
import java.util.List;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface DienstleisterMapper {

    Dienstleister dto2bean(final DienstleisterDTO dto);

    DienstleisterDTO bean2Dto(final Dienstleister bean);

    List<DienstleisterDTO> beanList2DtoList(final List<Dienstleister> bean);

    @AfterMapping
    default void bean2Dto(@MappingTarget final DienstleisterDTO dto, final Dienstleister bean) {
        dto.setEmailAddressesAsString(String.join(", ", bean.getEmailAddresses()));
    }

}
