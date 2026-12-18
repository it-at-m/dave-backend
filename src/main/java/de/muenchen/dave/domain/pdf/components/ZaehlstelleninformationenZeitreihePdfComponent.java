package de.muenchen.dave.domain.pdf.components;

import de.muenchen.dave.domain.zaehlstellen.KnotenarmEntity;
import java.util.List;
import lombok.Data;

@Data
public class ZaehlstelleninformationenZeitreihePdfComponent {

    private boolean platzVorhanden;

    private String platz;

    private List<KnotenarmEntity> knotenarme;

}
