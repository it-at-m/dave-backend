package de.muenchen.dave.controller;

import de.muenchen.dave.domain.dtos.messstelle.auswertung.AuswertungMessstelleWithFileDto;
import de.muenchen.dave.domain.dtos.messstelle.auswertung.MessstelleAuswertungDto;
import de.muenchen.dave.domain.dtos.messstelle.auswertung.MessstelleAuswertungOptionsDto;
import de.muenchen.dave.services.messstelle.auswertung.AuswertungService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RequestMapping(value = "/auswertung")
@RestController
@Slf4j
@AllArgsConstructor
@PreAuthorize(
    "hasAnyRole(T(de.muenchen.dave.security.AuthoritiesEnum).ANWENDER.name(), " +
            "T(de.muenchen.dave.security.AuthoritiesEnum).POWERUSER.name(), " +
            "T(de.muenchen.dave.security.AuthoritiesEnum).FACHADMIN.name())"
)
public class AuswertungController {

    private final AuswertungService auswertungService;

    @GetMapping(value = "/messstelle/get-all-visible-messstellen")
    public ResponseEntity<List<MessstelleAuswertungDto>> getAllVisibleMessstellen() {
        log.info("#getAllVisibleMessstellen");
        final List<MessstelleAuswertungDto> dto = auswertungService.getAllVisibleMessstellen();
        return new ResponseEntity<>(dto, HttpStatus.OK);
    }

    @PostMapping(value = "/messstelle")
    public ResponseEntity<AuswertungMessstelleWithFileDto> getAuswertungMessstelle(
            @Valid @RequestBody @NotNull final MessstelleAuswertungOptionsDto options) {
        log.info("generateAuswertung für Messstellen {} aufgerufen", options.getMessstelleAuswertungIds());
        try {
            final var auswertungMessstellen = auswertungService.ladeAuswertungMessstellen(options);
            return ResponseEntity.ok(auswertungMessstellen);
        } catch (final Exception exception) {
            log.error("Unerwarteter Fehler im AuswertungsController beim Erstellen der Auswertung mit die messstellen: {}",
                    options.getMessstelleAuswertungIds(), exception);
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Es ist ein unerwarteter Fehler beim Erstellen der Auswertung aufgetreten.");
        }

    }
}
