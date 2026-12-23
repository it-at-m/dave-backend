package de.muenchen.dave.relational.zaehlstellen;

import static org.assertj.core.api.Assertions.assertThat;

import de.muenchen.dave.domain.BaseEntity;
import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.zaehlstellen.HochrechnungsfaktorCopy;
import de.muenchen.dave.domain.zaehlstellen.LaengsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.MappedBewegungsbeziehung;
import de.muenchen.dave.domain.zaehlstellen.QuerungsverkehrEntity;
import de.muenchen.dave.domain.zaehlstellen.VerkehrsbeziehungEntity;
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

class ZaehlungHochrechnungsfaktorTest {

    @Test
    void leererFaktorBleibtVonFehlendemFaktorUnterscheidbar() {
        final var config = new Configuration()
                .addAnnotatedClass(VerkehrsbeziehungEntity.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:leerer_faktor;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");
        try (SessionFactory factory = config.buildSessionFactory(); var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            final var mitFaktor = new VerkehrsbeziehungEntity();
            setCreatedTime(mitFaktor);
            mitFaktor.setHochrechnungsfaktor(new HochrechnungsfaktorCopy());
            final var ohneFaktor = new VerkehrsbeziehungEntity();
            setCreatedTime(ohneFaktor);
            session.persist(mitFaktor);
            session.persist(ohneFaktor);
            transaction.commit();
            final var mitId = mitFaktor.getId();
            final var ohneId = ohneFaktor.getId();
            session.clear();
            transaction = session.beginTransaction();
            assertThat(session.find(VerkehrsbeziehungEntity.class, mitId).getHochrechnungsfaktor()).isNotNull();
            assertThat(session.find(VerkehrsbeziehungEntity.class, ohneId).getHochrechnungsfaktor()).isNull();
            transaction.commit();
        }
    }

    @Test
    void loeschenVonBewegungsbeziehungenErhaeltGemeinsamenFaktor() {
        final var config = new Configuration()
                .addAnnotatedClass(TestZaehlung.class)
                .addAnnotatedClass(VerkehrsbeziehungEntity.class)
                .addAnnotatedClass(LaengsverkehrEntity.class)
                .addAnnotatedClass(QuerungsverkehrEntity.class)
                .addAnnotatedClass(Hochrechnungsfaktor.class)
                .setProperty("hibernate.connection.driver_class", "org.h2.Driver")
                .setProperty("hibernate.connection.url", "jdbc:h2:mem:zaehlung_faktor;DB_CLOSE_DELAY=-1")
                .setProperty("hibernate.hbm2ddl.auto", "create-drop");

        try (SessionFactory factory = config.buildSessionFactory(); var session = factory.openSession()) {
            var transaction = session.beginTransaction();
            final var faktor = new Hochrechnungsfaktor();
            faktor.setMatrix("gemeinsamer Faktor");
            faktor.setKfz(2.0);
            setCreatedTime(faktor);
            session.persist(faktor);

            final var ersteZaehlung = zaehlungMitBeziehungen(faktor);
            final var zweiteZaehlung = zaehlungMitBeziehungen(faktor);
            session.persist(ersteZaehlung);
            session.persist(zweiteZaehlung);
            transaction.commit();
            final var faktorId = faktor.getId();
            final var ersteZaehlungId = ersteZaehlung.getId();
            final var zweiteZaehlungId = zweiteZaehlung.getId();
            session.clear();

            transaction = session.beginTransaction();
            session.find(Hochrechnungsfaktor.class, faktorId).setKfz(9.0);
            session.remove(session.find(TestZaehlung.class, ersteZaehlungId));
            session.flush();
            session.clear();
            assertThat(session.find(TestZaehlung.class, ersteZaehlungId)).isNull();
            assertThat(session.find(Hochrechnungsfaktor.class, faktorId)).isNotNull();
            final var verbleibendeZaehlung = session.find(TestZaehlung.class, zweiteZaehlungId);
            assertThat(verbleibendeZaehlung.verkehrsbeziehungen.getFirst().getHochrechnungsfaktor().getKfz()).isEqualTo(2.0);
            assertThat(verbleibendeZaehlung.laengsverkehre.getFirst().getHochrechnungsfaktor().getKfz()).isEqualTo(2.0);
            assertThat(verbleibendeZaehlung.querungsverkehre.getFirst().getHochrechnungsfaktor().getKfz()).isEqualTo(2.0);
            session.remove(session.find(Hochrechnungsfaktor.class, faktorId));

            verbleibendeZaehlung.verkehrsbeziehungen.clear();
            verbleibendeZaehlung.laengsverkehre.clear();
            verbleibendeZaehlung.querungsverkehre.clear();
            session.flush();
            session.clear();
            assertThat(session.find(Hochrechnungsfaktor.class, faktorId)).isNull();
            final var aktualisierteZaehlung = session.find(TestZaehlung.class, zweiteZaehlungId);
            assertThat(aktualisierteZaehlung.verkehrsbeziehungen).isEmpty();
            assertThat(aktualisierteZaehlung.laengsverkehre).isEmpty();
            assertThat(aktualisierteZaehlung.querungsverkehre).isEmpty();
            transaction.commit();
        }
    }

    private static TestZaehlung zaehlungMitBeziehungen(final Hochrechnungsfaktor faktor) {
        final var zaehlung = new TestZaehlung();
        setCreatedTime(zaehlung);
        final var verkehrsbeziehung = new VerkehrsbeziehungEntity();
        final var laengsverkehr = new LaengsverkehrEntity();
        final var querungsverkehr = new QuerungsverkehrEntity();
        for (final var beziehung : new MappedBewegungsbeziehung[] { verkehrsbeziehung, laengsverkehr, querungsverkehr }) {
            setCreatedTime(beziehung);
            beziehung.setHochrechnungsfaktor(HochrechnungsfaktorCopy.from(faktor));
        }
        zaehlung.verkehrsbeziehungen.add(verkehrsbeziehung);
        zaehlung.laengsverkehre.add(laengsverkehr);
        zaehlung.querungsverkehre.add(querungsverkehr);
        return zaehlung;
    }

    private static void setCreatedTime(final BaseEntity entity) {
        entity.setCreatedTime(LocalDateTime.now());
    }

    // Gleiche Kaskaden wie ZaehlungEntity, ohne die PostgreSQL-spezifischen Array-Spalten.
    @Entity(name = "TestZaehlung")
    static class TestZaehlung extends BaseEntity {
        @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
        @JoinColumn(name = "zaehlung_id")
        private final List<VerkehrsbeziehungEntity> verkehrsbeziehungen = new ArrayList<>();

        @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
        @JoinColumn(name = "zaehlung_id")
        private final List<LaengsverkehrEntity> laengsverkehre = new ArrayList<>();

        @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
        @JoinColumn(name = "zaehlung_id")
        private final List<QuerungsverkehrEntity> querungsverkehre = new ArrayList<>();
    }
}
