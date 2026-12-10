package de.muenchen.dave.domain.zaehlstellen;

import de.muenchen.dave.domain.BaseEntity;
import jakarta.persistence.Embedded;
import jakarta.persistence.MappedSuperclass;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

/**
 * Gemeinsame Basis für Längsverkehr, Querungsverkehr und Verkehrsbeziehungen.
 * Als MappedSuperclass besitzt sie keine eigene Tabelle und ist nicht
 * polymorph abfragbar. Ihre Felder einschließlich der eingebetteten
 * Faktorkopie werden in den Tabellen der konkreten Subklassen gespeichert.
 */
@MappedSuperclass
@Getter
@Setter
@ToString
@EqualsAndHashCode
public abstract class MappedBewegungsbeziehung extends BaseEntity {

    @Embedded
    private HochrechnungsfaktorCopy hochrechnungsfaktor;

}
