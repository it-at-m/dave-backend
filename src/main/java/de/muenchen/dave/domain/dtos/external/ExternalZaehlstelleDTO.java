package de.muenchen.dave.domain.dtos.external;

import de.muenchen.dave.domain.dtos.GeoPointDTOAdapter;
import java.util.List;
import java.util.UUID;
import lombok.Data;

@Data
public class ExternalZaehlstelleDTO {

    UUID id;

    String nummer;

    Integer stadtbezirkNummer;

    /*
     * @TODO : Punkt noch zugunsten latitude/longitude auch in den Frontends auflösen
     */
    GeoPointDTOAdapter punkt;

    String kommentar;

    List<ExternalZaehlungDTO> zaehlungen;

    Boolean sichtbarDatenportal;

}
