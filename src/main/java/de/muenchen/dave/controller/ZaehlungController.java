package de.muenchen.dave.controller;

import de.muenchen.dave.domain.dtos.DienstleisterDto;
import de.muenchen.dave.domain.dtos.OpenZaehlungDto;
import de.muenchen.dave.domain.dtos.bearbeiten.BackendIdDto;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDto;
import de.muenchen.dave.domain.dtos.bearbeiten.UpdateStatusDto;
import de.muenchen.dave.domain.dtos.external.ExternalZaehlungDto;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.exceptions.PlausibilityException;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import de.muenchen.dave.services.ChatMessageService;
import de.muenchen.dave.services.persist.ExternalZaehlungPersistierungsService;
import de.muenchen.dave.services.persist.InternalZaehlungPersistierungsService;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@Slf4j
@RestController
@RequestMapping("/zaehlung")
@RequiredArgsConstructor
public class ZaehlungController {

    private static final String REQUEST_PARAMETER_ZAEHLSTELLE_ID = "zaehlstelle_id";

    private static final String REQUEST_PARAMETER_ZAEHLUNG_ID = "zaehlung_id";

    private final InternalZaehlungPersistierungsService internalZaehlungPersistierungsService;

    private final ExternalZaehlungPersistierungsService externalZaehlungPersistierungsService;

    private final ChatMessageService chatMessageService;

    private final SecurityContextInformationExtractorService securityContextInformationExtractorService;

    @GetMapping(value = "/load-all-open-zaehlungen", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    public ResponseEntity<List<OpenZaehlungDto>> loadAllOpenZaehlungen() {
        log.debug("Lade alle offenen Zählungen");
        try {
            final List<OpenZaehlungDto> openZaehlungDTOS = this.internalZaehlungPersistierungsService.loadAllOpenZaehlungen();
            log.debug("Alle offenene Zählungen wurden geladen");
            return ResponseEntity.ok(openZaehlungDTOS);
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PostMapping(value = "/save", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    public ResponseEntity<BackendIdDto> saveZaehlung(@RequestBody @NotNull final BearbeiteZaehlungDto zaehlung,
            @RequestParam(value = REQUEST_PARAMETER_ZAEHLSTELLE_ID) @NotNull final String zaehlstelleId) {
        log.debug("Zaehlung speichern: {}", zaehlung);
        try {
            final BackendIdDto backendIdDto = this.internalZaehlungPersistierungsService.saveZaehlung(zaehlung, zaehlstelleId);
            this.chatMessageService.saveUpdateMessageForZaehlungInternal(backendIdDto.getId());
            log.debug("Die Zaehlung wurde erfolgreich gespeichert.");
            return ResponseEntity.ok(backendIdDto);
        } catch (final DataNotFoundException dnfe) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, dnfe.getMessage());
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    @GetMapping(value = "/delete", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Boolean> deleteZaehlung(@RequestParam(value = REQUEST_PARAMETER_ZAEHLUNG_ID) @NotNull final String zaehlungId) {
        log.debug("Zaehlung löschen: {}", zaehlungId);
        try {
            final boolean isDeleted = this.internalZaehlungPersistierungsService.deleteZaehlung(zaehlungId);
            return ResponseEntity.ok(isDeleted);
        } catch (final DataNotFoundException dnfe) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, dnfe.getMessage());
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PreAuthorize(
        "hasAnyRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name()," +
                " T(de.muenchen.dave.security.AuthoritiesEnum).EXTERNAL.name())"
    )
    @GetMapping(value = "/get-zaehlungen-for-external", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<List<ExternalZaehlungDto>> getZaehlungenForExternal() {
        log.debug("Lade Zaehlungen für Dienstleister");
        try {
            return ResponseEntity.ok(this.externalZaehlungPersistierungsService.getZaehlungenForExternal(
                    securityContextInformationExtractorService.getUserName(),
                    securityContextInformationExtractorService.isFachadmin()));
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }

    @PreAuthorize(
        "hasAnyRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name()," +
                " T(de.muenchen.dave.security.AuthoritiesEnum).EXTERNAL.name())"
    )
    @PostMapping(value = "/save-external", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<BackendIdDto> saveExternalZaehlung(@RequestBody @NotNull final ExternalZaehlungDto zaehlung) {
        log.debug("Externe Zaehlung speichern: {}", zaehlung);
        try {
            final BackendIdDto backendIdDto = this.externalZaehlungPersistierungsService.saveZaehlung(zaehlung);
            this.chatMessageService.saveUpdateMessageForZaehlungExternal(backendIdDto.getId());
            log.debug("Die externe Zaehlung wurde erfolgreich gespeichert.");
            return ResponseEntity.ok(backendIdDto);
        } catch (final DataNotFoundException dnfe) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, dnfe.getMessage());
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        } catch (final AccessDeniedException ade) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ade.getMessage());
        }
    }

    // Wird sowohl von intern, als auch von extern genutzt
    @PreAuthorize(
        "hasAnyRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name()," +
                " T(de.muenchen.dave.security.AuthoritiesEnum).EXTERNAL.name())"
    )
    @PostMapping(value = "/update-status", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<BackendIdDto> updateStatus(@RequestBody @NotNull final UpdateStatusDto updateZaehlung) {
        try {
            log.debug("Status aktualisieren: {}", updateZaehlung);
            final BackendIdDto backendIdDto = this.externalZaehlungPersistierungsService.updateStatus(updateZaehlung);
            this.chatMessageService.saveUpdateMessageForZaehlungStatus(backendIdDto.getId(), updateZaehlung);
            // Wenn eine Zaehlung beauftragt wird, deren Zaehldatum bereits in der Vergangeheit liegt, so wird der Status gleich auf COUNTING gesetzt
            if (updateZaehlung.getStatus().equalsIgnoreCase(Status.INSTRUCTED.name())) {
                this.externalZaehlungPersistierungsService.updateStatusIfDateIsInThePast(updateZaehlung, Status.COUNTING);
            }
            log.debug("Der Status wurde erfolgreich aktualisiert");
            return ResponseEntity.ok(backendIdDto);
        } catch (final DataNotFoundException | PlausibilityException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        } catch (final AccessDeniedException ade) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ade.getMessage());
        }
    }

    @PostMapping(value = "/update-dienstleisterkennung", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole(T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())")
    public ResponseEntity<BackendIdDto> updateDienstleisterkennung(@RequestBody @NotNull final DienstleisterDto dienstleisterDTO,
            @RequestParam(value = REQUEST_PARAMETER_ZAEHLUNG_ID) @NotNull final String zaehlungId) {
        log.debug("Zaehlung {} Dienstleisterkennung aktualisieren: {}", zaehlungId, dienstleisterDTO);
        try {
            final BackendIdDto backendIdDto = this.internalZaehlungPersistierungsService.updateDienstleisterkennung(zaehlungId, dienstleisterDTO);
            this.chatMessageService.saveUpdateMessageForZaehlungInternal(backendIdDto.getId());
            log.debug("Die Zaehlung wurde erfolgreich aktualisiert.");
            return ResponseEntity.ok(backendIdDto);
        } catch (final DataNotFoundException dnfe) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, dnfe.getMessage());
        } catch (final BrokenInfrastructureException bie) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR);
        }
    }
}
