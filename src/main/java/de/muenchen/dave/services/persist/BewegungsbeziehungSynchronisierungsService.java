package de.muenchen.dave.services.persist;

import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteLaengsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteQuerungsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.relational.repository.HochrechnungsfaktorRepository;
import de.muenchen.dave.relational.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.relational.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.relational.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class BewegungsbeziehungSynchronisierungsService {

    private final ZaehlungMapper zaehlungMapper;

    private final HochrechnungsfaktorRepository hochrechnungsfaktorRepository;

    public void synchronize(
            BearbeiteZaehlungDTO dto,
            ZaehlungEntity zaehlung) throws DataNotFoundException {
        synchronize(dto, zaehlung, false);
    }

    /** Erstellt neue Beziehungen, auch wenn beim Kopieren IDs übermittelt wurden. */
    public void synchronizeNewZaehlung(
            BearbeiteZaehlungDTO dto,
            ZaehlungEntity zaehlung) throws DataNotFoundException {
        synchronize(dto, zaehlung, true);
    }

    private void synchronize(
            BearbeiteZaehlungDTO dto,
            ZaehlungEntity zaehlung,
            boolean newZaehlung) throws DataNotFoundException {

        // Eine leere Liste entfernt alle Beziehungen; null lässt den Bestand unverändert.
        if (Zaehlart.FJS.name().equals(dto.getZaehlart())) {
            final var laengsverkehr = dto.getLaengsverkehr();
            if (laengsverkehr != null) {

                /*
                 * Initial condition : The service receives only a list of the active elements.
                 * Remove deleted items.
                 */
                final Set<UUID> existingIds = laengsverkehr.stream()
                        .map(BearbeiteLaengsverkehrDTO::getId)
                        .filter(StringUtils::isNotBlank)
                        .map(UUID::fromString)
                        .collect(Collectors.toSet());

                zaehlung.getLaengsverkehre().removeIf(
                        entity -> !existingIds.contains(entity.getId()));

                // Process remaining and new items.
                for (BearbeiteLaengsverkehrDTO lDto : laengsverkehr) {
                    final LaengsverkehrEntity updateEntity;
                    if (newZaehlung || StringUtils.isBlank(lDto.getId())) {
                        updateEntity = new LaengsverkehrEntity();
                        zaehlung.getLaengsverkehre().add(updateEntity);
                    } else {
                        final UUID id = UUID.fromString(lDto.getId());
                        var foundEntity = zaehlung.getLaengsverkehre().stream().filter(e -> id.equals(e.getId()))
                                .findFirst();
                        updateEntity = foundEntity.orElseThrow(
                                () -> new DataNotFoundException("Die Laengsverkehr-ID konnte in der Zaehlung nicht gefunden werden: " + lDto.getId()));
                    }
                    this.zaehlungMapper.updateEntity(lDto, updateEntity);

                    updateEntity.setHochrechnungsfaktor(
                            synchronizeHochrechnungsfaktor(
                                    lDto.getHochrechnungsfaktor()));
                }
            }
        } else if (Zaehlart.QU.name().equals(dto.getZaehlart())) {

            final var querungsverkehr = dto.getQuerungsverkehr();
            if (querungsverkehr != null) {
                /*
                 * Initial condition : The service receives only a list of the active elements.
                 * Remove deleted items.
                 */
                final Set<UUID> existingIds = querungsverkehr.stream()
                        .map(BearbeiteQuerungsverkehrDTO::getId)
                        .filter(StringUtils::isNotBlank)
                        .map(UUID::fromString)
                        .collect(Collectors.toSet());

                zaehlung.getQuerungsverkehre().removeIf(
                        entity -> !existingIds.contains(entity.getId()));

                // Process remaining and new items.
                for (BearbeiteQuerungsverkehrDTO lDto : querungsverkehr) {
                    final QuerungsverkehrEntity updateEntity;
                    if (newZaehlung || StringUtils.isBlank(lDto.getId())) {
                        updateEntity = new QuerungsverkehrEntity();
                        zaehlung.getQuerungsverkehre().add(updateEntity);
                    } else {
                        final UUID id = UUID.fromString(lDto.getId());
                        var foundEntity = zaehlung.getQuerungsverkehre().stream().filter(e -> id.equals(e.getId()))
                                .findFirst();
                        updateEntity = foundEntity.orElseThrow(
                                () -> new DataNotFoundException("Die Querungsverkehr-ID konnte in der Zaehlung nicht gefunden werden: " + lDto.getId()));
                    }
                    this.zaehlungMapper.updateEntity(lDto, updateEntity);

                    updateEntity.setHochrechnungsfaktor(
                            synchronizeHochrechnungsfaktor(
                                    lDto.getHochrechnungsfaktor()));
                }
            }
        } else {

            final var verkehrsbeziehungen = dto.getVerkehrsbeziehungen();
            if (verkehrsbeziehungen != null) {
                /*
                 * Initial condition : The service receives only a list of the active elements.
                 * Remove deleted items.
                 */
                final Set<UUID> existingIds = verkehrsbeziehungen.stream()
                        .map(BearbeiteVerkehrsbeziehungDTO::getId)
                        .filter(StringUtils::isNotBlank)
                        .map(UUID::fromString)
                        .collect(Collectors.toSet());

                zaehlung.getVerkehrsbeziehungen().removeIf(
                        entity -> !existingIds.contains(entity.getId()));

                // Process remaining and new items.
                for (BearbeiteVerkehrsbeziehungDTO lDto : verkehrsbeziehungen) {
                    final VerkehrsbeziehungEntity updateEntity;
                    if (newZaehlung || StringUtils.isBlank(lDto.getId())) {
                        updateEntity = new VerkehrsbeziehungEntity();
                        zaehlung.getVerkehrsbeziehungen().add(updateEntity);
                    } else {
                        final UUID id = UUID.fromString(lDto.getId());
                        var foundEntity = zaehlung.getVerkehrsbeziehungen().stream().filter(e -> id.equals(e.getId()))
                                .findFirst();
                        updateEntity = foundEntity.orElseThrow(
                                () -> new DataNotFoundException("Die Verkehrsbeziehung-ID konnte in der Zaehlung nicht gefunden werden: " + lDto.getId()));
                    }
                    this.zaehlungMapper.updateEntity(lDto, updateEntity);

                    updateEntity.setHochrechnungsfaktor(
                            synchronizeHochrechnungsfaktor(
                                    lDto.getHochrechnungsfaktor()));
                }
            }
        }
    }

    private Hochrechnungsfaktor synchronizeHochrechnungsfaktor(
            final HochrechnungsfaktorDTO dto) throws DataNotFoundException {
        if (dto == null) {
            return null;
        }

        if (dto.getId() != null) {
            return hochrechnungsfaktorRepository.findById(dto.getId())
                    .orElseThrow(() -> new DataNotFoundException(
                            "Hochrechnungsfaktor nicht gefunden: " + dto.getId()));
        }
        if (StringUtils.isBlank(dto.getMatrix())) {
            throw new DataNotFoundException("Hochrechnungsfaktor benötigt eine ID oder Matrix.");
        }
        return hochrechnungsfaktorRepository.findByMatrix(dto.getMatrix())
                .orElseThrow(() -> new DataNotFoundException(
                        "Hochrechnungsfaktor für Matrix nicht gefunden: " + dto.getMatrix()));
    }

}
