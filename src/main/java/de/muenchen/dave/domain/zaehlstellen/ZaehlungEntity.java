package de.muenchen.dave.domain.zaehlstellen;

import de.muenchen.dave.domain.BaseEntity;
import de.muenchen.dave.domain.enums.Fahrzeug;
import de.muenchen.dave.domain.enums.Quelle;
import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.enums.Wetter;
import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.enums.Zaehldauer;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.AttributeOverrides;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Entity-Klasse für Zählungen (Migration von Elasticsearch zu PostgreSQL).
 */
@Entity
@Table(name = "zaehlung")
@Getter
@Setter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class ZaehlungEntity extends BaseEntity {

    @Column(name = "datum")
    @JdbcTypeCode(SqlTypes.DATE)
    private LocalDate datum;

    @Column(name = "jahr", length = 4)
    private String jahr;

    @Column(name = "monat")
    private String monat;

    @Column(name = "jahreszeit")
    private String jahreszeit;

    @Column(name = "zaehlart")
    @Enumerated(EnumType.STRING)
    private Zaehlart zaehlart;

    @Column
    private Double latitude;
    @Column
    private Double longitude;

    @Column(name = "tages_typ")
    private String tagesTyp;

    @Column(name = "projekt_nummer")
    private String projektNummer;

    @Column(name = "projekt_name")
    private String projektName;

    @Column(name = "kreuzungsname")
    private String kreuzungsname;

    @Column(name = "sonderzaehlung")
    private Boolean sonderzaehlung = false;

    @Column(name = "kreisverkehr")
    private Boolean kreisverkehr = false;

    @Column(name = "status")
    @Enumerated(EnumType.STRING)
    private Status status;

    @Column(name = "zaehlsituation")
    private String zaehlsituation;

    @Column(name = "zaehlsituation_erweitert")
    private String zaehlsituationErweitert;

    @Column(name = "zaehl_intervall")
    private Integer zaehlIntervall;

    @Column(name = "wetter")
    @Enumerated(EnumType.STRING)
    private Wetter wetter = Wetter.NO_INFORMATION;

    @Column(name = "zaehldauer")
    @Enumerated(EnumType.STRING)
    private Zaehldauer zaehldauer;

    @Column(name = "quelle")
    @Enumerated(EnumType.STRING)
    private Quelle quelle;

    @Column(name = "kommentar")
    private String kommentar;

    @Column(name = "schul_zeiten")
    private String schulZeiten;

    @Column(name = "sichtbar_datenportal")
    private Boolean sichtbarDatenportal = false;

    @Column(name = "unread_messages_mobilitaetsreferat")
    private Boolean unreadMessagesMobilitaetsreferat = false;

    @Column(name = "unread_messages_dienstleister")
    private Boolean unreadMessagesDienstleister = false;

    @Column(name = "dienstleisterkennung")
    private String dienstleisterkennung;

    @Column(name = "suchwoerter", columnDefinition = "text[]")
    private List<String> suchwoerter = List.of();

    @Column(name = "custom_suchwoerter", columnDefinition = "text[]")
    private List<String> customSuchwoerter = List.of();

    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "suchwoerter_neu", columnDefinition = "tsvector")
    @ColumnTransformer(write = "to_tsvector('simple'::regconfig, ?)")
    private String suchwoerterNeu;

    @Column(name = "geographie", columnDefinition = "text[]")
    private List<String> geographie = List.of();

    @Column(name = "kategorien", columnDefinition = "text[]")
    private Set<Fahrzeug> kategorien = Set.of();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "zaehlung_id", referencedColumnName = "id", nullable = false)
    private List<KnotenarmEntity> knotenarme = new ArrayList<>();

    @OneToMany(cascade = { CascadeType.ALL }, orphanRemoval = true)
    @JoinColumn(name = "zaehlung_id", referencedColumnName = "id")
    private List<LaengsverkehrEntity> laengsverkehre = new ArrayList<>();

    @OneToMany(cascade = { CascadeType.ALL }, orphanRemoval = true)
    @JoinColumn(name = "zaehlung_id", referencedColumnName = "id")
    private List<QuerungsverkehrEntity> querungsverkehre = new ArrayList<>();

    @OneToMany(cascade = { CascadeType.ALL }, orphanRemoval = true)
    @JoinColumn(name = "zaehlung_id", referencedColumnName = "id")
    private List<VerkehrsbeziehungEntity> verkehrsbeziehungen = new ArrayList<>();

    @Embedded
    @AttributeOverrides(
        {
                @AttributeOverride(name = "pkw", column = @Column(name = "pkw_einheit_pkw")),
                @AttributeOverride(name = "lkw", column = @Column(name = "pkw_einheit_lkw")),
                @AttributeOverride(name = "lastzuege", column = @Column(name = "pkw_einheit_lastzuege")),
                @AttributeOverride(name = "busse", column = @Column(name = "pkw_einheit_busse")),
                @AttributeOverride(name = "kraftraeder", column = @Column(name = "pkw_einheit_kraftraeder")),
                @AttributeOverride(name = "fahrradfahrer", column = @Column(name = "pkw_einheit_fahrradfahrer")),
                @AttributeOverride(name = "fussgaenger", column = @Column(name = "pkw_einheit_fussgaenger"))
        }
    )
    private EmbeddablePkwEinheit pkwEinheit;
}
