package de.muenchen.dave.services;

import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;

public final class SuchwoerterNeuUtil {

    /**
     * Generiert den Suchvektor für eine Zählstelle-Entity.
     *
     * @param zaehlstelle die Entity
     * @return Suchvektor
     */
    public static String generateSuchwoerterNeu(final ZaehlstelleEntity zaehlstelle) {
        if (zaehlstelle == null) {
            return null;
        }

        return String.join(" ", SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlstelle));
    }

    /**
     * Generiert den Suchvektor für eine Zählung-Entity.
     *
     * @param zaehlung die Entity
     * @return Suchvektor
     */
    public static String generateSuchwoerterNeu(final ZaehlungEntity zaehlung) {
        if (zaehlung == null) {
            return null;
        }

        return String.join(" ", SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlung));
    }

    /**
     * Generiert den Suchvektor für eine Messstelle-Entity.
     *
     * @param messstelle die Entity
     * @return Suchvektor
     */
    public static String generateSuchwoerterNeu(final MessstelleEntity messstelle) {
        if (messstelle == null) {
            return null;
        }

        return String.join(" ", SuchwoerterNeuGenerator.generateSuchwoerterNeu(messstelle));
    }
}
