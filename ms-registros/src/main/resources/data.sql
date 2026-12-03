-- Se ejecuta en cada arranque y se puede repetir sin riesgo: adapta una base anterior sin borrar nada.

-- Antes el registro se identificaba por usuario + idLocal, que se repite entre telefonos.
ALTER TABLE registros DROP CONSTRAINT IF EXISTS uk_usuario_idlocal;

-- La app arma este mismo uuid para sus registros antiguos (Migracion3a4), asi ambos lados coinciden.
UPDATE registros
SET uuid = 'legacy-' || usuario_id || '-' || id_local || '-' || creado_en
WHERE uuid IS NULL;
