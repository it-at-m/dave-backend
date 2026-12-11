package de.muenchen.dave.domain.dtos.suche;

import de.muenchen.dave.domain.enums.*;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SearchAndFilterOptionsMessstelle {

    private List<Integer> stadtbezirkNummern;
    private List<Fahrzeugklasse> fahrzeugklassen;
    private List<Verkehrsart> messstelleVerkehrsart;
}
