package de.muenchen.dave.services.persist;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.when;

import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.Zeitintervall;
import de.muenchen.dave.domain.dtos.ZeitintervallDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteKnotenarmDTO;
import de.muenchen.dave.domain.dtos.bearbeiten.BearbeiteZaehlungDTO;
import de.muenchen.dave.domain.dtos.external.ExternalKnotenarmDTO;
import de.muenchen.dave.domain.dtos.external.ExternalVerkehrsbeziehungDTO;
import de.muenchen.dave.domain.dtos.external.ExternalZaehlungDTO;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.mapper.KnotenarmMapperImpl;
import de.muenchen.dave.domain.mapper.ZaehlungMapperImpl;
import de.muenchen.dave.domain.mapper.ZeitintervallMapper;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import de.muenchen.dave.exceptions.InvalidExternalZaehlungException;
import de.muenchen.dave.relational.repository.ZaehlstellenIndexRepository;
import de.muenchen.dave.relational.repository.ZeitintervallRepository;
import de.muenchen.dave.relational.zaehlstellen.KnotenarmEntity;
import de.muenchen.dave.relational.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.relational.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.relational.zaehlstellen.VerkehrsbeziehungEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.relational.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.services.CustomSuggestIndexService;
import de.muenchen.dave.services.SanitizationService;
import de.muenchen.dave.services.ZaehlstelleIndexService;
import de.muenchen.dave.services.hochrechnung.HochrechnungsService;
import de.muenchen.dave.services.security.AuthorizationService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.support.JpaRepositoryFactory;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
import org.springframework.orm.jpa.persistenceunit.PersistenceManagedTypes;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.TransactionTemplate;

@SpringJUnitConfig(ExternalZaehlungPersistierungIntegrationTest.Config.class)
class ExternalZaehlungPersistierungIntegrationTest {

    @Autowired
    private ExternalZaehlungPersistierungsService service;
    @Autowired
    private ZaehlstelleIndexService indexService;
    @Autowired
    private ZeitintervallMapper mapper;
    @Autowired
    private EntityManager em;
    @Autowired
    private PlatformTransactionManager transactionManager;

    @BeforeEach
    void resetMocks() {
        reset(indexService, mapper);
    }

    @Test
    void ersetztIntervalleUndErhaeltKnotenarmBeiFlush() throws Exception {
        final Fixture fixture = createFixture();
        final ExternalZaehlungDTO dto = dto(fixture, true);
        mockIndex(fixture);
        mockZeitintervallMapping();

        service.saveZaehlung(dto);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            final ZaehlungEntity zaehlung = em.find(ZaehlungEntity.class, fixture.zaehlungId());
            assertThat(zaehlung.getKnotenarme()).hasSize(1);
            final KnotenarmEntity arm = zaehlung.getKnotenarme().getFirst();
            assertThat(arm.getId()).isEqualTo(fixture.knotenarmId());
            assertThat(em.createNativeQuery("select zaehlung_id from knotenarm where id = :id", String.class)
                    .setParameter("id", fixture.knotenarmId().toString()).getSingleResult()).isEqualTo(fixture.zaehlungId().toString());
            assertThat(arm.getStrassenname()).isEqualTo("Bestehende Straße");
            assertThat(arm.getFilename()).isEqualTo("neu.csv");
            assertThat(em.find(Zeitintervall.class, fixture.zeitintervallId())).isNull();
            assertThat(em.createQuery("select z from Zeitintervall z where z.bewegungsbeziehungId = :id", Zeitintervall.class)
                    .setParameter("id", fixture.beziehungId()).getResultList())
                    .singleElement().satisfies(z -> assertThat(z.getPkw()).isEqualTo(42));
        });
    }

    @Test
    void leereIntervalleLoeschenAlteIntervalle() throws Exception {
        final Fixture fixture = createFixture();
        mockIndex(fixture);
        service.saveZaehlung(dto(fixture, false));
        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> assertThat(em.find(Zeitintervall.class, fixture.zeitintervallId())).isNull());
    }

    @Test
    void fremdeBewegungsbeziehungWirdOhneAenderungenAbgelehnt() throws Exception {
        final Fixture fixture = createFixture();
        final Fixture fremdeZaehlung = createFixture();
        final ExternalZaehlungDTO dto = dto(fixture, false);
        dto.getVerkehrsbeziehungen().getFirst().setId(fremdeZaehlung.beziehungId().toString());
        mockIndex(fixture);

        assertThatThrownBy(() -> service.saveZaehlung(dto)).isInstanceOf(InvalidExternalZaehlungException.class);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(em.find(Zeitintervall.class, fixture.zeitintervallId())).isNotNull();
            assertThat(em.find(Zeitintervall.class, fremdeZaehlung.zeitintervallId())).isNotNull();
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId()).getFilename()).isEqualTo("alt.csv");
        });
    }

    @Test
    void fehlendeKnotenarmeUndBeziehungenLassenVorhandeneDatenUnveraendert() throws Exception {
        final Fixture fixture = createFixture();
        final ExternalZaehlungDTO dto = dto(fixture, false);
        dto.setKnotenarme(null);
        dto.setVerkehrsbeziehungen(null);
        mockIndex(fixture);

        service.saveZaehlung(dto);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(em.find(Zeitintervall.class, fixture.zeitintervallId())).isNotNull();
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId()).getFilename()).isEqualTo("alt.csv");
        });
    }

    @Test
    void checkedExceptionNachLoeschenRolltAlleDatenbankaenderungenZurueck() throws Exception {
        final Fixture fixture = createFixture();
        mockIndex(fixture);
        mockZeitintervallMapping();
        doThrow(new BrokenInfrastructureException()).when(indexService).erneuereZaehlstelle(any());

        assertThatThrownBy(() -> service.saveZaehlung(dto(fixture, true))).isInstanceOf(BrokenInfrastructureException.class);

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(em.find(Zeitintervall.class, fixture.zeitintervallId())).isNotNull();
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId()).getFilename()).isEqualTo("alt.csv");
            assertThat(em.createQuery("select z from Zeitintervall z where z.bewegungsbeziehungId = :id", Zeitintervall.class)
                    .setParameter("id", fixture.beziehungId()).getResultList()).hasSize(1);
        });
    }

    @Test
    void synchronisierungFuegtKnotenarmHinzuUndEntferntVerwaistenKnotenarm() {
        final Fixture fixture = createFixture();
        final var synchronisierung = new KnotenarmSynchronisierungsService(new KnotenarmMapperImpl());
        final var dto = new BearbeiteZaehlungDTO();
        dto.setKnotenarme(List.of(knotenarmDto(1, "Geänderte Straße"), knotenarmDto(2, "Neue Straße")));

        final UUID neueArmId = new TransactionTemplate(transactionManager).execute(status -> {
            assertThat(em.createNativeQuery("select is_nullable from information_schema.columns "
                    + "where table_name = 'KNOTENARM' and column_name = 'ZAEHLUNG_ID'", String.class).getSingleResult()).isEqualTo("NO");
            final var zaehlung = em.find(ZaehlungEntity.class, fixture.zaehlungId());
            synchronisierung.synchronisiere(dto, zaehlung);
            em.flush();
            return zaehlung.getKnotenarme().stream().filter(arm -> arm.getNummer() == 2).findFirst().orElseThrow().getId();
        });

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            final var zaehlung = em.find(ZaehlungEntity.class, fixture.zaehlungId());
            assertThat(zaehlung.getKnotenarme()).hasSize(2);
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId()).getStrassenname()).isEqualTo("Geänderte Straße");
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId()).getFilename()).isEqualTo("alt.csv");
            assertThat(zaehlungIdVonKnotenarm(neueArmId)).isEqualTo(fixture.zaehlungId().toString());
            dto.setKnotenarme(List.of(knotenarmDto(2, "Neue Straße")));
            synchronisierung.synchronisiere(dto, zaehlung);
            em.flush();
        });

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId())).isNull();
            final var zaehlung = em.find(ZaehlungEntity.class, fixture.zaehlungId());
            assertThat(zaehlung.getKnotenarme()).singleElement().satisfies(arm -> assertThat(arm.getId()).isEqualTo(neueArmId));
            assertThat(zaehlungIdVonKnotenarm(neueArmId)).isEqualTo(fixture.zaehlungId().toString());
        });
    }

    @Test
    void kopierteZaehlungErhaeltEigeneKnotenarmeMitKorrekterZuordnung() {
        final Fixture fixture = createFixture();
        final var repository = mock(ZaehlstellenIndexRepository.class);
        when(repository.findById(fixture.stelleId())).thenAnswer(invocation -> Optional.of(em.find(ZaehlstelleEntity.class, fixture.stelleId())));
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        final var service = new ZaehlstelleIndexService(null, null, mock(CustomSuggestIndexService.class), new ZaehlungMapperImpl(),
                repository, null, null, null, mock(BewegungsbeziehungSynchronisierungsService.class),
                new KnotenarmSynchronisierungsService(new KnotenarmMapperImpl()), em);
        final UUID kopieId = new TransactionTemplate(transactionManager).execute(status -> {
            final var original = em.find(ZaehlungEntity.class, fixture.zaehlungId());
            final var dto = new BearbeiteZaehlungDTO();
            dto.setDatum(LocalDate.of(2026, 5, 20));
            dto.setZaehlart("N");
            dto.setWetter("SUNNY");
            dto.setKnotenarme(original.getKnotenarme().stream()
                    .map(arm -> knotenarmDto(arm.getNummer(), arm.getStrassenname())).toList());
            try {
                final var kopie = service.erstelleZaehlung(dto, fixture.stelleId());
                em.flush();
                return kopie.getId();
            } catch (final Exception exception) {
                throw new IllegalStateException(exception);
            }
        });

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            final var original = em.find(ZaehlungEntity.class, fixture.zaehlungId());
            final var kopie = em.find(ZaehlungEntity.class, kopieId);
            assertThat(original.getKnotenarme()).singleElement().satisfies(arm -> assertThat(arm.getId()).isEqualTo(fixture.knotenarmId()));
            assertThat(kopie.getKnotenarme()).singleElement().satisfies(arm -> {
                assertThat(arm.getId()).isNotEqualTo(fixture.knotenarmId());
                assertThat(arm.getStrassenname()).isEqualTo("Bestehende Straße");
                assertThat(zaehlungIdVonKnotenarm(arm.getId())).isEqualTo(kopieId.toString());
            });
        });
    }

    @Test
    void loeschenDerZaehlungEntferntNurDerenKnotenarme() {
        final Fixture fixture = createFixture();
        final Fixture andereZaehlung = createFixture();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            final var stelle = em.find(ZaehlstelleEntity.class, fixture.stelleId());
            stelle.getZaehlungen().removeIf(zaehlung -> zaehlung.getId().equals(fixture.zaehlungId()));
            em.flush();
        });
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            assertThat(em.find(ZaehlungEntity.class, fixture.zaehlungId())).isNull();
            assertThat(em.find(KnotenarmEntity.class, fixture.knotenarmId())).isNull();
            assertThat(em.find(KnotenarmEntity.class, andereZaehlung.knotenarmId())).isNotNull();
            assertThat(zaehlungIdVonKnotenarm(andereZaehlung.knotenarmId())).isEqualTo(andereZaehlung.zaehlungId().toString());
        });
    }

    private String zaehlungIdVonKnotenarm(final UUID id) {
        return (String) em.createNativeQuery("select zaehlung_id from knotenarm where id = :id", String.class)
                .setParameter("id", id.toString()).getSingleResult();
    }

    private static BearbeiteKnotenarmDTO knotenarmDto(final int nummer, final String strassenname) {
        final var dto = new BearbeiteKnotenarmDTO();
        dto.setNummer(nummer);
        dto.setStrassenname(strassenname);
        return dto;
    }

    private Fixture createFixture() {
        return new TransactionTemplate(transactionManager).execute(status -> {
            final var stelle = new ZaehlstelleEntity();
            stelle.setNummer(UUID.randomUUID().toString());
            stelle.setCreatedTime(LocalDateTime.now());
            final var zaehlung = new ZaehlungEntity();
            zaehlung.setCreatedTime(LocalDateTime.now());
            zaehlung.setZaehlart(Zaehlart.N);
            stelle.getZaehlungen().add(zaehlung);
            final var arm = new KnotenarmEntity();
            arm.setCreatedTime(LocalDateTime.now());
            arm.setNummer(1);
            arm.setStrassenname("Bestehende Straße");
            arm.setFilename("alt.csv");
            zaehlung.getKnotenarme().add(arm);
            final var beziehung = new VerkehrsbeziehungEntity();
            beziehung.setCreatedTime(LocalDateTime.now());
            beziehung.setVon(1);
            beziehung.setNach(2);
            zaehlung.getVerkehrsbeziehungen().add(beziehung);
            em.persist(stelle);
            em.flush();
            final var intervall = zeitintervall();
            intervall.setZaehlungId(zaehlung.getId());
            intervall.setBewegungsbeziehungId(beziehung.getId());
            em.persist(intervall);
            em.flush();
            return new Fixture(stelle.getId(), zaehlung.getId(), arm.getId(), beziehung.getId(), intervall.getId());
        });
    }

    private void mockIndex(final Fixture fixture) throws Exception {
        doAnswer(invocation -> em.find(ZaehlstelleEntity.class, fixture.stelleId()))
                .when(indexService).getZaehlstelleByZaehlungId(fixture.zaehlungId());
    }

    private void mockZeitintervallMapping() {
        when(mapper.zeitintervallDtoToZeitintervall(any())).thenAnswer(invocation -> zeitintervall());
    }

    private static Zeitintervall zeitintervall() {
        final var intervall = new Zeitintervall();
        intervall.setCreatedTime(LocalDateTime.now());
        intervall.setStartUhrzeit(LocalDateTime.of(2026, 1, 1, 8, 0));
        intervall.setEndeUhrzeit(LocalDateTime.of(2026, 1, 1, 8, 15));
        intervall.setPkw(42);
        return intervall;
    }

    private static ExternalZaehlungDTO dto(final Fixture fixture, final boolean mitIntervall) {
        final var arm = new ExternalKnotenarmDTO();
        arm.setNummer(1);
        arm.setStrassenname("Nicht übernehmen");
        arm.setFilename("neu.csv");
        final var beziehung = new ExternalVerkehrsbeziehungDTO();
        beziehung.setId(fixture.beziehungId().toString());
        beziehung.setIsKreuzung(true);
        beziehung.setZeitintervalle(mitIntervall ? List.of(new ZeitintervallDTO()) : List.of());
        final var dto = new ExternalZaehlungDTO();
        dto.setId(fixture.zaehlungId());
        dto.setZaehlart("N");
        dto.setWetter("SUNNY");
        dto.setKnotenarme(List.of(arm));
        dto.setVerkehrsbeziehungen(List.of(beziehung));
        return dto;
    }

    private record Fixture(UUID stelleId, UUID zaehlungId, UUID knotenarmId, UUID beziehungId, UUID zeitintervallId) {
    }

    @Configuration
    @EnableTransactionManagement
    @EnableJpaAuditing
    static class Config {
        @Bean
        DataSource dataSource() {
            return new DriverManagerDataSource("jdbc:h2:mem:external_zaehlung;MODE=PostgreSQL;DB_CLOSE_DELAY=-1", "sa", "");
        }

        @Bean
        LocalContainerEntityManagerFactoryBean entityManagerFactory(final DataSource dataSource) {
            final var bean = new LocalContainerEntityManagerFactoryBean();
            bean.setDataSource(dataSource);
            bean.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            bean.setMappingResources("external-zaehlung-h2-orm.xml");
            bean.setManagedTypes(PersistenceManagedTypes.of(
                    ZaehlstelleEntity.class.getName(), ZaehlungEntity.class.getName(), KnotenarmEntity.class.getName(),
                    VerkehrsbeziehungEntity.class.getName(), LaengsverkehrEntity.class.getName(), QuerungsverkehrEntity.class.getName(),
                    Hochrechnungsfaktor.class.getName(), Zeitintervall.class.getName()));
            bean.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "create-drop"));
            return bean;
        }

        @Bean
        EntityManager entityManager(final EntityManagerFactory factory) {
            return SharedEntityManagerCreator.createSharedEntityManager(factory);
        }

        @Bean
        PlatformTransactionManager transactionManager(final EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean
        ZeitintervallRepository zeitintervallRepository(final EntityManager em) {
            return new JpaRepositoryFactory(em).getRepository(ZeitintervallRepository.class);
        }

        @Bean
        ZeitintervallPersistierungsService zeitintervallService(final ZeitintervallRepository repository) {
            return new ZeitintervallPersistierungsService(repository, mock(HochrechnungsService.class));
        }

        @Bean
        ZaehlstelleIndexService indexService() {
            return mock(ZaehlstelleIndexService.class);
        }

        @Bean
        ZeitintervallMapper mapper() {
            return mock(ZeitintervallMapper.class);
        }

        @Bean
        ExternalZaehlungPersistierungsService externalService(final ZaehlstelleIndexService index,
                final ZeitintervallPersistierungsService zeitintervallService, final ZeitintervallMapper mapper) {
            return new ExternalZaehlungPersistierungsService(index, zeitintervallService, mapper,
                    new SanitizationService(), mock(AuthorizationService.class));
        }
    }
}
