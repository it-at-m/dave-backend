package de.muenchen.dave.services.auswertung;

import de.muenchen.dave.domain.dtos.laden.LadeAuswertungZaehlstelleKoordinateDTO;
import de.muenchen.dave.domain.mapper.ZaehlstelleMapper;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.services.ZaehlstelleService;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class AuswertungZaehlstellenKoordinateService {

    private final ZaehlstelleService zaehlstelleService;

    private final ZaehlstelleMapper zaehlstelleMapper;

    public AuswertungZaehlstellenKoordinateService(final ZaehlstelleService zaehlstelleService,
            final ZaehlstelleMapper zaehlstelleMapper) {
        this.zaehlstelleService = zaehlstelleService;
        this.zaehlstelleMapper = zaehlstelleMapper;
    }

    /**
     * @return ein {@link LadeAuswertungZaehlstelleKoordinateDTO} für jede vorhandene
     *         {@link ZaehlstelleEntity}
     */
    public List<LadeAuswertungZaehlstelleKoordinateDTO> getAuswertungZaehlstellenKoordinate() {
        return zaehlstelleService.getAllZaehlstellen().stream()
                .map(zaehlstelleMapper::bean2LadeAuswertungZaehlstelleKoordinateDto)
                .sorted(Comparator.comparing(LadeAuswertungZaehlstelleKoordinateDTO::getNummer))
                .collect(Collectors.toList());
    }

}
