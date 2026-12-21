package de.muenchen.dave.domain.dtos;

import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

@Data
public class GebietseinheitenDto {

    @NotNull
    private List<StadtbezirkDto> stadtbezirke;

    @NotNull
    private List<StadtbezirksviertelDto> stadtbezirksviertel;

}
