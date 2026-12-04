ALTER TABLE zaehlstelle
    ADD COLUMN suchwoerter_neu tsvector;

UPDATE zaehlstelle
SET suchwoerter_neu = to_tsvector(
    'simple'::regconfig,
    concat_ws(
        ' ',
        array_to_string(custom_suchwoerter, ' '),
        nummer,
        kommentar
    )
);

CREATE INDEX idx_zaehlstelle_suchwoerter_neu
    ON zaehlstelle USING GIN (suchwoerter_neu);


ALTER TABLE messstelle
    ADD COLUMN suchwoerter_neu tsvector;

UPDATE messstelle
SET suchwoerter_neu = to_tsvector(
    'simple'::regconfig,
    concat_ws(
        ' ',
        mst_id,
        name,
        array_to_string(custom_suchwoerter, ' ')
    )
);

CREATE INDEX idx_messstelle_suchwoerter_neu
    ON messstelle USING GIN (suchwoerter_neu);


ALTER TABLE zaehlung
    ADD COLUMN suchwoerter_neu tsvector;

UPDATE zaehlung
SET suchwoerter_neu = to_tsvector(
    'simple'::regconfig,
    concat_ws(
        ' ',
        array_to_string(custom_suchwoerter, ' '),
        array_to_string(geographie, ' '),
        projekt_name,
        projekt_nummer,
        kreuzungsname,
        kommentar,
        zaehlsituation,
        zaehlsituation_erweitert,

        (
            SELECT concat_ws(
                ' ',
                string_agg(ka.strassenname, ' '),
                CASE count(*)
                    WHEN 2 THEN 'Querschnitt zweiarmig'
                    WHEN 3 THEN 'Einmündung dreiarmig'
                    WHEN 4 THEN 'Kreuzung vierarmig'
                    WHEN 5 THEN 'Kreuzung fünfarmig'
                    WHEN 6 THEN 'Kreuzung sechsarmig'
                    WHEN 7 THEN 'Kreuzung siebenarmig'
                    WHEN 8 THEN 'Kreuzung achtarmig'
                END
            )
            FROM knotenarm ka
            WHERE ka.zaehlung_id = zaehlung.id
        )
    )
);

CREATE INDEX idx_zaehlung_suchwoerter_neu
    ON zaehlung USING GIN (suchwoerter_neu);
