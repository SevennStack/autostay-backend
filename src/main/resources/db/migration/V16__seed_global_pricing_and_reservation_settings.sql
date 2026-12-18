-- Seed configurable pricing and reservation rules without replacing existing settings.
INSERT INTO system_configuration (configuration_key, configuration_value) VALUES
    ('pricing_grace_period_minutes', '10'),
    ('pricing_overtime_interval_minutes', '15'),
    ('reservation_deposit_percentage', '30'),
    ('reservation_no_show_grace_period_minutes', '20')
ON CONFLICT (configuration_key) DO NOTHING;