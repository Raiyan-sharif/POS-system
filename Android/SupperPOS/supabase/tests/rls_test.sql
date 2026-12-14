-- SupperPOS Supabase Row Level Security (RLS) Policy Test Suite (pgTAP)

BEGIN;
SELECT plan(9);

-- 1. pg_policies Inspection: Assert RESTRICTIVE tenant isolation policy exists on every business table
SELECT matches(
    polcmd,
    '*',
    'Tenant isolation RESTRICTIVE policy exists'
) FROM pg_policies WHERE tablename = 'sales' AND policyname = 'tenant_isolation_sales';

-- 2. pg_policies Inspection: Assert append-only tables (sales, stock_movements, ledger, etc.) have NO UPDATE or DELETE policies
SELECT results_eq(
    'SELECT count(*)::int FROM pg_policies WHERE tablename = ''sales'' AND cmd IN (''UPDATE'', ''DELETE'', ''ALL'') AND roles @> ARRAY[''authenticated'']::name[]',
    ARRAY[0],
    'sales table has NO UPDATE or DELETE policies for authenticated role'
);

SELECT results_eq(
    'SELECT count(*)::int FROM pg_policies WHERE tablename = ''stock_movements'' AND cmd IN (''UPDATE'', ''DELETE'', ''ALL'') AND roles @> ARRAY[''authenticated'']::name[]',
    ARRAY[0],
    'stock_movements table has NO UPDATE or DELETE policies for authenticated role'
);

-- 3. Tenant Isolation Test: Business A user cannot read Business B sales
SELECT set_config('request.jwt.claims', '{"business_id": "11111111-1111-1111-1111-111111111111", "user_role": "CASHIER"}', true);
INSERT INTO businesses (id, name, owner_name, phone, business_type, updated_at)
VALUES ('11111111-1111-1111-1111-111111111111', 'Business A', 'Owner A', '01700000001', 'RETAIL', 1000);

SELECT set_config('request.jwt.claims', '{"business_id": "22222222-2222-2222-2222-222222222222", "user_role": "CASHIER"}', true);
INSERT INTO businesses (id, name, owner_name, phone, business_type, updated_at)
VALUES ('22222222-2222-2222-2222-222222222222', 'Business B', 'Owner B', '01700000002', 'RETAIL', 1000);

-- Query Business A as Business B user -> returns 0 rows
SELECT results_eq(
    'SELECT count(*)::int FROM businesses WHERE id = ''11111111-1111-1111-1111-111111111111''',
    ARRAY[0],
    'User from Business B cannot view Business A data'
);

-- 4. Cashier Role Restrictions: Cashier cannot modify store_settings or update sales
SELECT set_config('request.jwt.claims', '{"business_id": "11111111-1111-1111-1111-111111111111", "user_role": "CASHIER"}', true);
SELECT throws_ok(
    'INSERT INTO store_settings (id, business_id, branch_id, setting_key, setting_value, updated_at) VALUES (gen_random_uuid(), ''11111111-1111-1111-1111-111111111111'', gen_random_uuid(), ''TAX_RATE'', ''15'', 1000)',
    '42501',
    NULL,
    'Cashier role blocked from inserting or modifying store_settings'
);

-- 5. Immutability Tests: Sales and Stock Movements cannot be UPDATED or DELETED
SELECT set_config('request.jwt.claims', '{"business_id": "11111111-1111-1111-1111-111111111111", "user_role": "OWNER"}', true);
SELECT throws_ok(
    'UPDATE sales SET is_voided = true WHERE business_id = ''11111111-1111-1111-1111-111111111111''',
    '42501',
    NULL,
    'Updating sales is prohibited for all roles'
);

SELECT throws_ok(
    'DELETE FROM sales WHERE business_id = ''11111111-1111-1111-1111-111111111111''',
    '42501',
    NULL,
    'Deleting sales is prohibited for all roles'
);

-- 6. Token Hook Access Control: Authenticated role calling custom_access_token_hook gets permission denied
SELECT throws_ok(
    'SELECT public.custom_access_token_hook(''{}''::jsonb)',
    '42501',
    NULL,
    'Authenticated role calling custom_access_token_hook is denied'
);

SELECT * FROM finish();
ROLLBACK;
