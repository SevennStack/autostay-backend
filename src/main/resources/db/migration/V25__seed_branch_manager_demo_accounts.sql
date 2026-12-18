-- V23's global manager has no branch and cannot exercise branch-scoped cleaning supervision.
-- Reuse only its existing demo password hash; do not embed credentials or overwrite existing accounts.
INSERT INTO user_account (full_name, username, password_hash, role_id, branch_id)
SELECT 'Gerente de sucursal - ' || b.name, 'gerente' || b.id, demo.password_hash, role.id, b.id
FROM branch b
JOIN role ON role.name = 'Gerente'
JOIN user_account demo ON demo.username = 'gerente' AND demo.role_id = role.id
WHERE b.name IN ('Sucursal Central', 'AutoStay Los Pinos', 'AutoStay Valle Sur')
ON CONFLICT (username) DO NOTHING;
