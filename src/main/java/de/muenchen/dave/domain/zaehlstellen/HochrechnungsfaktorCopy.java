package de.muenchen.dave.domain.zaehlstellen;

import de.muenchen.dave.domain.Hochrechnungsfaktor;
import de.muenchen.dave.domain.dtos.HochrechnungsfaktorDTO;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/** Die für eine Bewegungsbeziehung gespeicherten Werte, unabhängig von den Stammdaten. */
@Embeddable
@Getter
@Setter
@ToString
@EqualsAndHashCode
@NoArgsConstructor
public class HochrechnungsfaktorCopy {

    @Column(name = "hochrechnungsfaktor_vorhanden")
    private Boolean vorhanden = true;

    @Column(name = "hochrechnungsfaktor_matrix")
    private String matrix;

    @Column(name = "hochrechnungsfaktor_kfz")
    private Double kfz;

    @Column(name = "hochrechnungsfaktor_sv")
    private Double sv;

    @Column(name = "hochrechnungsfaktor_gv")
    private Double gv;

    @Column(name = "hochrechnungsfaktor_active")
    private Boolean active;

    @Column(name = "hochrechnungsfaktor_default_faktor")
    private Boolean defaultFaktor;

    public static HochrechnungsfaktorCopy from(final Hochrechnungsfaktor faktor) {
        if (faktor == null) {
            return null;
        }
        final var kopie = new HochrechnungsfaktorCopy();
        kopie.setMatrix(faktor.getMatrix());
        kopie.setKfz(faktor.getKfz());
        kopie.setSv(faktor.getSv());
        kopie.setGv(faktor.getGv());
        kopie.setActive(faktor.isActive());
        kopie.setDefaultFaktor(faktor.isDefaultFaktor());
        return kopie;
    }

    public static HochrechnungsfaktorCopy from(final HochrechnungsfaktorDTO faktor) {
        if (faktor == null) {
            return null;
        }
        final var kopie = new HochrechnungsfaktorCopy();
        kopie.setMatrix(faktor.getMatrix());
        kopie.setKfz(faktor.getKfz());
        kopie.setSv(faktor.getSv());
        kopie.setGv(faktor.getGv());
        kopie.setActive(faktor.getActive());
        kopie.setDefaultFaktor(faktor.getDefaultFaktor());
        return kopie;
    }

    public HochrechnungsfaktorDTO asDto() {
        final var dto = new HochrechnungsfaktorDTO();
        dto.setMatrix(matrix);
        dto.setKfz(kfz);
        dto.setSv(sv);
        dto.setGv(gv);
        dto.setActive(active);
        dto.setDefaultFaktor(defaultFaktor);
        return dto;
    }
}
