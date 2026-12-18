package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.InfoMessage;
import de.muenchen.dave.domain.dtos.InfoMessageDTO;
import java.time.LocalDate;
import java.time.ZoneId;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface InfoMessageMapper {

    InfoMessage dto2bean(final InfoMessageDTO dto);

    InfoMessageDTO bean2Dto(final InfoMessage bean);

    @AfterMapping
    default void toInfoMessageDTO(@MappingTarget final InfoMessageDTO dto, final InfoMessage chatMessage) {
        final LocalDate now = LocalDate.now(ZoneId.of("Europe/Berlin"));
        if (chatMessage.getGueltigVon() == null || chatMessage.getGueltigBis() == null) {
            dto.setGueltig(false);
        } else {
            dto.setGueltig((chatMessage.getGueltigVon().isBefore(now) || chatMessage.getGueltigVon().isEqual(now))
                    && (chatMessage.getGueltigBis().isEqual(now) || chatMessage.getGueltigBis().isAfter(now)));
        }
    }
}
