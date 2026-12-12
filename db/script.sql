-- SCRIPT DE CREACION DE BASE DE DATOS
-- AUTOSTAY
-- POSTGRESQL

BEGIN;

-- NECESARIO PARA crypt() Y gen_salt()
CREATE EXTENSION IF NOT EXISTS pgcrypto;

DROP TABLE IF EXISTS usuario, rol, sucursal CASCADE;

-- ================ CREACION DE LAS TABLAS ================
-- ================ ROLES, USUARIOS Y SUCURSAL ================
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
    -- DISTINGUE MAYUSCULAS Y MINUSCULAS, SOLO PERMITE LETRAS Y NUMEROS, ENTRE 4 Y 20 CARACTERES
    username VARCHAR(20) NOT NULL UNIQUE CHECK (username ~ '^[A-Za-z0-9]{4,20}$'),
    -- SOLO ACEPTA HASH BCRYPT (INCLUYE LA SAL), NO TEXTO PLANO
    password VARCHAR(100) NOT NULL CHECK (password ~ '^\$2[abxy]\$'),
    id_rol SMALLINT NOT NULL REFERENCES rol,
    id_sucursal INT REFERENCES sucursal,
    -- ESTADO (ACTIVO O INACTIVO)
    estado BOOLEAN NOT NULL DEFAULT TRUE,
    intentos_fallidos SMALLINT NOT NULL DEFAULT 0 CHECK (intentos_fallidos >= 0),
    -- TIEMPO DE BLOQUEO
    bloqueado_hasta TIMESTAMPTZ,
    -- FECHA DE CREACION DE CUENTA
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sesion (
    token_hash CHAR(64) PRIMARY KEY,
    id_usuario INT NOT NULL REFERENCES usuario,
    creada_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    ultima_actividad TIMESTAMPTZ NOT NULL DEFAULT now(),
    cerrada_en TIMESTAMPTZ
);

-- ================ DATOS DE PRUEBA ================
INSERT INTO sucursal (nombre, direccion, telefono)
VALUES ('Sucursal Central', 'Zona 1, Quetzaltenango', '77000000');

INSERT INTO rol (nombre)
VALUES ('Administrador');

INSERT INTO usuario (nombre_completo, username, password, id_rol, id_sucursal)
VALUES
    ('Administrador', 'admin', crypt('admin1234', gen_salt('bf')), 1, 1);

COMMIT;