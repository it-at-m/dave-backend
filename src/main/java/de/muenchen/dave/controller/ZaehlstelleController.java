package de.muenchen.dave.controller;

import de.muenchen.dave.domain.dtos.LeseZaehlstelleDto;
import de.muenchen.dave.domain.dtos.NextZaehlstellennummerDto;
import de.muenchen.dave.domain.dtos.bearbeiten.BackendIdDto;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlstelleDto;
import de.muenchen.dave.domain.dtos.laden.LadeZaehlstelleWithUnreadMessageDto;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.exceptions.PlausibilityException;
import de.muenchen.dave.exceptions.ResourceNotFoundException;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import de.muenchen.dave.services.ZaehlstelleIndexService;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RequestMapping(value = "/zaehlstelle")
@RestController
@Slf4j
@PreAuthorize(
    "hasAnyRole(T(de.muenchen.dave.security.AuthoritiesEnum).ANWENDER.name(), " +
            "T(de.muenchen.dave.security.AuthoritiesEnum).POWERUSER.name())"
)
@RequiredArgsConstructor
public class ZaehlstelleController {

    private static final String REQUEST_PARAMETER_ID = "id";

    private final ZaehlstelleIndexService indexService;

    private final SecurityContextInformationExtractorService securityContextInformationExtractorService;

    @GetMapping(value = "/by-id", produces = MediaType.APPLICATION_JSON_VALUE)
    @Transactional(readOnly = true)
    public ResponseEntity<LeseZaehlstelleDto> getZaehlstelleHeader(@RequestParam(value = REQUEST_PARAMETER_ID) final String zaehlstelleId) {
        try {
            final LeseZaehlstelleDto dto = this.indexService.readZaehlstelleDTO(
                    zaehlstelleId,
                    securityContextInformationExtractorService.isFachadmin());
            return ResponseEntity.ok(dto);
        } catch (final ResourceNotFoundException e) {
            log.error("Fehler im ZaehlstellenController, Zählstelle konnte nicht gefunden werden. ID: {}", zaehlstelleId, e);
            throw e;
        } catch (final Exception e) {
            log.error("Unerwarteter Fehler im ZaehlstellenController beim Laden der Zählstelle mit der ID: {}", zaehlstelleId, e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es ist ein unerwarteter Fehler beim Laden der Zählstellen aufgetreten.");
        }
    }

    @GetMapping(value = "/next-zaehlstellennummer", produces = MediaType.APPLICATION_JSON_VALUE)
    @Transactional(readOnly = true)
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    public ResponseEntity<NextZaehlstellennummerDto> getNextCurrentNumber(@RequestParam(value = REQUEST_PARAMETER_ID) @NotNull final String partOfzaehlstelleId,
            @RequestParam(value = "stadtbezirksnummer") @NotNull final Integer stadtbezirksnummer) {
        try {
            final NextZaehlstellennummerDto nextCurrentNumber = this.indexService.getNextZaehlstellennummer(partOfzaehlstelleId, stadtbezirksnummer);
            return ResponseEntity.ok(nextCurrentNumber);
        } catch (final ResourceNotFoundException e) {
            log.error("Fehler im ZaehlstellenController, Zählstelle konnte nicht gefunden werden. ID: {}", partOfzaehlstelleId, e);
            throw e;
        } catch (final Exception e) {
            log.error("Unerwarteter Fehler im ZaehlstellenController beim Laden der Zählstelle mit der ID: {}", partOfzaehlstelleId, e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es ist ein unerwarteter Fehler beim Laden der Zählstellen aufgetreten.");
        }
    }

    /**
     * Diese Methode erlaubt das initiale Persistieren einer Zaehlstelle.
     *
     * @param zaehlstelle zum initialen Persistieren.
     * @return die eindeutige Backend-ID der Zaehlstelle.
     */
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    @PostMapping(value = "/save", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<BackendIdDto> saveZaehlstelle(@RequestBody @NotNull final BearbeiteZaehlstelleDto zaehlstelle) {
        log.debug("Zaehlstelle speichern: {}", zaehlstelle);
        try {
            final BackendIdDto backendIdDTO = this.indexService.speichereZaehlstelle(zaehlstelle);
            return ResponseEntity.ok(backendIdDTO);
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        } catch (final PlausibilityException plausibilityException) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, plausibilityException.getMessage());
        } catch (final DataNotFoundException dataNotFoundException) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    @GetMapping(value = "/edit-zaehlstelle", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<BearbeiteZaehlstelleDto> getEditZaehlstelle(@RequestParam(value = REQUEST_PARAMETER_ID) final String zaehlstelleId) {
        try {
            final BearbeiteZaehlstelleDto dto = this.indexService.readEditZaehlstelleDTO(zaehlstelleId);
            return ResponseEntity.ok(dto);
        } catch (final ResourceNotFoundException e) {
            log.error("Fehler im ZaehlstellenController, Zählstelle konnte nicht gefunden werden. ID: {}", zaehlstelleId, e);
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        } catch (final Exception e) {
            log.error("Unerwarteter Fehler im ZaehlstellenController beim Laden der Zählstelle mit der ID: {}", zaehlstelleId, e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es ist ein unerwarteter Fehler beim Laden der Zählstellen aufgetreten.");
        }
    }

    /**
     * Gibt die Zählstellen zurück, für die ungelesene Nachrichten vorliegen.
     *
     * @return Zählstellen mit ungelesenen Nachrichten bei Zählungen
     */
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    @GetMapping(value = "/unread-messages", produces = MediaType.APPLICATION_JSON_VALUE)
    @Transactional(readOnly = true)
    public ResponseEntity<List<LadeZaehlstelleWithUnreadMessageDto>> getZaehlstellenWithUnreadMessages() {
        try {
            final List<LadeZaehlstelleWithUnreadMessageDto> dto = this.indexService.readZaehlstellenWithUnreadMessages();
            return ResponseEntity.ok(dto);
        } catch (final ResourceNotFoundException e) {
            log.error("Fehler im ZaehlstellenController, Zählstellen mit ungelesenen Nachrichten für das Mobilitätsreferat konnten nicht gefunden werden", e);
            throw e;
        } catch (final Exception e) {
            log.error("Unerwarteter Fehler im ZaehlstellenController beim Laden der Zählstellen mit ungelesenen Nachrichten für das Mobilitätsreferat.", e);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Es ist ein unerwarteter Fehler beim Laden der Zählstellen mit ungelesenen Nachrichten aufgetreten.");
        }
    }
}
