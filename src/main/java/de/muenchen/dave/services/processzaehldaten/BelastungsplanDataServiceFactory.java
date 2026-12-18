package de.muenchen.dave.services.processzaehldaten;

import de.muenchen.dave.domain.enums.Zaehlart;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BelastungsplanDataServiceFactory {

    private final BelastungsplanDataDefaultService belastungsplanDataDefaultService;
    private final BelastungsplanDataQjsService belastungsplanDataQjsService;
    private final BelastungsplanDataFjsService belastungsplanDataFjsService;
    private final BelastungsplanDataQuService belastungsplanDataQuService;

    public IBelastungsplanDataService getBelastungsplanDataService(final ZaehlungEntity zaehlung) {
        if (Zaehlart.QJS.equals(zaehlung.getZaehlart())) {
            return belastungsplanDataQjsService;
        } else if (Zaehlart.FJS.equals(zaehlung.getZaehlart())) {
            return belastungsplanDataFjsService;
        } else if (Zaehlart.QU.equals(zaehlung.getZaehlart())) {
            return belastungsplanDataQuService;
        }
        return belastungsplanDataDefaultService;
    }
}
