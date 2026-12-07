alter table zaehlung
    add column pkw_einheit_pkw numeric(38,2),
    add column pkw_einheit_lkw numeric(38,2),
    add column pkw_einheit_lastzuege numeric(38,2),
    add column pkw_einheit_busse numeric(38,2),
    add column pkw_einheit_kraftraeder numeric(38,2),
    add column pkw_einheit_fahrradfahrer numeric(38,2),
    add column pkw_einheit_fussgaenger numeric(38,2);
