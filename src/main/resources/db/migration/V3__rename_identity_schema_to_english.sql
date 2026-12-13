-- Preserve existing data and Flyway checksums while standardizing identifiers.
ALTER TABLE sucursal RENAME TO branch;
ALTER TABLE branch RENAME COLUMN id_sucursal TO id;
ALTER TABLE branch RENAME COLUMN nombre TO name;
ALTER TABLE branch RENAME COLUMN direccion TO address;
ALTER TABLE branch RENAME COLUMN telefono TO phone;
ALTER TABLE branch RENAME CONSTRAINT sucursal_pkey TO branch_pkey;
ALTER TABLE branch RENAME CONSTRAINT sucursal_nombre_key TO branch_name_key;
ALTER SEQUENCE sucursal_id_sucursal_seq RENAME TO branch_id_seq;

ALTER TABLE rol RENAME TO role;
ALTER TABLE role RENAME COLUMN id_rol TO id;
ALTER TABLE role RENAME COLUMN nombre TO name;
ALTER TABLE role RENAME CONSTRAINT rol_pkey TO role_pkey;
ALTER TABLE role RENAME CONSTRAINT rol_nombre_key TO role_name_key;
ALTER SEQUENCE rol_id_rol_seq RENAME TO role_id_seq;

ALTER TABLE usuario RENAME TO user_account;
ALTER TABLE user_account RENAME COLUMN id_usuario TO id;
ALTER TABLE user_account RENAME COLUMN nombre_completo TO full_name;
ALTER TABLE user_account RENAME COLUMN password TO password_hash;
ALTER TABLE user_account RENAME COLUMN id_rol TO role_id;
ALTER TABLE user_account RENAME COLUMN id_sucursal TO branch_id;
ALTER TABLE user_account RENAME COLUMN estado TO active;
ALTER TABLE user_account RENAME COLUMN intentos_fallidos TO failed_attempts;
ALTER TABLE user_account RENAME COLUMN bloqueado_hasta TO locked_until;
ALTER TABLE user_account RENAME COLUMN creado_en TO created_at;
ALTER TABLE user_account RENAME CONSTRAINT usuario_pkey TO user_account_pkey;
ALTER TABLE user_account RENAME CONSTRAINT usuario_username_key TO user_account_username_key;
ALTER TABLE user_account RENAME CONSTRAINT usuario_username_check TO user_account_username_check;
ALTER TABLE user_account RENAME CONSTRAINT usuario_password_check TO user_account_password_hash_check;
ALTER TABLE user_account RENAME CONSTRAINT usuario_id_rol_fkey TO user_account_role_id_fkey;
ALTER TABLE user_account RENAME CONSTRAINT usuario_id_sucursal_fkey TO user_account_branch_id_fkey;
ALTER TABLE user_account RENAME CONSTRAINT usuario_intentos_fallidos_check TO user_account_failed_attempts_check;
ALTER SEQUENCE usuario_id_usuario_seq RENAME TO user_account_id_seq;
ALTER INDEX idx_usuario_role RENAME TO idx_user_account_role;
ALTER INDEX idx_usuario_branch RENAME TO idx_user_account_branch;
