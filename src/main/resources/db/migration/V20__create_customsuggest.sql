
create table custom_suggest (
                                   created_time TIMESTAMP not null,
                                   version bigint,
                                   id varchar(36) not null,
                                   name varchar(255),
                                   fkid varchar(36),
                                   suggest varchar(255),
                                   primary key (id)
);

CREATE INDEX index_custom_suggest_name_fkid ON custom_suggest USING btree (name, fkid);

CREATE INDEX index_custom_suggest_suggest_prefix
    ON custom_suggest (lower(suggest) text_pattern_ops);
