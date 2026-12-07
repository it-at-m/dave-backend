package de.muenchen.dave.domain.zaehlstellen;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.math.BigDecimal;
import lombok.Data;

/** Die zum Zeitpunkt der Zählung gespeicherten PKW-Einheiten. */
@Embeddable
@Data
public class EmbeddablePkwEinheit {

    @Column(name = "pkw")
    private BigDecimal pkw;

    @Column(name = "lkw")
    private BigDecimal lkw;

    @Column(name = "lastzuege")
    private BigDecimal lastzuege;

    @Column(name = "busse")
    private BigDecimal busse;

    @Column(name = "kraftraeder")
    private BigDecimal kraftraeder;

    @Column(name = "fahrradfahrer")
    private BigDecimal fahrradfahrer;

    @Column(name = "fussgaenger")
    private BigDecimal fussgaenger;
}
