package de.muenchen.dave.services;

import de.muenchen.dave.domain.CustomSuggest;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.CustomSuggestRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@AllArgsConstructor
public class CustomSuggestService {

    private static final String SUCHWORT = "suchwort";
    private final CustomSuggestRepository customSuggestRepository;

    /**
     * Erzeugt für eine konkrete Zählstelle ein Set an Vorschlägen.
     *
     * @param zaehlstelle neue zu verschlagwortende ZaehlstelleEntity
     */
    public void createSuggestionsForZaehlstelle(final ZaehlstelleEntity zaehlstelle) {
        final UUID suggestId = zaehlstelle.getId();
        // In den Suchwörtern stehen alle Suggestions für die Zählstelle
        if (CollectionUtils.isNotEmpty(zaehlstelle.getSuchwoerter())) {
            this.createSuggestionsFromSuchwoerter(zaehlstelle.getSuchwoerter(), suggestId);
        }
    }

    /**
     * Erzeugt für eine konkrete Zählung ein Set an Vorschlägen.
     *
     * @param zaehlung neue zu verschlagwortende ZaehlungEntity
     */
    public void createSuggestionsForZaehlung(final ZaehlungEntity zaehlung) {
        final UUID suggestId = zaehlung.getId();
        // In den Suchwörtern stehen alle Suggestions für die Zählung
        this.createSuggestionsFromSuchwoerter(zaehlung.getSuchwoerter(), suggestId);
    }

    /**
     * Erzeugt für eine konkrete Messstelle ein Set an Vorschlägen.
     *
     * @param messstelle neue zu verschlagwortende Messstelle
     */
    public void createSuggestionsForMessstelle(final MessstelleEntity messstelle) {
        final UUID suggestId = messstelle.getId();
        // In den Suchwörtern stehen alle Suggestions für die Zählstelle
        if (CollectionUtils.isNotEmpty(messstelle.getSuchwoerter())) {
            this.createSuggestionsFromSuchwoerter(messstelle.getSuchwoerter(), suggestId);
        }
    }

    /**
     * Aktualisiert für eine konkrete Zählung ein Set an Vorschlägen.
     *
     * @param zaehlung neue zu verschlagwortende ZaehlungEntity
     */
    @Transactional
    public void updateSuggestionsForZaehlung(final ZaehlungEntity zaehlung) {
        this.deleteAllSuggestionsByFkid(zaehlung.getId());
        this.createSuggestionsForZaehlung(zaehlung);
    }

    /**
     * Aktualistiert für eine konkrete Zählung ein Set an Vorschlägen.
     *
     * @param zaehlstelle neue zu verschlagwortende ZaehlungEntity
     */
    @Transactional
    public void updateSuggestionsForZaehlstelle(final ZaehlstelleEntity zaehlstelle) {
        this.deleteAllSuggestionsByFkid(zaehlstelle.getId());
        this.createSuggestionsForZaehlstelle(zaehlstelle);
    }

    /**
     * Aktualisiert für eine konkrete Messstelle ein Set an Vorschlägen.
     *
     * @param messstelle neue zu verschlagwortende Messstelle
     */
    @Transactional
    public void updateSuggestionsForMessstelle(final MessstelleEntity messstelle) {
        this.deleteAllSuggestionsByFkid(messstelle.getId());
        this.createSuggestionsForMessstelle(messstelle);
    }

    /**
     * Löscht alle Vorschläge zu einem bestimmen Fremdschlüssel.
     *
     * @param suggestFkid Fremdschlüssel
     */
    @Transactional
    public void deleteAllSuggestionsByFkid(final UUID suggestFkid) {
        this.customSuggestRepository.deleteAllByFkid(suggestFkid);
    }

    /**
     * Erzeugt für die Suchwörter ein Set an Vorschlägen.
     *
     * @param suchwoerter Suchwörter einer Zählstelle oder Zählung
     * @param suggestId ID der zugehörigen Zählstelle oder Zählung
     */
    private void createSuggestionsFromSuchwoerter(final List<String> suchwoerter, final UUID suggestId) {
        if (CollectionUtils.isNotEmpty(suchwoerter)) {
            final List<CustomSuggest> suggestionList = new ArrayList<>();
            final Set<String> suchwoerterAsSet = new HashSet<>(suchwoerter);
            suchwoerterAsSet.forEach(element -> {
                var customSuggest = new CustomSuggest();
                customSuggest.setFkid(suggestId);
                customSuggest.setName(SUCHWORT);
                customSuggest.setSuggest(element);
                suggestionList.add(customSuggest);
            });
            this.customSuggestRepository.saveAll(suggestionList);
        }

    }
}
