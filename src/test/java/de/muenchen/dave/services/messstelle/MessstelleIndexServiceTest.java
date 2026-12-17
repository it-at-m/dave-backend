package de.muenchen.dave.services.messstelle;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.messtellen.MessquerschnittEntity;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.repositories.MessstellenRepository;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class MessstelleIndexServiceTest {

    @Mock
    private MessstellenRepository messstellenRepository;

    private MessstelleIndexService service;

    @BeforeEach
    public void setUp() {
        Mockito.reset(messstellenRepository);
        // Standardverhalten: die gespeicherte Messstelle wird 1:1 zurückgegeben
        when(messstellenRepository.save(any(MessstelleEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));
        service = new MessstelleIndexService(messstellenRepository);
    }

    @Test
    void speichertMessstelle_beiNullerMessquerschnitte_wirdLeereListeGespeichert() {
        // Arrange: Messstelle mit null als Messquerschnitte
        final var messstelle = new MessstelleEntity();
        messstelle.setMessquerschnitte(null);

        // Act
        final var result = service.saveMessstelleWithDetectors(messstelle);

        // Assert: die Liste ist leer und save wurde aufgerufen
        assertThat(result.getMessquerschnitte().isEmpty(), is(true));
        verify(messstellenRepository, times(1)).save(any(MessstelleEntity.class));
    }

    @Test
    void filtertMessquerschnitteOhneDetektoren_undSpeichertNurMitDetektoren() {
        // Arrange: Messstelle mit drei Messquerschnitten (null, 0, >0)
        final var mqNull = new MessquerschnittEntity();
        mqNull.setMqId("mq-null");
        mqNull.setAnzahlDetektoren(null);

        final var mqZero = new MessquerschnittEntity();
        mqZero.setMqId("mq-zero");
        mqZero.setAnzahlDetektoren(0);

        final var mqTwo = new MessquerschnittEntity();
        mqTwo.setMqId("mq-two");
        mqTwo.setAnzahlDetektoren(2);

        final List<MessquerschnittEntity> list = new ArrayList<>();
        list.add(mqNull);
        list.add(mqZero);
        list.add(mqTwo);

        final var messstelle = new MessstelleEntity();
        messstelle.setMessquerschnitte(list);

        // Act
        final var result = service.saveMessstelleWithDetectors(messstelle);

        // Assert: nur der Messquerschnitt mit 2 Detektoren bleibt
        assertThat(result.getMessquerschnitte().size(), is(1));
        assertThat(result.getMessquerschnitte().getFirst().getMqId(), is(equalTo("mq-two")));
        verify(messstellenRepository, times(1)).save(any(MessstelleEntity.class));
    }

    @Test
    void behaltetAlleMessquerschnitte_wennAlleDetektorenMehrAlsNull() {
        // Arrange: Messstelle mit zwei Messquerschnitten (1 und 3 Detektoren)
        final var mqOne = new MessquerschnittEntity();
        mqOne.setMqId("mq-one");
        mqOne.setAnzahlDetektoren(1);

        final var mqThree = new MessquerschnittEntity();
        mqThree.setMqId("mq-three");
        mqThree.setAnzahlDetektoren(3);

        final List<MessquerschnittEntity> list = new ArrayList<>();
        list.add(mqOne);
        list.add(mqThree);

        final var messstelle = new MessstelleEntity();
        messstelle.setMessquerschnitte(list);

        // Act
        final var result = service.saveMessstelleWithDetectors(messstelle);

        // Assert: beide Messquerschnitte bleiben erhalten
        assertThat(result.getMessquerschnitte().size(), is(2));
        verify(messstellenRepository, times(1)).save(any(MessstelleEntity.class));
    }

    @Test
    void entferntAlleMessquerschnitte_wennKeineDetektorenVorhandenSind() {
        // Arrange: Messstelle mit zwei Messquerschnitten (null und 0)
        final var mqNull = new MessquerschnittEntity();
        mqNull.setMqId("mq-null");
        mqNull.setAnzahlDetektoren(null);

        final var mqZero = new MessquerschnittEntity();
        mqZero.setMqId("mq-zero");
        mqZero.setAnzahlDetektoren(0);

        final List<MessquerschnittEntity> list = new ArrayList<>();
        list.add(mqNull);
        list.add(mqZero);

        final var messstelle = new MessstelleEntity();
        messstelle.setMessquerschnitte(list);

        // Act
        final var result = service.saveMessstelleWithDetectors(messstelle);

        // Assert: Liste ist leer
        assertThat(result.getMessquerschnitte().isEmpty(), is(true));
        verify(messstellenRepository, times(1)).save(any(MessstelleEntity.class));
    }
}
