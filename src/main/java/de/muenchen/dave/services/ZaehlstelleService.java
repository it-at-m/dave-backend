package de.muenchen.dave.services;

import de.muenchen.dave.configuration.CachingConfiguration;
import de.muenchen.dave.domain.dtos.LeseZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.NextZaehlstellennummerDTO;
import de.muenchen.dave.domain.dtos.OpenZaehlungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BackendIdDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlstelleDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.UpdateStatusDTO;
import de.muenchen.dave.domain.dtos.external.ExternalZaehlungDTO;
import de.muenchen.dave.domain.dtos.laden.LadeZaehlstelleWithUnreadMessageDTO;
import de.muenchen.dave.domain.dtos.laden.LadeZaehlungWithUnreadMessageDTO;
import de.muenchen.dave.domain.enums.Participant;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.enums.Zaehldauer;
import de.muenchen.dave.domain.mapper.ZaehlstelleMapper;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.exceptions.PlausibilityException;
import de.muenchen.dave.repositories.ZaehlstellenRepository;
import de.muenchen.dave.services.persist.BewegungsbeziehungSynchronisierungsService;
import de.muenchen.dave.services.persist.KnotenarmSynchronisierungsService;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.apache.commons.collections4.IterableUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
public class ZaehlstelleService {

    private final ZaehlstellenRepository zaehlstellenRepository;
    private final CustomSuggestService customSuggestService;
    private final ZaehlungMapper zaehlungMapper;
    private final ZaehlstelleMapper zaehlstelleMapper;
    private final ZeitauswahlService zeitauswahlService;
    private final ChatMessageService messageService;
    private final SanitizationService sanitizationService;
    private final BewegungsbeziehungSynchronisierungsService bewegungsbeziehungSynchronisierungsService;
    private final KnotenarmSynchronisierungsService knotenarmSynchronisierungsService;
    private final EntityManager entityManager;

    public ZaehlstelleService(final ZeitauswahlService zeitauswahlService,
            final ZaehlstelleMapper zaehlstelleMapper,
            final CustomSuggestService customSuggestService,
            final ZaehlungMapper zaehlungMapper,
            final ZaehlstellenRepository zaehlstellenRepository,
            // @Lazy prevents circular dependency
            @Lazy final ChatMessageService messageService,
            final SanitizationService sanitizationService,
            final BewegungsbeziehungSynchronisierungsService bewegungsbeziehungSynchronisierungsService,
            final KnotenarmSynchronisierungsService knotenarmSynchronisierungsService,
            final EntityManager entityManager) throws BrokenInfrastructureException {

        this.zeitauswahlService = zeitauswahlService;
        this.zaehlstelleMapper = zaehlstelleMapper;
        this.customSuggestService = customSuggestService;
        this.zaehlungMapper = zaehlungMapper;
        this.zaehlstellenRepository = zaehlstellenRepository;
        this.messageService = messageService;
        this.sanitizationService = sanitizationService;
        this.bewegungsbeziehungSynchronisierungsService = bewegungsbeziehungSynchronisierungsService;
        this.knotenarmSynchronisierungsService = knotenarmSynchronisierungsService;
        this.entityManager = entityManager;
    }

    @Transactional(rollbackFor = { BrokenInfrastructureException.class, DataNotFoundException.class, PlausibilityException.class })
    public BackendIdDTO speichereZaehlstelle(final BearbeiteZaehlstelleDTO zaehlstelle)
            throws BrokenInfrastructureException, DataNotFoundException, PlausibilityException {
        final var backendIdDto = new BackendIdDTO();
        sanitizationService.sanitizeBearbeiteZaehlstelleDto(zaehlstelle);
        if (StringUtils.isEmpty(zaehlstelle.getId())) {
            final var alreadySavedZaehlstelle = zaehlstellenRepository.findByNummer(zaehlstelle.getNummer());
            if (alreadySavedZaehlstelle.isPresent()) {
                final var message = "Es existiert bereits eine Zählstelle mit der Nummer " + zaehlstelle.getNummer();
                log.error(message);
                throw new PlausibilityException(message);
            }
            backendIdDto.setId(this.erstelleZaehlstelle(zaehlstelle));
        } else {
            backendIdDto.setId(this.erneuereZaehlstelle(zaehlstelle, UUID.fromString(zaehlstelle.getId())));
        }
        return backendIdDto;
    }

    /**
     * Zählstelle im Index speichern. Sollte Elasticsearch nicht erreichbar sein, dann wird eine
     * entsprechende Exception geworfen und eine Fehlermeldung
     * geloggt.
     *
     * @param zaehlstelle zu Speichernede ZaehlstelleEntity
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    public void speichereZaehlstelleInDatenbank(final ZaehlstelleEntity zaehlstelle) throws BrokenInfrastructureException {
        try {
            final ZaehlstelleEntity save = this.zaehlstellenRepository.save(zaehlstelle);
            log.warn("Zählstelle {} wurde erfolgreich gespeichert", save.getId());
        } catch (final DataAccessResourceFailureException e) {
            log.error("Error saving zaehlstelle :{}", e.getMessage());
            throw new BrokenInfrastructureException();
        }
    }

    /**
     * Erstellt eine neue Zählstelle.
     *
     * @param zdto anzulegende Zählstelle als DTO
     * @return ID der
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    @Transactional(rollbackFor = BrokenInfrastructureException.class)
    public UUID erstelleZaehlstelle(final BearbeiteZaehlstelleDTO zdto) throws BrokenInfrastructureException {

        final ZaehlstelleEntity zaehlstelle = this.zaehlstelleMapper.bearbeiteDto2bean(zdto);
        //        zaehlstelle.setId(UUID.randomUUID());
        //        zaehlstelle.setVersion(0L);
        //        zaehlstelle.setCreatedTime(LocalDateTime.now());
        zaehlstelle.setZaehlungen(new ArrayList<>());
        customSuggestService.createSuggestionsForZaehlstelle(zaehlstelle);
        this.speichereZaehlstelleInDatenbank(zaehlstelle);
        return zaehlstelle.getId();
    }

    /**
     * Speichert die Daten zur Zählstelle, wenn diese erneuert wurden. Es wird erwartet, dass immer alle
     * Werte zur Zählung übergeben werden, auch welche, die
     * nicht verändert wurden. Werden diese nicht übergebn, so entstehen (ungewollt) leere Attribute.
     *
     * @param zdto DTO der Zählstelle
     * @param zaehlstelleId ID der Zählstelle
     * @return ID der Zählstelle
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     * @throws DataNotFoundException Wenn die Daten nicht geladen werden konnten
     */
    @Transactional(rollbackFor = { BrokenInfrastructureException.class, DataNotFoundException.class })
    public UUID erneuereZaehlstelle(final BearbeiteZaehlstelleDTO zdto, final UUID zaehlstelleId)
            throws BrokenInfrastructureException, DataNotFoundException {
        final Optional<ZaehlstelleEntity> zsto = this.zaehlstellenRepository.findById(zaehlstelleId);
        if (zsto.isPresent()) {
            final ZaehlstelleEntity zaehlstelle = this.zaehlstelleMapper.bearbeiteDto2bean(zdto);
            // ID muss erhalten bleiben
            zaehlstelle.setId(zaehlstelleId);
            zaehlstelle.setVersion(zsto.get().getVersion());
            // Die Zählungen müssen erhalten bleiben
            zaehlstelle.setZaehlungen(zsto.get().getZaehlungen());
            this.updateZaehlstelleWithLetzteZaehlung(zaehlstelle);
            customSuggestService.updateSuggestionsForZaehlstelle(zaehlstelle);
            this.speichereZaehlstelleInDatenbank(zaehlstelle);
            return zaehlstelle.getId();
        } else {
            log.error("Keine Zählstelle zur id {} gefunden.", zaehlstelleId);
            throw new DataNotFoundException("Die Zählstelle konnte nicht aktualisiert werden.");
        }
    }

    /**
     * Erstellt eine neue Zählung, updatet die entsprechende Zählstelle und speichert alles im Index.
     *
     * @param zdto DTO der ZaehlungEntity
     * @param zaehlstelleId ID der Zählstelle
     * @return die {@link ZaehlungEntity}#getId()
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     * @throws DataNotFoundException Bei Ladefehlern
     */
    @Transactional(rollbackFor = { BrokenInfrastructureException.class, DataNotFoundException.class })
    public ZaehlungEntity erstelleZaehlung(final BearbeiteZaehlungDTO zdto, final UUID zaehlstelleId)
            throws BrokenInfrastructureException, DataNotFoundException {

        final ZaehlungEntity zaehlung = this.zaehlungMapper.bearbeiteDto2bean(zdto);
        this.knotenarmSynchronisierungsService.synchronize(
                zdto,
                zaehlung);
        this.bewegungsbeziehungSynchronisierungsService.synchronizeNewZaehlung(
                zdto,
                zaehlung);

        entityManager.persist(zaehlung);

        // Zählstelle erneuern
        final Optional<ZaehlstelleEntity> zsto = this.zaehlstellenRepository.findById(zaehlstelleId);
        if (zsto.isPresent()) {
            final ZaehlstelleEntity zaehlstelleUpdated = this.updateZaehlstelleWithZaehlung(zsto.get(), zaehlung);
            customSuggestService.createSuggestionsForZaehlung(zaehlung);
            this.speichereZaehlstelleInDatenbank(zaehlstelleUpdated);
        } else {
            log.error("Keine Zählstelle zur id {} gefunden.", zaehlstelleId);
            throw new DataNotFoundException("Die Zählung konnte nicht angelegt werden, da die dazugehörige Zählstelle nicht gefunden wurde. ");
        }
        return zaehlung;
    }

    /**
     * Erneuert die {@link ZaehlungEntity} welche an der {@link ZaehlstelleEntity}
     * - identifiziert entsprechend des Parameters zaehlstelleId - angefügt ist.
     *
     * @param zdto zur Erneuerung in der {@link ZaehlstelleEntity}.
     * @param zaehlstelleId zur Identifikation der {@link ZaehlstelleEntity}.
     * @return aktualisierte ZaehlungEntity
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     * @throws DataNotFoundException Bei Ladefehlern
     */
    @Transactional(rollbackFor = { BrokenInfrastructureException.class, DataNotFoundException.class })
    public ZaehlungEntity erneuereZaehlung(
            final BearbeiteZaehlungDTO zdto,
            final UUID zaehlstelleId) throws BrokenInfrastructureException, DataNotFoundException {

        final ZaehlstelleEntity zst = this.zaehlstellenRepository.findById(zaehlstelleId)
                .orElseThrow(() -> {
                    log.error("Keine Zählstelle zur id {} gefunden.", zaehlstelleId);
                    return new DataNotFoundException("Die Zählstelle konnte nicht gefunden werden.");
                });

        final ZaehlungEntity existingZaehlung = zst.getZaehlungen().stream()
                .filter(zaehlung -> zaehlung.getId().equals(zdto.getId()))
                .findFirst()
                .orElseThrow(() -> new DataNotFoundException(
                        "Die Zählung konnte in der Zählstelle nicht gefunden werden."));

        this.zaehlungMapper.updateEntity(zdto, existingZaehlung);
        this.knotenarmSynchronisierungsService.synchronize(
                zdto,
                existingZaehlung);
        this.bewegungsbeziehungSynchronisierungsService.synchronize(
                zdto,
                existingZaehlung);

        this.customSuggestService.updateSuggestionsForZaehlung(existingZaehlung);
        this.updateZaehlstelleWithLetzteZaehlung(zst);
        this.speichereZaehlstelleInDatenbank(zst);

        return existingZaehlung;
    }

    /**
     * Erneuert die {@link ZaehlungEntity} welche an der {@link ZaehlstelleEntity}
     * - identifiziert entsprechend des Parameters zaehlstelleId - angefügt ist.
     * <p>
     * Aktualisiert auch die Suchvorschläge der Zählung.
     *
     * @param zl zur Erneuerung in der {@link ZaehlstelleEntity}.
     * @param zaehlstelleId zur Identifikation der {@link ZaehlstelleEntity}.
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    @Transactional(rollbackFor = BrokenInfrastructureException.class)
    public void erneuereZaehlung(final ZaehlungEntity zl, final UUID zaehlstelleId) throws BrokenInfrastructureException {
        final Optional<ZaehlstelleEntity> zsto = this.zaehlstellenRepository.findById(zaehlstelleId);
        if (zsto.isPresent()) {
            final ZaehlstelleEntity zst = zsto.get();
            for (int index = 0; index < zst.getZaehlungen().size(); index++) {
                // Ersetze bisherige Zählung durch erneuerte Zählung
                if (zst.getZaehlungen().get(index).getId().equals(zl.getId())) {
                    zst.getZaehlungen().set(index, zl);
                }
            }
            customSuggestService.updateSuggestionsForZaehlung(zl);
            // Speichere Zählstelle mit erneuerter Zählung
            this.speichereZaehlstelleInDatenbank(zst);
        }
    }

    /**
     * Setzt den Status des übergebenen Dienstleisters auf den übergebenen Wert, sodass dieser eine
     * Benachrichtigung im Frontend sehen kann.
     *
     * @param zaehlungId Zaehlungsid
     * @param participant Chat-Teilnehmer
     * @param status boolean
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    public void setUnreadMessagesInZaehlungForParticipant(final UUID zaehlungId, final Participant participant, final Boolean status)
            throws BrokenInfrastructureException {
        final Optional<ZaehlstelleEntity> zsto = this.zaehlstellenRepository.findByZaehlungenId((zaehlungId));
        if (zsto.isPresent()) {
            final ZaehlstelleEntity zst = zsto.get();
            for (final ZaehlungEntity zaehlung : zst.getZaehlungen()) {
                if (zaehlung.getId().equals(zaehlungId)) {
                    if (participant.equals(Participant.DIENSTLEISTER)) {
                        zaehlung.setUnreadMessagesDienstleister(status);
                    } else if (participant.equals(Participant.MOBILITAETSREFERAT)) {
                        zaehlung.setUnreadMessagesMobilitaetsreferat(status);
                    }
                }
            }
            this.speichereZaehlstelleInDatenbank(zst);
        }
    }

    @Transactional(rollbackFor = { DataNotFoundException.class, BrokenInfrastructureException.class })
    public boolean deleteZaehlung(final UUID zaehlungId) throws DataNotFoundException, BrokenInfrastructureException {
        boolean isDeleted = false;
        // ZaehlstelleEntity anhand der ZaehlungEntity laden
        final Optional<ZaehlstelleEntity> byZaehlungenId = this.zaehlstellenRepository.findByZaehlungenId(zaehlungId);

        if (byZaehlungenId.isPresent()) {
            final ZaehlstelleEntity zaehlstelle = byZaehlungenId.get();
            // Zu löschende Zählung entfernen
            isDeleted = zaehlstelle.getZaehlungen().removeIf(zaehlung -> zaehlung.getId().equals(zaehlungId));

            // Alle Vorschläge zur Zählung ebenfalls löschen
            customSuggestService.deleteAllSuggestionsByFkid(zaehlungId);

            // Zählstelle speichern
            updateZaehlstelleWithLetzteZaehlung(zaehlstelle);
            this.speichereZaehlstelleInDatenbank(zaehlstelle);
        } else {
            throw new DataNotFoundException("Die zu löschende Zählung konnte nicht gefunden werden");
        }
        return isDeleted;
    }

    /**
     * Erneuert die Parameter einer Zählstelle, die von der letzten Zählung abhängig sind. Dabei ist es
     * irrelevant, ob die übergebene Zählung die letzte Zählung
     * ist.
     *
     * @param zaehlstelle ZaehlstelleEntity
     * @param zaehlung ZaehlungEntity
     * @return geaenderte ZaehlstelleEntity
     */
    public ZaehlstelleEntity updateZaehlstelleWithZaehlung(final ZaehlstelleEntity zaehlstelle, final ZaehlungEntity zaehlung) {
        log.warn("Aktualisiere Zählstelle {} mit Zählung {}", zaehlstelle.getId(), zaehlung.getDatum());
        zaehlstelle.getZaehlungen().add(zaehlung);
        this.updateZaehlstelleWithLetzteZaehlung(zaehlstelle);
        return zaehlstelle;
    }

    /**
     * Setzt die Felder der Zählstelle, die sich auf die zuletzt durchgeführte Zählung beziehen.
     *
     * @param zaehlstelle
     */
    private void updateZaehlstelleWithLetzteZaehlung(final ZaehlstelleEntity zaehlstelle) {
        final ZaehlungEntity letzteZaehlung = IndexServiceUtils.getLetzteAktiveZaehlung(zaehlstelle.getZaehlungen());
        if (letzteZaehlung != null) {
            zaehlstelle.setLetzteZaehlungMonat(letzteZaehlung.getMonat());
            zaehlstelle.setLetzteZaehlungMonatNummer(letzteZaehlung.getDatum().getMonthValue());
            zaehlstelle.setGrundLetzteZaehlung(letzteZaehlung.getZaehlsituation());
            zaehlstelle.setLetzteZaehlungJahr(Integer.parseInt(letzteZaehlung.getJahr()));
        } else {
            zaehlstelle.setLetzteZaehlungMonat("");
            zaehlstelle.setLetzteZaehlungMonatNummer(null);
            zaehlstelle.setGrundLetzteZaehlung("");
            zaehlstelle.setLetzteZaehlungJahr(null);
        }
    }

    public List<ZaehlstelleEntity> getAllZaehlstellen() {
        return IterableUtils.toList(
                this.zaehlstellenRepository.findAll());
    }

    public ZaehlstelleEntity getZaehlstelle(final String id) throws DataNotFoundException {
        log.debug("Zugriff auf #getZaehlstelle");
        return this.zaehlstellenRepository.findById(UUID.fromString(id))
                .orElseThrow(() -> new DataNotFoundException("Die gesuchte Zählstelle wurde nicht gefunden."));
    }

    public ZaehlstelleEntity getZaehlstelleByZaehlungId(final UUID id) throws DataNotFoundException {
        return this.zaehlstellenRepository.findByZaehlungenId(id)
                .orElseThrow(() -> new DataNotFoundException("Die gesuchte Zählstelle wurde nicht gefunden."));
    }

    private ZaehlungEntity ladeZaehlung(final UUID gesuchteZaehlungId) throws DataNotFoundException {
        final ZaehlstelleEntity zaehlstelle = this.zaehlstellenRepository.findByZaehlungenId(gesuchteZaehlungId)
                .orElseThrow(() -> new DataNotFoundException("ZaehlstelleEntity not found"));

        return zaehlstelle.getZaehlungen().stream()
                .filter(zaehlungToCheck -> zaehlungToCheck.getId().equals(gesuchteZaehlungId))
                .findFirst()
                .orElseThrow(() -> new DataNotFoundException("ZaehlungEntity not found"));
    }

    private ZaehlungEntity ladeZaehlung(final String zaehlstellenNummer,
            final Zaehlart zaehlart,
            final LocalDate zaehldatum) throws DataNotFoundException {
        final ZaehlstelleEntity zaehlstelle = this.zaehlstellenRepository.findByNummer(zaehlstellenNummer)
                .orElseThrow(() -> new DataNotFoundException("ZaehlstelleEntity not found"));
        return zaehlstelle.getZaehlungen().stream()
                .filter(zaehlung -> zaehlung.getZaehlart().equals(zaehlart)
                        && zaehlung.getDatum().isEqual(zaehldatum))
                .findFirst()
                .orElseThrow(() -> new DataNotFoundException("ZaehlungEntity not found"));
    }

    public ZaehlungEntity getZaehlung(final UUID zaehlungId) throws DataNotFoundException {
        return this.ladeZaehlung(zaehlungId);
    }

    public ZaehlungEntity getZaehlung(final String zaehlstellenNummer,
            final Zaehlart zaehlart,
            final LocalDate zaehldatum) throws DataNotFoundException {
        return this.ladeZaehlung(zaehlstellenNummer, zaehlart, zaehldatum);
    }

    @Cacheable(value = CachingConfiguration.READ_ZAEHLSTELLE_DTO, key = "{#p0, #p1}")
    public LeseZaehlstelleDTO readZaehlstelleDTO(final String zaehlstelleId, final boolean isFachadmin) throws DataNotFoundException {
        log.debug("Zugriff auf #readZaehlstelleDTO");
        final LeseZaehlstelleDTO leseZaehlstelleDTO = this.zaehlstelleMapper.bean2LeseZaehlstelleDto(this.getZaehlstelle(zaehlstelleId));
        // Alle ZaehlungEntity mit einem Status != ACTIVE werden ausgefilter (wenn kein Fachadmin angemeldet ist)
        leseZaehlstelleDTO.setZaehlungen(
                leseZaehlstelleDTO.getZaehlungen().stream()
                        .filter(leseZaehlungDTO -> {
                            // Der Fachadmin darf auch nicht freigegebene Zählungen lesen
                            if (isFachadmin) {
                                return leseZaehlungDTO.getStatus().equalsIgnoreCase(Status.ACTIVE.name())
                                        || leseZaehlungDTO.getStatus().equalsIgnoreCase(Status.ACCOMPLISHED.name());
                            } else {
                                return leseZaehlungDTO.getStatus().equalsIgnoreCase(Status.ACTIVE.name());
                            }
                        })
                        .peek(leseZaehlungDTO -> leseZaehlungDTO
                                .setKategorien(CollectionUtils.emptyIfNull(leseZaehlungDTO.getKategorien()).stream().distinct().toList()))
                        .collect(Collectors.toList()));

        // Die Zeitauswahl wird hier in die Zählungen geschrieben
        leseZaehlstelleDTO.getZaehlungen().forEach(leseZaehlungDTO -> leseZaehlungDTO.setZeitauswahl(
                this.zeitauswahlService.determinePossibleZeitauswahl(
                        Zaehldauer.valueOf(leseZaehlungDTO.getZaehldauer()),
                        UUID.fromString(leseZaehlungDTO.getId()))));
        return leseZaehlstelleDTO;
    }

    public BearbeiteZaehlstelleDTO readEditZaehlstelleDTO(final String zaehlstelleId) throws DataNotFoundException {
        return this.zaehlstelleMapper.bean2bearbeiteDto(this.getZaehlstelle(zaehlstelleId));
    }

    /**
     * Aufbau der Zaehlstellennummer Stelle 1 und 2: Stadtbezirksnummer ohne fuehrende 0 Stelle 3 und 4:
     * Stadtbezirksviertelnummer Stelle 5 und 6: laufende
     * Nummer (wird aus DB geholt)
     *
     * @param partOfzaehlstelleId Ersten 3-4 Zeichen der Zaehlstellennummer (ohne fuehrende 0)
     * @param stadtbezirksnummer Nummer des Stadtbezirks der ZaehlstelleEntity
     * @return naechste Zaehlstellennummer
     */
    public NextZaehlstellennummerDTO getNextZaehlstellennummer(final String partOfzaehlstelleId, final Integer stadtbezirksnummer) {
        final List<ZaehlstelleEntity> zaehlstellen = this.zaehlstellenRepository.findAllByNummerStartsWithAndStadtbezirkNummer(partOfzaehlstelleId,
                stadtbezirksnummer);
        final NextZaehlstellennummerDTO dto = new NextZaehlstellennummerDTO();
        if (CollectionUtils.isNotEmpty(zaehlstellen)) {
            final AtomicInteger lastZaehlstellennummer = new AtomicInteger(0);
            zaehlstellen.forEach(zaehlstelle -> {
                final int zaehlstellennummer = Integer.parseInt(zaehlstelle.getNummer());
                if (zaehlstellennummer > lastZaehlstellennummer.get()) {
                    lastZaehlstellennummer.set(zaehlstellennummer);
                }
            });
            dto.setNummer(String.valueOf(lastZaehlstellennummer.incrementAndGet()));
        } else {
            dto.setNummer(partOfzaehlstelleId + "01");
        }
        return dto;
    }

    /**
     * Ermittelt alle Zaehlungen, die für den Dienstleister relevant sind. Relevante Zählungen haben
     * einen der folgenden Status: Status.COUNTING,
     * Status.CORRECTION, Status.INSTRUCTED
     *
     * @param dienstleisterkennung Kennung des Dienstleisters
     * @param isFachadmin Ist der User ein Fachadmin?
     * @return Liste mit allen für Extern relevanten Zählungen
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    public List<ExternalZaehlungDTO> getZaehlungenForExternal(final String dienstleisterkennung, final boolean isFachadmin)
            throws BrokenInfrastructureException {
        log.debug(String.format("getZaehlungenForExternal(|%s|, |%s|)", dienstleisterkennung, isFachadmin));
        final List<ExternalZaehlungDTO> zaehlungen = new ArrayList<>();
        final PageRequest pageable = PageRequest.of(0, 10000);
        try {
            final Status[] status = {
                    Status.COUNTING,
                    Status.CORRECTION,
                    Status.INSTRUCTED
            };
            final List<Status> statusAsList = Arrays.asList(status);

            // ElasticSearch Syntax zum Suchen nach dem Status
            // zaehlungen.status:INSTRUCTED OR zaehlungen.status:CORRECTION OR zaehlungen.status:COUNTING
            // Wird anhand des Arrays status zusammengebaut
            final String or = " OR ";
            final String field = "zaehlungen.status:";
            final StringBuilder query = new StringBuilder();
            for (int index = 0; index < status.length;) {
                query.append(field);
                query.append(status[index].name());
                index++;
                if (index < status.length) {
                    query.append(or);
                }
            }

            // Da eine Liste mit Zaehlstellen zurück kommt, müssen alle relevanten Zäehlungen
            // anhand des Status herausgesucht werden. Ist eine Zählung relevant, so werden die
            // benötigten Daten aus der Zählstelle in das Objekt kopiert.
            final List<ZaehlstelleEntity> allByExternalStatus = this.zaehlstellenRepository.findAllByStatus(new String(query), pageable).toList();
            allByExternalStatus.forEach(zaehlstelle -> {
                final var externalZaehlstelle = this.zaehlstelleMapper.bean2ExternalDto(zaehlstelle);
                externalZaehlstelle.getZaehlungen().forEach(zaehlung -> {
                    // Wenn Fachadmin, dann anzeigen, sonst anhand der Dienstleisterkennung filtern
                    if (statusAsList.contains(zaehlung.getStatus())
                            && (StringUtils.equalsIgnoreCase(dienstleisterkennung, zaehlung.getDienstleisterkennung()) || isFachadmin)) {
                        if (StringUtils.isNotEmpty(zaehlstelle.getKommentar())) {
                            zaehlung.setZaehlstelleKommentar(zaehlstelle.getKommentar());
                        }
                        if (StringUtils.isNotEmpty(zaehlstelle.getNummer())) {
                            zaehlung.setZaehlstelleNummer(zaehlstelle.getNummer());
                        }
                        zaehlung.setZaehlstellePunkt(externalZaehlstelle.getPunkt());
                        if (zaehlstelle.getStadtbezirkNummer() != null) {
                            zaehlung.setZaehlstelleStadtbezirkNummer(zaehlstelle.getStadtbezirkNummer());
                        }
                        zaehlungen.add(zaehlung);
                    }
                });
            });
        } catch (final DataAccessResourceFailureException e) {
            log.error("Error saving zaehlstelle :{}", e.getMessage());
            throw new BrokenInfrastructureException();
        }
        return zaehlungen;
    }

    /**
     * Ermittelt alle Zaehlungen, die noch nicht freigegeben sind. Relevante Zählungen haben einen der
     * folgenden Status: Status.COUNTING, Status.CORRECTION,
     * Status.INSTRUCTED, Status.ACCOMPLISHED und Status.CREATED
     *
     * @return Liste mit allen relevanten Zählungen
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    public List<OpenZaehlungDTO> getOpenZaehlungen() throws BrokenInfrastructureException {
        final List<OpenZaehlungDTO> zaehlungen = new ArrayList<>();
        final PageRequest pageable = PageRequest.of(0, 10000);
        try {
            final String[] status = {
                    Status.CREATED.name(),
                    Status.INSTRUCTED.name(),
                    Status.COUNTING.name(),
                    Status.ACCOMPLISHED.name(),
                    Status.CORRECTION.name()
            };
            final List<String> statusAsList = Arrays.asList(status);

            // ElasticSearch Syntax zum Suchen nach dem Status
            // zaehlungen.status:INSTRUCTED OR zaehlungen.status:CORRECTION OR zaehlungen.status:COUNTING
            // Wird anhand des Arrays status zusammengebaut
            final String or = " OR ";
            final String field = "zaehlungen.status:";
            final StringBuilder query = new StringBuilder();
            for (int index = 0; index < status.length;) {
                query.append(field);
                query.append(status[index]);
                index++;
                if (index < status.length) {
                    query.append(or);
                }
            }

            // Da eine Liste mit Zaehlstellen zurück kommt, müssen alle relevanten Zäehlungen
            // anhand des Status herausgesucht werden. Ist eine Zählung relevant, so werden die
            // benötigten Daten aus der Zählstelle in das Objekt kopiert.
            final List<ZaehlstelleEntity> allByStatus = this.zaehlstellenRepository.findAllByStatus(new String(query), pageable).toList();
            allByStatus.forEach(zaehlstelle -> {
                zaehlstelle.getZaehlungen().forEach(zaehlung -> {
                    if (statusAsList.contains(zaehlung.getStatus().toString())) {
                        final OpenZaehlungDTO openZaehlungDTO = this.zaehlungMapper.bean2OpenZaehlungDto(zaehlung);
                        if (StringUtils.isNotEmpty(zaehlstelle.getNummer())) {
                            openZaehlungDTO.setZaehlstellenNummer(zaehlstelle.getNummer());
                        }
                        if (zaehlstelle.getId() != null) {
                            openZaehlungDTO.setZaehlstellenId(zaehlstelle.getId().toString());
                        }
                        if (zaehlstelle.getStadtbezirkNummer() != null) {
                            openZaehlungDTO.setStadtbezirkNummer(zaehlstelle.getStadtbezirkNummer());
                        }
                        zaehlungen.add(openZaehlungDTO);
                    }
                });
            });
        } catch (final DataAccessResourceFailureException e) {
            log.error("Error saving zaehlstelle :{}", e.getMessage());
            throw new BrokenInfrastructureException();
        }

        return zaehlungen;
    }

    /**
     * Methode zum Aktualisieren einer Zählstelle.
     *
     * @param zaehlstelle zum Aktualisieren
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    @Transactional(rollbackFor = BrokenInfrastructureException.class)
    public void erneuereZaehlstelle(final ZaehlstelleEntity zaehlstelle) throws BrokenInfrastructureException {
        log.debug("erneuereZaehlstelle");
        this.updateZaehlstelleWithLetzteZaehlung(zaehlstelle);
        customSuggestService.updateSuggestionsForZaehlstelle(zaehlstelle);
        this.speichereZaehlstelleInDatenbank(zaehlstelle);
    }

    /**
     * Methode zum aktualisieren des Status von INSTRUCTED nach COUNTING
     *
     * @throws BrokenInfrastructureException Bei Fehler in Verbindung mit ElasticSearch
     */
    @Transactional(rollbackFor = BrokenInfrastructureException.class)
    public void updateStatusOfInstrucedZaehlungen() throws BrokenInfrastructureException {
        // Alle Zählstellen mit Zählungen im Status INSTRUCTED suchen
        final List<ZaehlstelleEntity> allByZaehlungenStatusInstructed = this.zaehlstellenRepository.findAllByZaehlungenStatus(Status.INSTRUCTED);
        for (final ZaehlstelleEntity zaehlstelle : allByZaehlungenStatusInstructed) {
            // Erst nach dem Durchlaufen aktualisieren, da erneuereZaehlung die Liste der Zählungen ersetzt,
            // sonst ConcurrentModificationException
            final List<ZaehlungEntity> zaehlungenToUpdate = zaehlstelle.getZaehlungen().stream()
                    .filter(zaehlung -> Objects.equals(zaehlung.getStatus(), Status.INSTRUCTED))
                    // Wenn das Datum der Zählung <= LocalDate.now() ist, dann Status auf COUNTING ändern.
                    .filter(zaehlung -> !zaehlung.getDatum().isAfter(LocalDate.now()))
                    .toList();
            for (final ZaehlungEntity zaehlung : zaehlungenToUpdate) {
                this.updateStatusOfZaehlung(zaehlung, Status.COUNTING, zaehlstelle);
            }
        }
    }

    private void updateStatusOfZaehlung(final ZaehlungEntity zaehlung, final Status newStatus, final ZaehlstelleEntity zaehlstelle)
            throws BrokenInfrastructureException {
        zaehlung.setStatus(newStatus);
        this.erneuereZaehlung(zaehlung, zaehlstelle.getId());
        final UpdateStatusDTO updateStatusDTO = new UpdateStatusDTO();
        updateStatusDTO.setStatus(zaehlung.getStatus());
        this.messageService.saveUpdateMessageForZaehlungStatus(zaehlung.getId(), updateStatusDTO);
    }

    public List<LadeZaehlstelleWithUnreadMessageDTO> readZaehlstellenWithUnreadMessages() {
        final List<LadeZaehlstelleWithUnreadMessageDTO> zaehlstellen = readZaehlstellenWithUnreadMessages(Participant.MOBILITAETSREFERAT.getParticipantId());
        zaehlstellen.forEach(zaehlstelle -> {
            final var filteredZaehlungen = zaehlstelle.getZaehlungen()
                    .stream()
                    .filter(LadeZaehlungWithUnreadMessageDTO::getUnreadMessagesMobilitaetsreferat)
                    .collect(Collectors.toList());
            zaehlstelle.setZaehlungen(filteredZaehlungen);
        });
        return zaehlstellen;
    }

    /**
     * Sucht alle Zählstellen mit ungelesenen Nachrichten für einen bestimmten Participant und gibt
     * diese zurück
     *
     * @param participantId Participant, bei dem ungelesene Nachrichten vorliegen
     * @return LadeZaehlstelleWithUnreadMessageDTOs bei denen für einen bestimmten Participant
     *         ungelesene Nachrichten vorliegen
     */
    public List<LadeZaehlstelleWithUnreadMessageDTO> readZaehlstellenWithUnreadMessages(final int participantId) {
        final List<ZaehlstelleEntity> zaehlstellen;
        if (Participant.DIENSTLEISTER.getParticipantId() == participantId) {
            zaehlstellen = this.zaehlstellenRepository.findAllByZaehlungenUnreadMessagesDienstleisterTrue();
        } else {
            zaehlstellen = this.zaehlstellenRepository.findAllByZaehlungenUnreadMessagesMobilitaetsreferatTrue();
        }
        return zaehlstellen
                .stream()
                .map(zaehlstelleMapper::bean2LadeZaehlstelleWithUnreadMessageDTO)
                .toList();
    }

    public boolean existsActiveZaehlungWithDienstleisterkennung(final String kennung) throws BrokenInfrastructureException {
        return this.getZaehlungenForExternal(kennung, false).size() > 0;
    }

    @Transactional(rollbackFor = BrokenInfrastructureException.class)
    public void updateStatusOfZaehlung(final UUID zaehlungId, final Status newStatus) throws BrokenInfrastructureException {
        final Optional<ZaehlstelleEntity> zaehlstelle = this.zaehlstellenRepository.findByZaehlungenId(zaehlungId);
        if (zaehlstelle.isPresent()) {
            // Die Zählung erst nach der Suche erneuern, da dabei die Zählungsliste ersetzt wird,
            // sonst ConcurrentModificationException
            final Optional<ZaehlungEntity> zaehlung = zaehlstelle.get().getZaehlungen().stream()
                    .filter(z -> z.getId().equals(zaehlungId))
                    .findFirst();
            if (zaehlung.isPresent()) {
                this.updateStatusOfZaehlung(zaehlung.get(), newStatus, zaehlstelle.get());
            }
        }
    }
}
