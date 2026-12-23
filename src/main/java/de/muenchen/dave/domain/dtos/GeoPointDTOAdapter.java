package de.muenchen.dave.domain.dtos;

import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
public class GeoPointDTOAdapter {

    private double lat;
    private double lon;

    public GeoPointDTOAdapter(final double lat, final double lng) {
        this.lat = lat;
        this.lon = lng;
    }
}
