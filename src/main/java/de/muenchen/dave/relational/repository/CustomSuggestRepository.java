package de.muenchen.dave.relational.repository;

import de.muenchen.dave.domain.CustomSuggest;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomSuggestRepository extends JpaRepository<CustomSuggest, UUID> { //NOSONAR

    void deleteAllByFkid(UUID fkid);

}
