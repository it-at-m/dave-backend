package de.muenchen.dave.domain.testdatafactories;

import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;

class ZaehlstelleRandomFactoryTest {

    @Test
    void erzeugtVerschiedeneGueltigeIds() {
        final var erste = ZaehlstelleRandomFactory.getOne();
        final var zweite = ZaehlstelleRandomFactory.getOne();

        assertNotNull(erste.getId());
        assertNotNull(zweite.getId());
        assertNotEquals(erste.getId(), zweite.getId());
    }
}
