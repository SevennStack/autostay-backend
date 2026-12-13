CREATE EXTENSION pgcrypto;

CREATE TABLE sucursal (
    id_sucursal INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL UNIQUE,
    direccion VARCHAR(200) NOT NULL,
    telefono VARCHAR(20) NOT NULL
);

CREATE TABLE rol (
    id_rol SMALLINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre VARCHAR(50) NOT NULL UNIQUE
);

CREATE TABLE usuario (
    id_usuario INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre_completo VARCHAR(150) NOT NULL,
    username VARCHAR(20) COLLATE "C" NOT NULL UNIQUE CHECK (username ~ '^[A-Za-z0-9]{4,20}$'),
    password VARCHAR(100) NOT NULL CHECK (password ~ '^\$2[aby]\$[0-9]{2}\$[./A-Za-z0-9]{53}$'),
    id_rol SMALLINT NOT NULL REFERENCES rol (id_rol),
    id_sucursal INT REFERENCES sucursal (id_sucursal),
    estado BOOLEAN NOT NULL DEFAULT TRUE,
    intentos_fallidos SMALLINT NOT NULL DEFAULT 0 CHECK (intentos_fallidos >= 0),
    bloqueado_hasta TIMESTAMPTZ,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_usuario_role ON usuario (id_rol);
CREATE INDEX idx_usuario_branch ON usuario (id_sucursal);

-- inserts
INSERT INTO rol (nombre) VALUES ('ADMINISTRATOR'), ('MANAGER'), ('RECEPTIONIST'), ('HOUSEKEEPER'), ('KITCHEN');

INSERT INTO sucursal (nombre, direccion, telefono)
VALUES ('Sucursal Central', 'Zona 1, Quetzaltenango', '77000000');

INSERT INTO usuario (nombre_completo, username, password, id_rol, id_sucursal)
VALUES ('Administrador', 'admin', crypt('admin1234', gen_salt('bf', 12)), 1, 1);
