package de.muenchen.dave.services;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.ChatMessage;
import de.muenchen.dave.domain.dtos.ChatMessageDTO;
import de.muenchen.dave.domain.dtos.ChatMessageDTORandomFactory;
import de.muenchen.dave.domain.mapper.ChatMessageMapperImpl;
import de.muenchen.dave.domain.testdatafactories.ChatMessageRandomFactory;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.repositories.ChatMessageRepository;
import de.muenchen.dave.security.SecurityContextInformationExtractorService;
import de.muenchen.dave.services.email.EmailSendService;
import de.muenchen.dave.services.security.AuthorizationService;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.security.access.AccessDeniedException;

public class ChatMessageServiceTest {

    private final ChatMessageService chatMessageService;
    private final ChatMessageRepository chatMessageRepository;
    private final ZaehlstelleService zaehlstelleService;
    private final EmailSendService emailSendService;
    private final SecurityContextInformationExtractorService securityContextInformationExtractorService;

    public ChatMessageServiceTest() {
        this.chatMessageRepository = Mockito.mock(ChatMessageRepository.class);
        this.zaehlstelleService = Mockito.mock(ZaehlstelleService.class);
        this.emailSendService = Mockito.mock(EmailSendService.class);
        this.securityContextInformationExtractorService = Mockito.mock(SecurityContextInformationExtractorService.class);
        this.chatMessageService = new ChatMessageService(
                this.chatMessageRepository,
                new ChatMessageMapperImpl(),
                this.zaehlstelleService,
                this.emailSendService,
                new AuthorizationService(this.zaehlstelleService, this.securityContextInformationExtractorService));
    }

    @BeforeEach
    void setUp() {
        // Setze Test-Nutzer mit Rolle Fachadmin
        when(securityContextInformationExtractorService.getAuthenticatedUsername()).thenReturn("test");
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(true);
    }

    @Test
    public void saveChatMessageTest() throws BrokenInfrastructureException, DataNotFoundException {
        final ChatMessageDTO chatMessageDTO = ChatMessageDTORandomFactory.getOne();
        final ChatMessage chatMessage = new ChatMessageMapperImpl().dto2bean(chatMessageDTO);
        when(chatMessageRepository.saveAndFlush(any())).thenReturn(chatMessage);
        ChatMessageDTO result = chatMessageService.saveChatMessage(chatMessageDTO);
        assertThat(result, is(chatMessageDTO));
    }

    @Test
    public void saveChatMessageTest_notAuthorizedUser_throwsAccessDeniedException() throws DataNotFoundException {
        final var id = UUID.randomUUID();
        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDienstleisterkennung("dl1");
        zaehlstelle.getZaehlungen().add(zaehlung);

        when(zaehlstelleService.getZaehlung(id)).thenReturn(zaehlung);

        final ChatMessageDTO chatMessageDTO = ChatMessageDTORandomFactory.getOne();
        chatMessageDTO.setZaehlungId(id);

        when(securityContextInformationExtractorService.getUserName()).thenReturn("tester");
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(false);

        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> chatMessageService.saveChatMessage(chatMessageDTO));
        assertThat(ex.getMessage(), is("Der Dienstleister ist nicht berechtigt, Nachrichten für diese Zählung zu lesen oder zu senden."));
    }

    @Test
    public void loadChatMessagesTest() throws DataNotFoundException {
        final List<ChatMessage> chatMessageList = ChatMessageRandomFactory.getSome();
        when(chatMessageRepository.findAllByZaehlungIdOrderByTimestampAsc(any())).thenReturn(chatMessageList);
        final List<ChatMessageDTO> expected = new ChatMessageMapperImpl().beanList2DtoList(chatMessageList);
        final List<ChatMessageDTO> result = chatMessageService.loadChatMessages(UUID.randomUUID());
        assertThat(result, is(expected));
    }

    @Test
    public void loadChatMessageTest_notAuthorizedUser_throwsAccessDeniedException() throws DataNotFoundException {
        final var id = UUID.randomUUID();
        final var zaehlstelle = new ZaehlstelleEntity();
        final var zaehlung = new ZaehlungEntity();
        zaehlung.setId(id);
        zaehlung.setDienstleisterkennung("dl1");
        zaehlstelle.getZaehlungen().add(zaehlung);

        when(zaehlstelleService.getZaehlung(id)).thenReturn(zaehlung);

        when(securityContextInformationExtractorService.getUserName()).thenReturn("tester");
        when(securityContextInformationExtractorService.isFachadmin()).thenReturn(false);

        AccessDeniedException ex = assertThrows(AccessDeniedException.class, () -> chatMessageService.loadChatMessages(id));
        assertThat(ex.getMessage(), is("Der Dienstleister ist nicht berechtigt, Nachrichten für diese Zählung zu lesen oder zu senden."));
    }

}
