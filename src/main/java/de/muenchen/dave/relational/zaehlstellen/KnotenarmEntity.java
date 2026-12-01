package de.muenchen.dave.relational.zaehlstellen;

import de.muenchen.dave.domain.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

/**
 * Entity-Klasse für Knotenarm (Migration von Elasticsearch zu PostgreSQL).
 */
@Entity
@Table(name = "knotenarm")
@Getter
@Setter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class KnotenarmEntity extends BaseEntity {

    @Column(name = "nummer", nullable = false)
    private Integer nummer;

    @Column(name = "strassenname")
    private String strassenname;

    @Column(name = "filename")
    private String filename;

}
