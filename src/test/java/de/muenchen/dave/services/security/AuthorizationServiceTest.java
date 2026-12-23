package de.muenchen.dave.services.security;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import de.muenchen.dave.services.ZaehlstelleService;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;

class AuthorizationServiceTest {

    @Test
    void assertCanModifyZaehlung_asFachadmin_noException() throws DataNotFoundException {
        // Arrange
        final ZaehlstelleService mockZaehlstellService = Mockito.mock(ZaehlstelleService.class);
        final SecurityContextInformationExtractorService mockSecService = Mockito.mock(SecurityContextInformationExtractorService.class);
        final AuthorizationService authorizationService = new AuthorizationService(mockZaehlstellService, mockSecService);

        final UUID id = UUID.randomUUID();
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDatum(LocalDate.now().plusDays(2));
        zaehlung.setDienstleisterkennung("dl1");

        when(mockZaehlstellService.getZaehlung(id)).thenReturn(zaehlung);

        // Setze einen Nutzer mit Fachadmin-Rolle
        when(mockSecService.isFachadmin()).thenReturn(true);

        // Act and Assert
        assertDoesNotThrow(() -> authorizationService.assertCanModifyZaehlung(id));
    }

    @Test
    void assertCanModifyZaehlung_asAuthorizedUser_noException() throws DataNotFoundException {
        // Arrange
        final ZaehlstelleService mockZaehlstellService = Mockito.mock(ZaehlstelleService.class);
        final SecurityContextInformationExtractorService mockSecService = Mockito.mock(SecurityContextInformationExtractorService.class);
        final AuthorizationService authorizationService = new AuthorizationService(mockZaehlstellService, mockSecService);

        final UUID id = UUID.randomUUID();
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDatum(LocalDate.now().plusDays(2));
        zaehlung.setDienstleisterkennung("dl1");

        when(mockZaehlstellService.getZaehlung(id)).thenReturn(zaehlung);

        // Setze einen Nutzer mit der Dienstleisterkennung der Zählung ohne Fachadmin-Rolle
        when(mockSecService.getAuthenticatedUsername()).thenReturn("dl1");
        when(mockSecService.isFachadmin()).thenReturn(false);

        // Act and Assert
        assertDoesNotThrow(() -> authorizationService.assertCanModifyZaehlung(id));
    }

    @Test
    void assertCanModifyZaehlung_asNotAuthorizedUser_throwsAccessDeniedException() throws DataNotFoundException {
        // Arrange
        final ZaehlstelleService mockZaehlstellService = Mockito.mock(ZaehlstelleService.class);
        final SecurityContextInformationExtractorService mockSecService = Mockito.mock(SecurityContextInformationExtractorService.class);
        final AuthorizationService authorizationService = new AuthorizationService(mockZaehlstellService, mockSecService);

        final UUID id = UUID.randomUUID();
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDatum(LocalDate.now().plusDays(2));
        zaehlung.setDienstleisterkennung("dl1");

        when(mockZaehlstellService.getZaehlung(id)).thenReturn(zaehlung);

        // Setze einen Nutzer mit einem anderen Username als der Dienstleisterkennung der Zählung und ohne Rolle Fachadmin
        when(mockSecService.getAuthenticatedUsername()).thenReturn("tester");
        when(mockSecService.isFachadmin()).thenReturn(false);

        // Act and Assert
        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> authorizationService.assertCanModifyZaehlung(id));
        assertEquals("Der Dienstleister ist nicht berechtigt, diese Zählung zu ändern.", ex.getMessage());
    }

    @Test
    void assertCanModifyZaehlung_withoutSecurityContext_throwsAccessDeniedException() throws DataNotFoundException {
        // Arrange
        final ZaehlstelleService mockZaehlstellService = Mockito.mock(ZaehlstelleService.class);
        final SecurityContextInformationExtractorService mockSecService = Mockito.mock(SecurityContextInformationExtractorService.class);
        final AuthorizationService authorizationService = new AuthorizationService(mockZaehlstellService, mockSecService);

        final UUID id = UUID.randomUUID();
        final ZaehlungEntity zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDatum(LocalDate.now().plusDays(2));
        zaehlung.setDienstleisterkennung("dl1");

        when(mockZaehlstellService.getZaehlung(id)).thenReturn(zaehlung);

        // Keinen Security-Context setzen

        // Act and Assert
        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> authorizationService.assertCanModifyZaehlung(id));
        assertEquals("Der Dienstleister ist nicht berechtigt, diese Zählung zu ändern.", ex.getMessage());
    }
}
