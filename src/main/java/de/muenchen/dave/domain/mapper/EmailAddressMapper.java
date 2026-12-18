package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.EmailAddress;
import de.muenchen.dave.domain.dtos.EmailAddressDTO;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface EmailAddressMapper {

    EmailAddress dto2bean(final EmailAddressDTO dto);

    List<EmailAddress> dto2bean(final List<EmailAddressDTO> dto);

    EmailAddressDTO bean2Dto(final EmailAddress bean);

    List<EmailAddressDTO> bean2Dto(final List<EmailAddress> bean);
}
