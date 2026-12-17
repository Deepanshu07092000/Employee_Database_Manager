-- V5: Reference data. ON CONFLICT DO NOTHING keeps the script safe to re-run manually.
INSERT INTO department (department_name, location) VALUES
    ('Engineering',      'Bengaluru'),
    ('Human Resources',  'Mumbai'),
    ('Finance',          'Mumbai'),
    ('Marketing',        'Delhi'),
    ('Sales',            'Delhi'),
    ('Operations',       'Chennai'),
    ('Customer Support', 'Hyderabad'),
    ('Legal',            'Mumbai')
ON CONFLICT (department_name) DO NOTHING;
