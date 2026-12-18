-- Store global business-rule settings without associating them with a branch.
CREATE TABLE system_configuration (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    configuration_key VARCHAR(100) NOT NULL UNIQUE,
    configuration_value VARCHAR(255) NOT NULL
);

-- Seed the monthly visit discount threshold and percentage without replacing existing settings.
INSERT INTO system_configuration (configuration_key, configuration_value) VALUES
    ('monthly_visit_discount_min_visits', '5'),
    ('monthly_visit_discount_percentage', '10')
ON CONFLICT (configuration_key) DO NOTHING;