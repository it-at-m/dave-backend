package de.muenchen.dave.services.persist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteBewegungsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteLaengsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteQuerungsverkehrDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.mapper.ZaehlungMapperImpl;
import de.muenchen.dave.domain.zaehlstellen.HochrechnungsfaktorCopy;
import de.muenchen.dave.domain.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.MappedBewegungsbeziehung;
import de.muenchen.dave.domain.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.HochrechnungsfaktorRepository;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.Session;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class HochrechnungsfaktorSynchronisierungPersistenzTest {

    @ParameterizedTest
    @ValueSource(strings = { "N", "FJS", "QU" })
    void bestehendeKopieAktualisierenUndUnveraenderteKopieNichtSchreiben(final String zaehlart) throws Exception {
        final var config = new Configuration()
                .addAnnotatedClass(LaengsverkehrEntity.class)
                .addAnnotatedClass(QuerungsverkehrEntity.class)
                .addAnnotatedClass(VerkehrsbeziehungEntity.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:faktor_update_" + zaehlart + ";DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop")
                .setProperty("hibernate.generate_statistics", "true");

        try (SessionFactory factory = config.buildSessionFactory(); var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            final var erste = neueBeziehung(zaehlart);
            final var zweite = neueBeziehung(zaehlart);
            final var faktor = faktor(2.0);
            for (final var beziehung : List.of(erste, zweite)) {
                beziehung.setCreatedTime(LocalDateTime.now());
                beziehung.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(faktor));
                session.persist(beziehung);
            }
            transaction.commit();
            final var ersteId = erste.getId();
            final var zweiteId = zweite.getId();
            final var version = erste.getVersion();
            session.clear();

            final var repository = mock(HochrechnungsfaktorRepository.class);
            final var service = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), repository);
            final var statistics = factory.getStatistics();

            // Gleiche Werte erzeugen trotz neuer Embeddable-Instanz kein UPDATE.
            transaction = session.beginTransaction();
            var daten = daten(session, zaehlart, ersteId, faktor);
            statistics.clear();
            service.synchronize(daten.dto(), daten.zaehlung());
            session.flush();
            assertThat(statistics.getEntityUpdateCount()).isZero();
            assertThat(daten.beziehung().getVersion()).isEqualTo(version);
            transaction.commit();
            session.clear();

            // Geänderte Werte gehören nur zur ausgewählten Bewegungsbeziehung.
            transaction = session.beginTransaction();
            daten = daten(session, zaehlart, ersteId, faktor(7.0));
            statistics.clear();
            service.synchronize(daten.dto(), daten.zaehlung());
            session.flush();
            assertThat(statistics.getEntityUpdateCount()).isEqualTo(1);
            assertThat(daten.beziehung().getVersion()).isGreaterThan(version);
            transaction.commit();
            session.clear();

            transaction = session.beginTransaction();
            assertThat(laden(session, zaehlart, ersteId).getHochrechnungsfaktor().getKfz()).isEqualTo(7.0);
            assertThat(laden(session, zaehlart, zweiteId).getHochrechnungsfaktor().getKfz()).isEqualTo(2.0);
            transaction.commit();
            session.clear();

            // Ein null-Faktor entfernt die Kopie; erneutes Speichern bleibt unverändert.
            transaction = session.beginTransaction();
            daten = daten(session, zaehlart, ersteId, null);
            statistics.clear();
            service.synchronize(daten.dto(), daten.zaehlung());
            session.flush();
            assertThat(statistics.getEntityUpdateCount()).isEqualTo(1);
            transaction.commit();
            session.clear();

            transaction = session.beginTransaction();
            daten = daten(session, zaehlart, ersteId, null);
            assertThat(daten.beziehung().getHochrechnungsfaktor()).isNull();
            statistics.clear();
            service.synchronize(daten.dto(), daten.zaehlung());
            session.flush();
            assertThat(statistics.getEntityUpdateCount()).isZero();
            transaction.commit();
            verifyNoInteractions(repository);
        }
    }

    private static HochrechnungsfaktorDTO faktor(final double kfz) {
        final var dto = new HochrechnungsfaktorDTO();
        dto.setMatrix("Matrix");
        dto.setKfz(kfz);
        dto.setSv(3.0);
        dto.setGv(4.0);
        dto.setActive(true);
        dto.setDefaultFaktor(false);
        return dto;
    }

    private static MappedBewegungsbeziehung neueBeziehung(final String zaehlart) {
        return switch (zaehlart) {
        case "FJS" -> new LaengsverkehrEntity();
        case "QU" -> new QuerungsverkehrEntity();
        default -> new VerkehrsbeziehungEntity();
        };
    }

    private static MappedBewegungsbeziehung laden(final Session session, final String zaehlart, final UUID id) {
        return switch (zaehlart) {
        case "FJS" -> session.find(LaengsverkehrEntity.class, id);
        case "QU" -> session.find(QuerungsverkehrEntity.class, id);
        default -> session.find(VerkehrsbeziehungEntity.class, id);
        };
    }

    private static Testdaten daten(final Session session, final String zaehlart, final UUID id, final HochrechnungsfaktorDTO faktor) {
        final var zaehlung = new ZaehlungEntity();
        final var dto = new BearbeiteZaehlungDTO();
        dto.setZaehlart(zaehlart);
        final var beziehung = laden(session, zaehlart, id);
        final BearbeiteBewegungsbeziehungDTO beziehungDto;
        if (beziehung instanceof LaengsverkehrEntity laengsverkehr) {
            zaehlung.setLaengsverkehre(new ArrayList<>(List.of(laengsverkehr)));
            final var lDto = new BearbeiteLaengsverkehrDTO();
            dto.setLaengsverkehr(List.of(lDto));
            beziehungDto = lDto;
        } else if (beziehung instanceof QuerungsverkehrEntity querungsverkehr) {
            zaehlung.setQuerungsverkehre(new ArrayList<>(List.of(querungsverkehr)));
            final var qDto = new BearbeiteQuerungsverkehrDTO();
            dto.setQuerungsverkehr(List.of(qDto));
            beziehungDto = qDto;
        } else {
            zaehlung.setVerkehrsbeziehungen(new ArrayList<>(List.of((VerkehrsbeziehungEntity) beziehung)));
            final var vDto = new BearbeiteVerkehrsbeziehungDTO();
            dto.setVerkehrsbeziehungen(List.of(vDto));
            beziehungDto = vDto;
        }
        beziehungDto.setId(id.toString());
        beziehungDto.setHochrechnungsfaktor(faktor);
        return new Testdaten(zaehlung, dto, beziehung);
    }

    private record Testdaten(ZaehlungEntity zaehlung, BearbeiteZaehlungDTO dto, MappedBewegungsbeziehung beziehung) {
    }
}
