package de.muenchen.dave.domain.mapper.detektor;

import de.muenchen.dave.domain.dtos.messstelle.EditMessfaehigkeitDTO;
import de.muenchen.dave.domain.dtos.messstelle.EditMessquerschnittDTO;
import de.muenchen.dave.domain.dtos.messstelle.EditMessstelleDTO;
import de.muenchen.dave.domain.dtos.messstelle.MessstelleOverviewDTO;
import de.muenchen.dave.domain.dtos.messstelle.ReadMessfaehigkeitDTO;
import de.muenchen.dave.domain.dtos.messstelle.ReadMessquerschnittDTO;
import de.muenchen.dave.domain.dtos.messstelle.ReadMessstelleInfoDTO;
import de.muenchen.dave.domain.dtos.messstelle.auswertung.MessquerschnittAuswertungDTO;
import de.muenchen.dave.domain.dtos.messstelle.auswertung.MessstelleAuswertungDTO;
import de.muenchen.dave.domain.dtos.suche.SucheMessstelleSuggestDTO;
import de.muenchen.dave.domain.enums.MessstelleStatus;
import de.muenchen.dave.domain.messtellen.MessfaehigkeitEntity;
import de.muenchen.dave.domain.messtellen.MessquerschnittEntity;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.services.StadtbezirkService;
import de.muenchen.dave.util.DaveConstants;
import de.muenchen.dave.util.SuchwortUtil;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.AfterMapping;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface MessstelleMapper {

    DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DaveConstants.DATE_FORMAT);

    ReadMessstelleInfoDTO bean2readDto(final MessstelleEntity bean);

    @AfterMapping
    default void bean2readDtoAfterMapping(@MappingTarget final ReadMessstelleInfoDTO dto, final MessstelleEntity bean) {
        dto.setLatitude(bean.getLatitude());
        dto.setLongitude(bean.getLongitude());
        dto.setStadtbezirkNummer(bean.getStadtbezirkNummer());
    }

    EditMessstelleDTO bean2editDto(final MessstelleEntity bean);

    @AfterMapping
    default void bean2editDtoAfterMapping(@MappingTarget final EditMessstelleDTO dto, final MessstelleEntity bean) {
        dto.setLatitude(bean.getLatitude());
        dto.setLongitude(bean.getLongitude());
        dto.setStadtbezirkNummer(bean.getStadtbezirkNummer());
    }

    @Mapping(target = "id", ignore = true)
    @Mapping(target = "mstId", ignore = true)
    @Mapping(target = "name", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "realisierungsdatum", ignore = true)
    @Mapping(target = "abbaudatum", ignore = true)
    @Mapping(target = "stadtbezirkNummer", ignore = true)
    @Mapping(target = "bemerkung", ignore = true)
    @Mapping(target = "hersteller", ignore = true)
    @Mapping(target = "fahrzeugklasse", ignore = true)
    @Mapping(target = "detektierteVerkehrsart", ignore = true)
    @Mapping(target = "suchwoerter", ignore = true)
    @Mapping(target = "suchwoerterNeu", ignore = true)
    @Mapping(target = "messquerschnitte", ignore = true)
    @Mapping(target = "messfaehigkeiten", ignore = true)
    @Mapping(target = "lageplanVorhanden", ignore = true)
    MessstelleEntity updateMessstelle(@MappingTarget final MessstelleEntity actual, final EditMessstelleDTO dto,
            @Context final StadtbezirkService stadtbezirkService);

    default void updateMessquerschnitt(final MessquerschnittEntity actual, final EditMessquerschnittDTO dto) {
        actual.setStandort(dto.getStandort());
    }

    @AfterMapping
    default void updateMessstelleAfterMapping(@MappingTarget final MessstelleEntity actual, final EditMessstelleDTO dto,
            @Context final StadtbezirkService stadtbezirkService) {
        if (!MessstelleStatus.IN_PLANUNG.equals(actual.getStatus())) {
            actual.setGeprueft(true);
        }

        // Suchworte setzen
        final Set<String> generatedSuchwoerter = SuchwortUtil.generateSuchworteOfMessstelle(actual, stadtbezirkService);

        actual.setSuchwoerter(new ArrayList<>());
        if (CollectionUtils.isNotEmpty(generatedSuchwoerter)) {
            actual.getSuchwoerter().addAll(generatedSuchwoerter);
        }

        if (CollectionUtils.isNotEmpty(dto.getCustomSuchwoerter())) {
            actual.getSuchwoerter().addAll(dto.getCustomSuchwoerter());
        }

        actual.getMessquerschnitte().forEach(messquerschnitt -> dto.getMessquerschnitte().forEach(dto1 -> {
            if (dto1.getId().equalsIgnoreCase(String.valueOf(messquerschnitt.getId()))) {
                updateMessquerschnitt(messquerschnitt, dto1);
            }
        }));

        actual.setLatitude(dto.getLatitude());
        actual.setLongitude(dto.getLongitude());
    }

    ReadMessquerschnittDTO bean2readDto(final MessquerschnittEntity bean);

    List<ReadMessquerschnittDTO> bean2readDto(final List<MessquerschnittEntity> bean);

    @AfterMapping
    default void bean2readDtoAfterMapping(@MappingTarget final ReadMessquerschnittDTO dto, final MessquerschnittEntity bean) {
        dto.setLatitude(bean.getLatitude());
        dto.setLongitude(bean.getLongitude());
    }

    EditMessquerschnittDTO bean2editDto(final MessquerschnittEntity bean);

    List<EditMessquerschnittDTO> bean2editDto(final List<MessquerschnittEntity> bean);

    @AfterMapping
    default void bean2editDtoAfterMapping(@MappingTarget final EditMessquerschnittDTO dto, final MessquerschnittEntity bean) {
        dto.setLatitude(bean.getLatitude());
        dto.setLongitude(bean.getLongitude());
    }

    SucheMessstelleSuggestDTO bean2SucheMessstelleSuggestDto(final MessstelleEntity bean);

    @AfterMapping
    default void toSucheMessstelleSuggestDto(@MappingTarget final SucheMessstelleSuggestDTO dto, final MessstelleEntity bean) {
        dto.setText(bean.getMstId() + StringUtils.SPACE + bean.getName());
    }

    MessstelleOverviewDTO bean2overviewDto(final MessstelleEntity bean);

    List<MessstelleOverviewDTO> bean2overviewDto(final List<MessstelleEntity> bean);

    @AfterMapping
    default void bean2overviewDtoAftermapping(@MappingTarget final MessstelleOverviewDTO dto, final MessstelleEntity bean) {
        dto.setStadtbezirkNummer(String.valueOf(bean.getStadtbezirkNummer()));
        dto.setStadtbezirkNummer(String.valueOf(bean.getStadtbezirkNummer()));
    }

    List<MessstelleAuswertungDTO> bean2auswertungDto(final List<MessstelleEntity> bean);

    List<MessquerschnittAuswertungDTO> bean2auswertungMqDto(final List<MessquerschnittEntity> bean);

    EditMessfaehigkeitDTO messfaehigkeitBean2EditMessfaehigkeitDto(final MessfaehigkeitEntity bean);

    List<EditMessfaehigkeitDTO> messfaehigkeitBean2EditMessfaehigkeitDto(final List<MessfaehigkeitEntity> bean);

    @AfterMapping
    default void messfaehigkeitBean2MessfaehigkeitDtoAftermapping(@MappingTarget final EditMessfaehigkeitDTO dto, final MessfaehigkeitEntity bean) {
        dto.setGueltigAb(bean.getGueltigAb().format(DATE_TIME_FORMATTER));
        if (LocalDate.now().isAfter(bean.getGueltigBis())) {
            dto.setGueltigBis(bean.getGueltigBis().format(DATE_TIME_FORMATTER));
        } else {
            dto.setGueltigBis("");
        }
    }

    ReadMessfaehigkeitDTO messfaehigkeitBean2ReadMessfaehigkeitDto(final MessfaehigkeitEntity bean);

    List<ReadMessfaehigkeitDTO> messfaehigkeitBean2ReadMessfaehigkeitDto(final List<MessfaehigkeitEntity> bean);

}
