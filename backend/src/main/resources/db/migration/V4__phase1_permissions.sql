INSERT INTO permissions (id, code, description) VALUES
    ('33333333-3333-3333-3333-333333333001', 'projects:read', 'View assigned projects and clients'),
    ('33333333-3333-3333-3333-333333333002', 'projects:write', 'Create and update projects, clients, and project assignments'),
    ('33333333-3333-3333-3333-333333333003', 'contracts:read', 'View contract commercial terms'),
    ('33333333-3333-3333-3333-333333333004', 'contracts:write', 'Create and revise contracts'),
    ('33333333-3333-3333-3333-333333333005', 'sites:read', 'View project sites when site operations are available');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('projects:read', 'projects:write', 'contracts:read', 'contracts:write', 'sites:read')
WHERE r.code IN ('OWNER', 'ADMIN');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('projects:read', 'projects:write', 'contracts:read', 'contracts:write')
WHERE r.code = 'PROJECT_MANAGER';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('projects:read', 'sites:read')
WHERE r.code = 'SITE_SUPERVISOR';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('projects:read', 'contracts:read')
WHERE r.code = 'ACCOUNTANT';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('projects:read')
WHERE r.code IN ('INVENTORY_MANAGER', 'EMPLOYEE');
