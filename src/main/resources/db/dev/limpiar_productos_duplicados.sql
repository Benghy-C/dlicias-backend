-- Solo desarrollo local: une productos repetidos (mismo nombre y categoría) en uno solo.
-- Es seguro ejecutarlo en cada arranque: si no hay duplicados no cambia nada.

-- Los pedidos que apuntaban a una copia pasan al producto que se queda (el de menor id).
UPDATE detalle_pedido d
SET id_producto = x.queda
FROM (
    SELECT id_producto,
           min(id_producto) OVER (PARTITION BY lower(trim(nombre)), id_categoriaproducto) AS queda
    FROM producto
) x
WHERE d.id_producto = x.id_producto AND x.id_producto <> x.queda;

-- Se borran las copias.
DELETE FROM producto p
USING (
    SELECT id_producto,
           min(id_producto) OVER (PARTITION BY lower(trim(nombre)), id_categoriaproducto) AS queda
    FROM producto
) x
WHERE p.id_producto = x.id_producto AND x.id_producto <> x.queda;

-- Evita que vuelvan a duplicarse.
CREATE UNIQUE INDEX IF NOT EXISTS producto_nombre_categoria_unico
    ON producto (lower(trim(nombre)), id_categoriaproducto);
