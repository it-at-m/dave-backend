package de.muenchen.dave.domain.dtos.bearbeiten;

import de.muenchen.dave.domain.dtos.GeoPointDTOAdapter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class BearbeiteZaehlstelleDTO {

    String id;

    String nummer;

    Integer stadtbezirkNummer;

    /*
     * @TODO : Punkt noch zugunsten latitude/longitude auch in den Frontends auflösen
     */
    @NotNull
    GeoPointDTOAdapter punkt = new GeoPointDTOAdapter();

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    double lat;

    @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
    double lng;

    List<String> customSuchwoerter;

    List<BearbeiteZaehlungDTO> zaehlungen;

    String kommentar;

    Boolean sichtbarDatenportal;

}
