package de.muenchen.dave.domain.suche;

import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

/**
 * Eine gefundene Zählstelle mit den Zählungen, die selbst zur Volltextsuche passen.
 *
 */
@AllArgsConstructor
@Getter
@EqualsAndHashCode
@ToString
public class ZaehlstelleSuggestSearchResult {

    private final ZaehlstelleEntity zaehlstelle;

    private final List<ZaehlungEntity> matchingZaehlungen;

}
