-- La dirección ya no se pide al registrarse: se elige en el carrito con su punto en el mapa.
ALTER TABLE cliente ALTER COLUMN direccion DROP NOT NULL;
