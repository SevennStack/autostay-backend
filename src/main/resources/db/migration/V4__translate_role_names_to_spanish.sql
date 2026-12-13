-- Keep role IDs and user assignments while using the assignment's role names.
UPDATE role
SET name = CASE name
    WHEN 'ADMINISTRATOR' THEN 'Administrador'
    WHEN 'MANAGER' THEN 'Gerente'
    WHEN 'RECEPTIONIST' THEN 'Recepcionista'
    WHEN 'HOUSEKEEPER' THEN 'Camarera'
    WHEN 'KITCHEN' THEN 'Cocina'
END
WHERE name IN ('ADMINISTRATOR', 'MANAGER', 'RECEPTIONIST', 'HOUSEKEEPER', 'KITCHEN');
