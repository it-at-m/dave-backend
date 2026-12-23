package de.muenchen.dave.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import java.util.UUID;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity(name = "custom_suggest")
// Definition of getter, setter, ...
@Getter
@Setter
@ToString(callSuper = true)
@EqualsAndHashCode(callSuper = true)
@NoArgsConstructor
public class CustomSuggest extends BaseEntity {

    @Column(name = "name")
    private String name;

    @Column(name = "fkid", length = 36)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID fkid;

    @Column(name = "suggest")
    private String suggest;

}
