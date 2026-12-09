package de.muenchen.dave.repositories;

import de.muenchen.dave.domain.CustomSuggest;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomSuggestRepository extends JpaRepository<CustomSuggest, UUID> { //NOSONAR

    void deleteAllByFkid(UUID fkid);

    @Query("""
            SELECT DISTINCT customSuggest.suggest
            FROM custom_suggest customSuggest
            WHERE customSuggest.name = 'suchwort'
              AND LOWER(customSuggest.suggest) LIKE LOWER(CONCAT(:prefix, '%')) ESCAPE '!'
            ORDER BY customSuggest.suggest
            """)
    List<String> findSuggestionsStartingWith(@Param("prefix") String prefix, Pageable pageable);

}
