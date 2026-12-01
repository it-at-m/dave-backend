package de.muenchen.dave.services.persist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.BaseEntity;
import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import de.muenchen.dave.domain.dtos.PkwEinheitDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.mapper.ZaehlungMapperImpl;
import de.muenchen.dave.exceptions.DataNotFoundException;
import de.muenchen.dave.relational.repository.HochrechnungsfaktorRepository;
import de.muenchen.dave.relational.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.SanitizationService;
import de.muenchen.dave.services.ZaehlstelleIndexService;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Entity;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.cfg.Configuration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionProxyFactoryBean;

class ZaehlungKopierenPersistenzTest {

    @ParameterizedTest
    @ValueSource(booleans = { true, false })
    void kopieErhaeltNeueBeziehungsIdUndBehaeltGemeinsamenFaktor(final boolean mitFaktorId) throws Exception {
        final var config = new Configuration()
                .addAnnotatedClass(TestZaehlung.class)
                .addAnnotatedClass(VerkehrsbeziehungEntity.class)
                .addAnnotatedClass(Hochrechnungsfaktor.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:zaehlung_kopieren;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");

        try (SessionFactory factory = config.buildSessionFactory(); var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            final var faktor = new Hochrechnungsfaktor();
            faktor.setCreatedTime(LocalDateTime.now());
            faktor.setMatrix("Original");
            faktor.setKfz(2.0);
            faktor.setActive(false);
            session.persist(faktor);
            final var original = new TestZaehlung();
            original.setCreatedTime(LocalDateTime.now());
            final var originalBeziehung = new VerkehrsbeziehungEntity();
            originalBeziehung.setCreatedTime(LocalDateTime.now());
            originalBeziehung.setVon(1);
            originalBeziehung.setHochrechnungsfaktor(faktor);
            original.beziehungen.add(originalBeziehung);
            session.persist(original);
            transaction.commit();
            final var originalId = original.getId();
            final var originalBeziehungId = originalBeziehung.getId();
            final var faktorId = faktor.getId();
            session.clear();

            transaction = session.beginTransaction();
            final var faktorRepository = new JpaRepositoryFactory(session).getRepository(HochrechnungsfaktorRepository.class);
            final var mapper = new ZaehlungMapperImpl();
            final var service = new BewegungsbeziehungSynchronisierungsService(mapper, faktorRepository);
            final var faktorDto = new HochrechnungsfaktorDTO();
            faktorDto.setId(mitFaktorId ? faktorId : null);
            faktorDto.setMatrix(mitFaktorId ? "Darf Original nicht verändern" : "Original");
            final var beziehungDto = new BearbeiteVerkehrsbeziehungDTO();
            beziehungDto.setId(originalBeziehungId.toString());
            beziehungDto.setVon(1);
            beziehungDto.setHochrechnungsfaktor(faktorDto);
            final var zweiteBeziehungDto = new BearbeiteVerkehrsbeziehungDTO();
            zweiteBeziehungDto.setId("");
            zweiteBeziehungDto.setVon(2);
            zweiteBeziehungDto.setHochrechnungsfaktor(faktorDto);
            final var dto = new BearbeiteZaehlungDTO();
            dto.setZaehlart("N");
            dto.setWetter("NO_INFORMATION");
            dto.setDatum(LocalDate.of(2025, 5, 20));
            dto.setKnotenarme(List.of());
            dto.setVerkehrsbeziehungen(List.of(beziehungDto, zweiteBeziehungDto));
            final var kopierteZaehlung = mapper.bearbeiteDto2bean(dto);
            service.synchronizeNewZaehlung(dto, kopierteZaehlung);
            final var kopie = new TestZaehlung();
            kopie.setCreatedTime(LocalDateTime.now());
            kopie.beziehungen.addAll(kopierteZaehlung.getVerkehrsbeziehungen());
            kopie.beziehungen.forEach(beziehung -> beziehung.setCreatedTime(LocalDateTime.now()));
            session.persist(kopie);
            transaction.commit();
            final var kopieId = kopie.getId();
            session.clear();

            transaction = session.beginTransaction();
            final var originalNachher = session.find(TestZaehlung.class, originalId).beziehungen.getFirst();
            final var kopierteBeziehungen = session.find(TestZaehlung.class, kopieId).beziehungen;
            assertThat(kopierteBeziehungen).hasSize(2);
            final var kopieNachher = kopierteBeziehungen.stream().filter(beziehung -> Integer.valueOf(1).equals(beziehung.getVon()))
                    .findFirst().orElseThrow();
            assertThat(kopieNachher.getId()).isNotNull().isNotEqualTo(originalBeziehungId);
            assertThat(originalNachher.getId()).isEqualTo(originalBeziehungId);
            assertThat(originalNachher.getVon()).isEqualTo(kopieNachher.getVon());
            assertThat(originalNachher.getHochrechnungsfaktor().getId()).isEqualTo(faktorId);
            assertThat(kopieNachher.getHochrechnungsfaktor().getId()).isEqualTo(faktorId);
            assertThat(kopierteBeziehungen).allSatisfy(beziehung -> assertThat(beziehung.getHochrechnungsfaktor().getId()).isEqualTo(faktorId));
            assertThat(session.find(Hochrechnungsfaktor.class, faktorId).getMatrix()).isEqualTo("Original");
            assertThat(session.find(Hochrechnungsfaktor.class, faktorId).isActive()).isFalse();
            assertThat(session.createQuery("select count(f) from Hochrechnungsfaktor f", Long.class).getSingleResult()).isEqualTo(1L);
            transaction.commit();
        }
    }

    @Test
    void fehlenderFaktorRolltBereitsGespeicherteAenderungenZurueck() throws Exception {
        final var config = new Configuration()
                .addAnnotatedClass(TestZaehlung.class)
                .addAnnotatedClass(VerkehrsbeziehungEntity.class)
                .addAnnotatedClass(Hochrechnungsfaktor.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:faktor_rollback;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");

        try (SessionFactory factory = config.buildSessionFactory()) {
            final UUID testZaehlungId;
            final UUID beziehungId;
            try (var session = factory.openSession()) {
                final var transaction = session.beginTransaction();
                final var zaehlung = new TestZaehlung();
                zaehlung.setCreatedTime(LocalDateTime.now());
                final var beziehung = new VerkehrsbeziehungEntity();
                beziehung.setCreatedTime(LocalDateTime.now());
                beziehung.setVon(1);
                zaehlung.beziehungen.add(beziehung);
                session.persist(zaehlung);
                transaction.commit();
                testZaehlungId = zaehlung.getId();
                beziehungId = beziehung.getId();
            }

            final var entityManager = SharedEntityManagerCreator.createSharedEntityManager(factory);
            final var repository = mock(HochrechnungsfaktorRepository.class);
            when(repository.findByMatrix("Unbekannt")).thenAnswer(invocation -> {
                entityManager.flush();
                return Optional.empty();
            });
            final var synchronisierung = new BewegungsbeziehungSynchronisierungsService(new ZaehlungMapperImpl(), repository);
            final var indexService = mock(ZaehlstelleIndexService.class);
            when(indexService.erneuereZaehlung(any(BearbeiteZaehlungDTO.class), any(UUID.class))).thenAnswer(invocation -> {
                final var zaehlung = new ZaehlungEntity();
                zaehlung.setVerkehrsbeziehungen(entityManager.find(TestZaehlung.class, testZaehlungId).beziehungen);
                synchronisierung.synchronize(invocation.getArgument(0), zaehlung);
                return zaehlung;
            });
            final var target = new InternalZaehlungPersistierungsService(indexService, null, null, null, null,
                    mock(SanitizationService.class), null);
            final var proxyFactory = new TransactionProxyFactoryBean();
            proxyFactory.setTarget(target);
            proxyFactory.setProxyTargetClass(true);
            proxyFactory.setTransactionManager(new JpaTransactionManager(factory));
            proxyFactory.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
            proxyFactory.afterPropertiesSet();
            final var service = (InternalZaehlungPersistierungsService) proxyFactory.getObject();

            final var faktorDto = new HochrechnungsfaktorDTO();
            faktorDto.setMatrix("Unbekannt");
            final var beziehungDto = new BearbeiteVerkehrsbeziehungDTO();
            beziehungDto.setId(beziehungId.toString());
            beziehungDto.setVon(99);
            beziehungDto.setHochrechnungsfaktor(faktorDto);
            final var dto = new BearbeiteZaehlungDTO();
            dto.setId(UUID.randomUUID());
            dto.setZaehlart("N");
            dto.setKategorien(Set.of());
            dto.setPkwEinheit(new PkwEinheitDTO());
            dto.setVerkehrsbeziehungen(List.of(beziehungDto));

            assertThatThrownBy(() -> service.saveZaehlung(dto, UUID.randomUUID()))
                    .isInstanceOf(DataNotFoundException.class).hasMessageContaining("Unbekannt");
            try (var session = factory.openSession()) {
                assertThat(session.find(VerkehrsbeziehungEntity.class, beziehungId).getVon()).isEqualTo(1);
            }
        }
    }

    // Entspricht dem Mapping in ZaehlungEntity ohne PostgreSQL-spezifische Array-Spalten.
    @Entity(name = "TestZaehlungKopie")
    static class TestZaehlung extends BaseEntity {
        @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
        @JoinColumn(name = "zaehlung_id")
        private List<VerkehrsbeziehungEntity> beziehungen = new ArrayList<>();
    }
}
