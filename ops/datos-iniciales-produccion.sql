-- Datos iniciales de producción: menú y usuario administrador.
-- Ejecutar UNA vez en Supabase → SQL Editor, después del primer arranque del backend.
SET search_path TO dlicias;

INSERT INTO producto (id_producto, nombre, precio, stock, id_categoriaproducto) VALUES
(1, 'Pollo broaster Pierna', 10.00, 100, 1),
(2, 'Pollo broaster Ala', 9.00, 100, 1),
(3, 'Pollo broaster Pecho', 13.00, 100, 1),
(4, 'Pollo broaster Encuentro', 12.00, 100, 1),
(5, 'Hamburguesa Clásica', 6.00, 100, 2),
(6, 'Hamburguesa Royal', 8.00, 100, 2),
(7, 'Hamburguesa Monster', 13.00, 100, 2),
(8, 'Salchipapa', 6.00, 100, 2),
(9, 'Caldo sin presa', 10.00, 100, 3),
(10, 'Caldo con presa', 12.00, 100, 3),
(11, 'Porción de papas', 4.00, 100, 4),
(12, 'Porción de arroz', 4.00, 100, 4),
(13, 'Hot Dog', 1.50, 100, 4),
(14, 'Huevo', 1.00, 100, 4),
(15, 'Inka Cola personal', 3.00, 100, 5),
(16, 'Fanta personal', 3.00, 100, 5),
(17, 'Sprite personal', 3.00, 100, 5),
(18, 'Coca Cola personal', 3.00, 100, 5),
(19, 'Coca Cola 1Lt', 6.50, 100, 5),
(20, 'Inka Cola 1Lt', 6.50, 100, 5)
ON CONFLICT (id_producto) DO NOTHING;

SELECT setval(pg_get_serial_sequence('producto', 'id_producto'), max(id_producto)) FROM producto;

INSERT INTO producto (nombre, precio, stock, id_categoriaproducto)
SELECT nuevo.nombre, nuevo.precio, nuevo.stock, nuevo.categoria
FROM (VALUES
    ('Combo Broaster', 18.00, 30, 1),
    ('Hamburguesa Broaster', 12.00, 30, 2),
    ('Salchipapa Especial', 10.00, 30, 4),
    ('Limonada Clásica', 5.00, 30, 5)
) AS nuevo(nombre, precio, stock, categoria)
WHERE NOT EXISTS (
    SELECT 1 FROM producto actual
    WHERE lower(trim(actual.nombre)) = lower(nuevo.nombre)
      AND actual.id_categoriaproducto = nuevo.categoria
);

-- Administrador (cambia usuario y contraseña antes de ejecutar)
INSERT INTO empleado (nombre, apellido, id_rol, usuario_login, contrasena_hash, id_estado)
VALUES ('Benghy', 'Castilla', 2, 'admin',
        extensions.crypt('CAMBIA_ESTA_CONTRASENA', extensions.gen_salt('bf', 10)), 1)
ON CONFLICT (usuario_login) DO NOTHING;

SELECT setval(pg_get_serial_sequence('empleado', 'id_empleado'), max(id_empleado)) FROM empleado;
