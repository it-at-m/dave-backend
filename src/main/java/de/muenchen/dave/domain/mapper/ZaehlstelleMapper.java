package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.dtos.GeoPointDTOAdapter;
import de.muenchen.dave.domain.dtos.LeseZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.LeseZaehlungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.dtos.external.ExternalZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.external.ExternalZaehlungDTO;
import de.muenchen.dave.domain.dtos.laden.LadeAuswertungZaehlstelleKoordinateDTO;
import de.muenchen.dave.domain.dtos.laden.LadeZaehlstelleVisumDTO;
import de.muenchen.dave.domain.dtos.laden.LadeZaehlstelleWithUnreadMessageDTO;
import de.muenchen.dave.domain.dtos.laden.LadeZaehlungWithUnreadMessageDTO;
import de.muenchen.dave.domain.dtos.suche.SucheZaehlstelleSuggestDTO;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.StadtbezirkService;
import de.muenchen.dave.services.SuchwoerterNeuUtil;
import de.muenchen.dave.util.SuchwortUtil;
import java.util.ArrayList;
import java.util.Comparator;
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
public interface ZaehlstelleMapper {

    BearbeiteZaehlstelleDTO bean2bearbeiteDto(final ZaehlstelleEntity bean);

    @AfterMapping
    default void toBearbeiteZaehlstelleDTO(@MappingTarget final BearbeiteZaehlstelleDTO dto, final ZaehlstelleEntity bean) {

        dto.getPunkt().setLat(bean.getLatitude());
        dto.getPunkt().setLon(bean.getLongitude());

        dto.setLat(bean.getLatitude());
        dto.setLng(bean.getLongitude());

    }

    @AfterMapping
    default void toBearbeiteZaehlungDTO(@MappingTarget final BearbeiteZaehlungDTO dto, final ZaehlungEntity bean) {
        if (bean.getLatitude() != null) {
            dto.getPunkt().setLat(bean.getLatitude());
            dto.setLat(bean.getLatitude());
        }
        if (bean.getLongitude() != null) {
            dto.getPunkt().setLon(bean.getLongitude());
            dto.setLng(bean.getLongitude());
        }
    }

    @Mapping(target = "zaehlungen", ignore = true)
    LadeZaehlstelleVisumDTO bean2ladeVisumDto(final ZaehlstelleEntity bean);

    ZaehlstelleEntity bearbeiteDto2bean(final BearbeiteZaehlstelleDTO dto, @Context final StadtbezirkService stadtbezirkService);

    @AfterMapping
    default void toZaehlstelle(@MappingTarget final ZaehlstelleEntity bean, final BearbeiteZaehlstelleDTO dto,
            @Context final StadtbezirkService stadtbezirkService) {

        bean.setLatitude(dto.getLat());
        bean.setLongitude(dto.getLng());

        bean.setStadtbezirk(stadtbezirkService.getStadtbezirkName(bean.getStadtbezirkNummer()));

        // Suchworte setzen
        final Set<String> generatedSuchwoerter = SuchwortUtil.generateSuchworteOfZaehlstelle(bean);

        if (CollectionUtils.isEmpty(bean.getSuchwoerter())) {
            bean.setSuchwoerter(new ArrayList<>());
        }
        if (CollectionUtils.isNotEmpty(generatedSuchwoerter)) {
            bean.getSuchwoerter().addAll(generatedSuchwoerter);
        }
        if (CollectionUtils.isNotEmpty(dto.getCustomSuchwoerter())) {
            bean.getSuchwoerter().addAll(dto.getCustomSuchwoerter());
        }

        // suchwoerter_neu setzen
        final String generatedSuchwoerterNeu = SuchwoerterNeuUtil.generateSuchwoerterNeu(bean);
        bean.setSuchwoerterNeu(generatedSuchwoerterNeu);

    }

    SucheZaehlstelleSuggestDTO bean2SucheZaehlstelleSuggestDto(final ZaehlstelleEntity bean);

    @AfterMapping
    default void toSucheZaehlstelleSuggestDto(@MappingTarget final SucheZaehlstelleSuggestDTO dto, final ZaehlstelleEntity bean) {
        dto.setText(bean.getNummer() + StringUtils.SPACE + bean.getStadtbezirk());
    }

    LeseZaehlstelleDTO bean2LeseZaehlstelleDto(final ZaehlstelleEntity bean);

    LadeZaehlstelleWithUnreadMessageDTO bean2LadeZaehlstelleWithUnreadMessageDTO(final ZaehlstelleEntity bean);

    @AfterMapping
    default void toLeseZaehlstelleDto(@MappingTarget final LeseZaehlstelleDTO dto, final ZaehlstelleEntity bean) {
        dto.setLat(bean.getLatitude());
        dto.setLng(bean.getLongitude());
    }

    @Mapping(target = "punkt", expression = "java(toGeoPoint(bean.getLatitude(), bean.getLongitude()))")
    ExternalZaehlstelleDTO bean2ExternalDto(ZaehlstelleEntity bean);

    @Mapping(target = "punkt", expression = "java(toGeoPoint(bean.getLatitude(), bean.getLongitude()))")
    ExternalZaehlungDTO bean2ExternalDto(ZaehlungEntity bean);

    default GeoPointDTOAdapter toGeoPoint(final Double latitude, final Double longitude) {
        return latitude == null || longitude == null ? null : new GeoPointDTOAdapter(latitude, longitude);
    }

    LadeAuswertungZaehlstelleKoordinateDTO bean2LadeAuswertungZaehlstelleKoordinateDto(final ZaehlstelleEntity bean);

    @AfterMapping
    default void toLadeAuswertungZaehlstelleKoordinateDto(@MappingTarget final LadeAuswertungZaehlstelleKoordinateDTO dto, final ZaehlstelleEntity bean) {
        dto.setLat(bean.getLatitude());
        dto.setLng(bean.getLongitude());
        final ZaehlungEntity newestZaehlung = bean.getZaehlungen().stream()
                .max(Comparator.comparing(ZaehlungEntity::getDatum))
                .orElse(null);
        dto.setLetzteZaehlung(newestZaehlung != null ? newestZaehlung.getDatum() : null);
    }

    LeseZaehlungDTO bean2LeseDto(final ZaehlungEntity bean);

    LadeZaehlungWithUnreadMessageDTO bean2LadeZaehlungWithUnreadMessageDTO(final ZaehlungEntity bean);

    @AfterMapping
    default void toLeseZaehlungDTO(@MappingTarget final LeseZaehlungDTO dto, final ZaehlungEntity bean) {
        dto.setLat(bean.getLatitude());
        dto.setLng(bean.getLongitude());
    }

}
