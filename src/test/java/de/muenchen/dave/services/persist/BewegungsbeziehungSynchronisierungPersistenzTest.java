package de.muenchen.dave.services.persist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.BaseEntity;
import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.mapper.ZaehlungMapper;
import de.muenchen.dave.domain.zaehlstellen.HochrechnungsfaktorCopy;
import de.muenchen.dave.domain.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.HochrechnungsfaktorRepository;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;

class BewegungsbeziehungSynchronisierungPersistenzTest {

    @Test
    void synchronisierungEntferntBeziehungenUndErhaeltGemeinsamenFaktor() throws Exception {
        final var config = new Configuration()
                .addAnnotatedClass(TestZaehlung.class)
                .addAnnotatedClass(VerkehrsbeziehungEntity.class)
                .addAnnotatedClass(Hochrechnungsfaktor.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:beziehung_sync;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");

        try (SessionFactory factory = config.buildSessionFactory(); var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            final var faktor = new Hochrechnungsfaktor();
            faktor.setMatrix("Testmatrix");
            faktor.setCreatedTime(LocalDateTime.now());
            session.persist(faktor);

            final var erste = new TestZaehlung();
            erste.setCreatedTime(LocalDateTime.now());
            erste.beziehungen.add(beziehung(faktor, 1));
            erste.beziehungen.add(beziehung(faktor, 2));
            final var zweite = new TestZaehlung();
            zweite.setCreatedTime(LocalDateTime.now());
            zweite.beziehungen.add(beziehung(faktor, 3));
            session.persist(erste);
            session.persist(zweite);
            transaction.commit();

            final var ersteId = erste.getId();
            final var zweiteId = zweite.getId();
            final var behaltenId = erste.beziehungen.get(0).getId();
            final var entferntId = erste.beziehungen.get(1).getId();
            final var faktorId = faktor.getId();
            session.clear();

            transaction = session.beginTransaction();
            final var gespeicherteErste = session.find(TestZaehlung.class, ersteId);
            final var zaehlung = new ZaehlungEntity();
            zaehlung.setVerkehrsbeziehungen(gespeicherteErste.beziehungen);
            final var repository = mock(HochrechnungsfaktorRepository.class);
            when(repository.findById(faktorId)).thenReturn(java.util.Optional.of(session.find(Hochrechnungsfaktor.class, faktorId)));
            final var service = new BewegungsbeziehungSynchronisierungsService(mock(ZaehlungMapper.class), repository);
            final var faktorDto = new HochrechnungsfaktorDTO();
            faktorDto.setId(faktorId);
            faktorDto.setMatrix("Testmatrix");
            final var behaltenDto = new BearbeiteVerkehrsbeziehungDTO();
            behaltenDto.setId(behaltenId.toString());
            behaltenDto.setHochrechnungsfaktor(faktorDto);
            final var dto = new BearbeiteZaehlungDTO();
            dto.setZaehlart("N");
            dto.setVerkehrsbeziehungen(List.of(behaltenDto));
            service.synchronize(dto, zaehlung);
            transaction.commit();
            session.clear();

            transaction = session.beginTransaction();
            assertThat(session.find(VerkehrsbeziehungEntity.class, entferntId)).isNull();
            assertThat(session.find(TestZaehlung.class, ersteId).beziehungen).hasSize(1);
            assertThat(session.find(TestZaehlung.class, zweiteId).beziehungen).hasSize(1);
            assertThat(session.find(Hochrechnungsfaktor.class, faktorId)).isNotNull();
            final var aktualisierteZaehlung = new ZaehlungEntity();
            aktualisierteZaehlung.setVerkehrsbeziehungen(session.find(TestZaehlung.class, ersteId).beziehungen);
            dto.setVerkehrsbeziehungen(List.of());
            service.synchronize(dto, aktualisierteZaehlung);
            transaction.commit();
            session.clear();

            transaction = session.beginTransaction();
            assertThat(session.find(VerkehrsbeziehungEntity.class, behaltenId)).isNull();
            assertThat(session.find(TestZaehlung.class, ersteId).beziehungen).isEmpty();
            assertThat(session.find(TestZaehlung.class, zweiteId).beziehungen.getFirst().getHochrechnungsfaktor().getMatrix()).isEqualTo("Testmatrix");
            assertThat(session.find(Hochrechnungsfaktor.class, faktorId)).isNotNull();
            transaction.commit();
        }
    }

    private static VerkehrsbeziehungEntity beziehung(final Hochrechnungsfaktor faktor, final int von) {
        final var beziehung = new VerkehrsbeziehungEntity();
        beziehung.setCreatedTime(LocalDateTime.now());
        beziehung.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(faktor));
        beziehung.setVon(von);
        return beziehung;
    }

    // Entspricht dem Mapping in ZaehlungEntity ohne PostgreSQL-spezifische Array-Spalten.
    @Entity(name = "TestZaehlungSync")
    static class TestZaehlung extends BaseEntity {
        @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
        @JoinColumn(name = "zaehlung_id")
        private final List<VerkehrsbeziehungEntity> beziehungen = new ArrayList<>();
    }
}
