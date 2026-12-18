package de.muenchen.dave.services.persist;

import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteLaengsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteQuerungsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.domain.zaehlstellen.HochrechnungsfaktorCopy;
import de.muenchen.dave.domain.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.repositories.HochrechnungsfaktorRepository;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

/**
 * Bei einer neuen Zählung werden die Stammdaten anhand von ID oder Matrix geladen und
 * kopiert. Bei der Bearbeitung einer bestehenden Zählung werden die DTO-Werte für neue und
 * bestehende Bewegungsbeziehungen kopiert. Ein null-Faktor entfernt eine vorhandene Kopie.
 *
 * Die Stammdatentabelle wird damit nur bei der Neuanlage einer Zählung als Kopierquelle verwendet.
 * Eine spätere Stammdatenänderung verändert keine Kopie.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class BewegungsbeziehungSynchronisierungsService {

    private final ZaehlungMapper zaehlungMapper;

    private final HochrechnungsfaktorRepository hochrechnungsfaktorRepository;

    public void synchronize(
            final BearbeiteZaehlungDTO dto,
            final ZaehlungEntity zaehlung) throws DataNotFoundException {
        synchronize(dto, zaehlung, false);
    }

    /** Erstellt neue Beziehungen, auch wenn beim Kopieren IDs übermittelt wurden. */
    public void synchronizeNewZaehlung(
            final BearbeiteZaehlungDTO dto,
            final ZaehlungEntity zaehlung) throws DataNotFoundException {
        synchronize(dto, zaehlung, true);
    }

    private void synchronize(
            final BearbeiteZaehlungDTO dto,
            final ZaehlungEntity zaehlung,
            final boolean newZaehlung) throws DataNotFoundException {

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

                    if (newZaehlung) {
                        updateEntity.setHochrechnungsfaktor(copyHochrechnungsfaktorMasterData(lDto.getHochrechnungsfaktor()));
                    } else {
                        updateEntity.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(lDto.getHochrechnungsfaktor()));
                    }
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

                    if (newZaehlung) {
                        updateEntity.setHochrechnungsfaktor(copyHochrechnungsfaktorMasterData(lDto.getHochrechnungsfaktor()));
                    } else {
                        updateEntity.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(lDto.getHochrechnungsfaktor()));
                    }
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

                    if (newZaehlung) {
                        updateEntity.setHochrechnungsfaktor(copyHochrechnungsfaktorMasterData(lDto.getHochrechnungsfaktor()));
                    } else {
                        updateEntity.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(lDto.getHochrechnungsfaktor()));
                    }
                }
            }
        }
    }

    private HochrechnungsfaktorCopy copyHochrechnungsfaktorMasterData(
            final HochrechnungsfaktorDTO dto) throws DataNotFoundException {
        if (dto == null) {
            return null;
        }

        if (dto.getId() != null) {
            return HochrechnungsfaktorCopy.from(hochrechnungsfaktorRepository.findById(dto.getId())
                    .orElseThrow(() -> new DataNotFoundException(
                            "Hochrechnungsfaktor nicht gefunden: " + dto.getId())));
        }
        if (StringUtils.isBlank(dto.getMatrix())) {
            throw new DataNotFoundException("Hochrechnungsfaktor benötigt eine ID oder Matrix.");
        }
        return HochrechnungsfaktorCopy.from(hochrechnungsfaktorRepository.findByMatrix(dto.getMatrix())
                .orElseThrow(() -> new DataNotFoundException(
                        "Hochrechnungsfaktor für Matrix nicht gefunden: " + dto.getMatrix())));
    }

}
