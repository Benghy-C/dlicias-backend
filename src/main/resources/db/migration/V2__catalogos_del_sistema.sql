INSERT INTO tipo_documento VALUES (1, 'DNI'), (2, 'CE') ON CONFLICT DO NOTHING;
INSERT INTO estado_pedido VALUES (1, 'Pendiente'), (2, 'Preparando'), (3, 'Listo'),
    (4, 'Cancelado'), (5, 'Completado'), (6, 'En camino') ON CONFLICT DO NOTHING;
INSERT INTO categoria_producto VALUES (1, 'Broaster'), (2, 'Hamburguesas'), (3, 'Caldos'),
    (4, 'Extras'), (5, 'Bebidas') ON CONFLICT DO NOTHING;
INSERT INTO estado_empleado VALUES (1, 'Activo'), (2, 'Inactivo') ON CONFLICT DO NOTHING;
INSERT INTO rol VALUES (1, 'Sistema'), (2, 'Administrador'), (3, 'Mesero'),
    (4, 'Chef'), (5, 'Cajero'), (6, 'Delivery') ON CONFLICT DO NOTHING;
INSERT INTO tipo_pago VALUES (1, 'Efectivo'), (2, 'Tarjeta'), (3, 'Yape'), (4, 'Plin') ON CONFLICT DO NOTHING;
INSERT INTO serie_contador VALUES (1, 'BBB1', 0), (2, 'FFF1', 0) ON CONFLICT DO NOTHING;
INSERT INTO tipocomprobante_pago VALUES (1, 'Boleta', 1), (2, 'Factura', 2) ON CONFLICT DO NOTHING;

-- Las referencias al cliente de mostrador y al empleado automático usan ID 1.
-- El marcador ! impide iniciar sesión con estas cuentas internas.
INSERT INTO cliente VALUES (1, 'Mostrador', 'Local', 'Local', 0, '00000000',
    'mostrador@dlicias.invalid', '!', 1) ON CONFLICT DO NOTHING;
INSERT INTO empleado VALUES (1, 'Sistema', 'Automático', 1, 'sistema', '!', 1) ON CONFLICT DO NOTHING;

SELECT setval(pg_get_serial_sequence('estado_pedido', 'id_estadopedido'), max(id_estadopedido)) FROM estado_pedido;
SELECT setval(pg_get_serial_sequence('categoria_producto', 'id_categoriaproducto'), max(id_categoriaproducto)) FROM categoria_producto;
SELECT setval(pg_get_serial_sequence('estado_empleado', 'id_estadoempleado'), max(id_estadoempleado)) FROM estado_empleado;
SELECT setval(pg_get_serial_sequence('rol', 'id_rol'), max(id_rol)) FROM rol;
SELECT setval(pg_get_serial_sequence('tipo_pago', 'id_tipopago'), max(id_tipopago)) FROM tipo_pago;
SELECT setval(pg_get_serial_sequence('serie_contador', 'id_serie'), max(id_serie)) FROM serie_contador;
SELECT setval(pg_get_serial_sequence('tipocomprobante_pago', 'id_tipocomprobante'), max(id_tipocomprobante)) FROM tipocomprobante_pago;
SELECT setval(pg_get_serial_sequence('cliente', 'id_cliente'), max(id_cliente)) FROM cliente;
SELECT setval(pg_get_serial_sequence('empleado', 'id_empleado'), max(id_empleado)) FROM empleado;
