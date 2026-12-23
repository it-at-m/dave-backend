-- Use the schema <type>_<table >_<column>: 'fk' for foreign keys, 'ck' for check constraints, 'uq' for unique constraints, and 'pk' for primary keys.
-- Fremdschluessel
alter table knotenarm rename constraint fk7abqxhfbfywi9hvrr5odh2i3a to fk_knotenarm_zaehlung_id;
alter table laengsverkehr rename constraint fk3uhddigm56p3jsmpbyxy68fgg to fk_laengsverkehr_zaehlung_id;
alter table querungsverkehr rename constraint fk2y3brl7oq80mm38h60c1ckr7i to fk_querungsverkehr_zaehlung_id;
alter table verkehrsbeziehung rename constraint fka4r56octl7qcb74nup1cw2ifj to fk_verkehrsbeziehung_zaehlung_id;
alter table zaehlung rename constraint fkggbhqg8htaryltgw2duhjjmvh to fk_zaehlung_zaehlstelle_id;
alter table messfaehigkeit rename constraint fkj6p4q3h4laa0f4d2sn0jk232d to fk_messfaehigkeit_messstelle_id;
alter table messquerschnitt rename constraint fk9ddm78b00ej8g70ogcd54w2h0 to fk_messquerschnitt_messstelle_id;

-- Pruefbedingungen
alter table laengsverkehr rename constraint laengsverkehr_richtung_check to ck_laengsverkehr_richtung;
alter table laengsverkehr rename constraint laengsverkehr_strassenseite_check to ck_laengsverkehr_strassenseite;
alter table querungsverkehr rename constraint querungsverkehr_richtung_check to ck_querungsverkehr_richtung;
alter table verkehrsbeziehung rename constraint verkehrsbeziehung_strassenseite_check to ck_verkehrsbeziehung_strassenseite;
alter table zaehlung rename constraint zaehlung_quelle_check to ck_zaehlung_quelle;
alter table zaehlung rename constraint zaehlung_status_check to ck_zaehlung_status;
alter table zaehlung rename constraint zaehlung_tages_typ_check to ck_zaehlung_tages_typ;
alter table zaehlung rename constraint zaehlung_wetter_check to ck_zaehlung_wetter;
alter table zaehlung rename constraint zaehlung_zaehlart_check to ck_zaehlung_zaehlart;
alter table zaehlung rename constraint zaehlung_zaehldauer_check to ck_zaehlung_zaehldauer;
alter table messfaehigkeit rename constraint messfaehigkeit_fahrzeugklasse_check to ck_messfaehigkeit_fahrzeugklasse;
alter table messfaehigkeit rename constraint messfaehigkeit_intervall_check to ck_messfaehigkeit_intervall;
alter table messstelle rename constraint messstelle_detektierte_verkehrsart_check to ck_messstelle_detektierte_verkehrsart;
alter table messstelle rename constraint messstelle_fahrzeugklasse_check to ck_messstelle_fahrzeugklasse;
alter table messstelle rename constraint messstelle_status_check to ck_messstelle_status;

-- Eindeutigkeit
alter table messquerschnitt rename constraint messquerschnitt_mq_id_key to uq_messquerschnitt_mq_id;
alter table messstelle rename constraint messstelle_mst_id_key to uq_messstelle_mst_id;
