package de.muenchen.dave.services;

import de.muenchen.dave.domain.CustomSuggest;
import de.muenchen.dave.domain.messtellen.MessstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlstelleEntity;
import de.muenchen.dave.domain.zaehlstellen.ZaehlungEntity;
import de.muenchen.dave.repositories.CustomSuggestRepository;
import java.util.ArrayList;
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
        this.createSuggestions(zaehlstelle.getId(), SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlstelle));
    }

    /**
     * Erzeugt für eine konkrete Zählung ein Set an Vorschlägen.
     *
     * @param zaehlung neue zu verschlagwortende ZaehlungEntity
     */
    public void createSuggestionsForZaehlung(final ZaehlungEntity zaehlung) {
        this.createSuggestions(zaehlung.getId(), SuchwoerterNeuGenerator.generateSuchwoerterNeu(zaehlung));
    }

    /**
     * Erzeugt für eine konkrete Messstelle ein Set an Vorschlägen.
     *
     * @param messstelle neue zu verschlagwortende Messstelle
     */
    public void createSuggestionsForMessstelle(final MessstelleEntity messstelle) {
        this.createSuggestions(messstelle.getId(), SuchwoerterNeuGenerator.generateSuchwoerterNeu(messstelle));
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
     * Persistiert die übergebenen Suchvorschläge für den zugehörigen Datensatz. Für jeden
     * Vorschlag wird ein {@link CustomSuggest}-Eintrag mit der übergebenen ID als Fremdschlüssel
     * angelegt. Ist die Vorschlagsmenge leer, werden keine Einträge gespeichert.
     *
     * @param suggestId ID des Datensatzes, zu dem die Vorschläge gehören
     * @param suggestions vollständige Texte der zu speichernden Vorschläge
     */
    private void createSuggestions(final UUID suggestId, final Set<String> suggestions) {
        if (CollectionUtils.isNotEmpty(suggestions)) {
            final var suggestionEntities = new ArrayList<CustomSuggest>();
            suggestions.forEach(suggestion -> {
                final var customSuggest = new CustomSuggest();
                customSuggest.setFkid(suggestId);
                customSuggest.setName(SUCHWORT);
                customSuggest.setSuggest(suggestion);
                suggestionEntities.add(customSuggest);
            });
            this.customSuggestRepository.saveAll(suggestionEntities);
        }
    }
}
