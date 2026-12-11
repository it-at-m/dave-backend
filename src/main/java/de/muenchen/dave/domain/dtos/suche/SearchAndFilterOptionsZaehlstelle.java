package de.muenchen.dave.domain.dtos.suche;

import de.muenchen.dave.domain.enums.*;
import java.time.LocalDate;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SearchAndFilterOptionsZaehlstelle {

    private boolean kreisverkehr;
    private boolean sonderzaehlung;
    private List<Zaehlart> zaehlarten;
    private List<Zaehldauer> zaehldauern;
    private LocalDate zaehldatumVon;
    private LocalDate zaehldatumBis;
    private List<String> zaehlJahreszeiten;
    private List<Integer> stadtbezirkNummern;
    private List<String> zaehlMonate;
    private String tagesTyp;
    private List<Wetter> wetter;
    private List<Verkehrsart> verkehrsarten;
}
