package de.muenchen.dave.services;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;

import de.muenchen.dave.domain.enums.Status;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.exceptions.BrokenInfrastructureException;
import java.time.LocalDate;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;

public class ZaehlstelleIndexServiceTest {

    private final ZaehlstelleService zaehlstelleService = new ZaehlstelleService(
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null,
            null);

    public ZaehlstelleIndexServiceTest() throws BrokenInfrastructureException {
    }

    @Test
    public void testUpdateZaehlstelleWithZaehlung() {

        ZaehlstelleEntity zs = new ZaehlstelleEntity();
        zs.setZaehlungen(new ArrayList<>());

        ZaehlungEntity z1 = new ZaehlungEntity();
        z1.setDatum(LocalDate.of(2010, 1, 1));
        z1.setJahr("2010");
        z1.setStatus(Status.ACTIVE);

        ZaehlungEntity z2 = new ZaehlungEntity();
        z2.setDatum(LocalDate.of(2015, 5, 1));
        z2.setJahr("2015");
        z2.setStatus(Status.ACTIVE);

        ZaehlungEntity z3 = new ZaehlungEntity();
        z3.setDatum(LocalDate.of(2020, 7, 1));
        z3.setJahr("2020");
        z3.setStatus(Status.ACTIVE);

        // letzte hinzugefügte Zählung ist älter als die vorhande
        this.zaehlstelleService.updateZaehlstelleWithZaehlung(zs, z2);
        this.zaehlstelleService.updateZaehlstelleWithZaehlung(zs, z1);
        assertThat(zs.getLetzteZaehlungJahr(), is(equalTo(2015)));
        assertThat(zs.getLetzteZaehlungMonatNummer(), is(equalTo(5)));

        // letztes hinzugefügtes Zählung ist die Jüngste
        this.zaehlstelleService.updateZaehlstelleWithZaehlung(zs, z3);
        assertThat(zs.getLetzteZaehlungJahr(), is(equalTo(2020)));
        assertThat(zs.getLetzteZaehlungMonatNummer(), is(equalTo(7)));

    }

}
