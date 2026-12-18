package de.muenchen.dave.services.processzaehldaten;

import de.muenchen.dave.domain.dtos.laden.AbstractBelastungsplanDataDTO;
import de.muenchen.dave.domain.dtos.laden.AbstractLadeBelastungsplanDTO;
import de.muenchen.dave.domain.enums.Fahrzeug;
import de.muenchen.dave.domain.enums.Zaehldauer;
import de.muenchen.dave.domain.enums.Zeitauswahl;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public abstract class AbstractBelastungsplanDataService implements IBelastungsplanDataService {

    @SuppressWarnings("unchecked")
    protected <T extends AbstractBelastungsplanDataDTO> void putFirstValueInBelastungsplan(final AbstractLadeBelastungsplanDTO<T> ladeBelastungsplan,
            final Map<Fahrzeug, ? extends AbstractBelastungsplanDataDTO> belastungsplanData,
            final Fahrzeug value) {
        ladeBelastungsplan.setValue3(ladeBelastungsplan.getValue2());
        ladeBelastungsplan.setValue2(ladeBelastungsplan.getValue1());
        ladeBelastungsplan.setValue1((T) belastungsplanData.get(value));
    }

    protected void markKIHochrechnung(final String zaehldauer, final String zeitauswahl,
            final AbstractLadeBelastungsplanDTO<? extends AbstractBelastungsplanDataDTO> ladeBelastungsplanSum) {
        // KI-Hochgerechnete Werte sollen im Belastungsplan entsprechend gekennzeichnet werden
        if (Zeitauswahl.TAGESWERT.getCapitalizedName().equals(zeitauswahl) && List.of(Zaehldauer.DAUER_2_X_4_STUNDEN.toString(),
                Zaehldauer.DAUER_13_STUNDEN.toString(), Zaehldauer.DAUER_16_STUNDEN.toString()).contains(zaehldauer)) {
            Stream.of(
                    ladeBelastungsplanSum.getValue1(),
                    ladeBelastungsplanSum.getValue2(),
                    ladeBelastungsplanSum.getValue3())
                    .filter(java.util.Objects::nonNull)
                    .filter(v -> "RAD".equals(v.getLabel()))
                    .forEach(v -> v.setLabel("RAD (KI-Hochrechnung)"));
        }
    }

    protected static void fillEmptyBelastungsplanData(final AbstractBelastungsplanDataDTO data) {
        data.setLabel("");
        data.setFilled(false);
    }

}
