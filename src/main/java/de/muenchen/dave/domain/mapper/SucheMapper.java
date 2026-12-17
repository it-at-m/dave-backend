package de.muenchen.dave.domain.mapper;

import de.muenchen.dave.domain.dtos.ZaehlstelleKarteDTO;
import de.muenchen.dave.domain.dtos.ZaehlstelleTooltipDTO;
import de.muenchen.dave.domain.dtos.messstelle.MessstelleKarteDTO;
import de.muenchen.dave.domain.dtos.messstelle.MessstelleTooltipDTO;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.services.StadtbezirkService;
import java.util.List;
import java.util.Set;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.mapstruct.AfterMapping;
import org.mapstruct.Context;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.MappingTarget;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface SucheMapper {

    String UNBEKANNT = "unbekannt";

    MessstelleTooltipDTO messstelleToMessstelleTooltipDTO(final MessstelleEntity messstelle, @Context final StadtbezirkService stadtbezirkService);

    MessstelleKarteDTO messstelleToMessstelleKarteDTO(final MessstelleEntity messstelle, @Context final StadtbezirkService stadtbezirkService);

    Set<MessstelleKarteDTO> messstelleToMessstelleKarteDTO(final List<MessstelleEntity> messstellen, @Context final StadtbezirkService stadtbezirkService);

    @AfterMapping
    default void messstelleToMessstelleKarteDTOAfterMapping(
            @MappingTarget final MessstelleKarteDTO dto,
            final MessstelleEntity bean,
            @Context final StadtbezirkService stadtbezirkService) {
        dto.setType("messstelle");
        dto.setFachId(bean.getMstId());
        dto.setLatitude(bean.getLatitude());
        dto.setLongitude(bean.getLongitude());
        dto.setTooltip(messstelleToMessstelleTooltipDTO(bean, stadtbezirkService));
    }

    @AfterMapping
    default void messstelleToMessstelleTooltipDTOAfterMapping(
            @MappingTarget final MessstelleTooltipDTO dto,
            final MessstelleEntity bean) {
        dto.setStadtbezirknummer(bean.getStadtbezirkNummer());

        final var realisierungsdatum = ObjectUtils.isNotEmpty(bean.getRealisierungsdatum())
                ? bean.getRealisierungsdatum().toString()
                : StringUtils.EMPTY;
        dto.setRealisierungsdatum(realisierungsdatum);

        final var abbaudatum = ObjectUtils.isNotEmpty(bean.getAbbaudatum())
                ? bean.getAbbaudatum().toString()
                : StringUtils.EMPTY;
        dto.setAbbaudatum(abbaudatum);

        final var datumLetztePlausibleMessung = ObjectUtils.isNotEmpty(bean.getDatumLetztePlausibleMessung())
                ? bean.getDatumLetztePlausibleMessung().toString()
                : UNBEKANNT;
        dto.setDatumLetztePlausibleMessung(datumLetztePlausibleMessung);
    }

    /**
     * Erstellt ein TooltipDTO für die Metainformationen einer Zählstelle. Das DTO wird im Frontend als
     * MouseOver bei einem Marker in der Karte angezeigt.
     *
     * @param stadtbezirknummer Stadtbezirksnummer als Long
     * @param nummer Zaehlstellennummer
     * @param anzahlZaehlungen Anzahl der einer Zählstelle zugehörigen Zählungen als Integer
     * @param datumLetzteZaehlung Datum der letzten Zählung im Format dd.MM.yyyy als String
     * @param kreuzungsname Kreuzungsname als String
     * @return TooltipDTO mit allen benötigten Feldern
     */
    default ZaehlstelleTooltipDTO createZaehlstelleTooltip(
            final Integer stadtbezirknummer,
            final String nummer,
            final Integer anzahlZaehlungen,
            final String datumLetzteZaehlung,
            final String kreuzungsname) {
        final ZaehlstelleTooltipDTO zaehlstelleTooltipDTO = new ZaehlstelleTooltipDTO();
        zaehlstelleTooltipDTO.setKreuzungsname(kreuzungsname);
        zaehlstelleTooltipDTO.setAnzahlZaehlungen(anzahlZaehlungen);
        zaehlstelleTooltipDTO.setStadtbezirknummer(stadtbezirknummer);
        zaehlstelleTooltipDTO.setZaehlstellennnummer(nummer);
        zaehlstelleTooltipDTO.setDatumLetzteZaehlung(datumLetzteZaehlung);
        return zaehlstelleTooltipDTO;
    }

    ZaehlstelleKarteDTO zaehlstelleToZaehlstelleKarteDTO(final ZaehlstelleEntity zaehlstelle);

    @AfterMapping
    default void zaehlstelleToZaehlstelleKarteDTOAfterMapping(
            @MappingTarget final ZaehlstelleKarteDTO dto,
            final ZaehlstelleEntity bean) {
        dto.setType("zaehlstelle");
        dto.setFachId(bean.getNummer());
        dto.setLatitude(bean.getLatitude());
        dto.setLongitude(bean.getLongitude());
    }
}
