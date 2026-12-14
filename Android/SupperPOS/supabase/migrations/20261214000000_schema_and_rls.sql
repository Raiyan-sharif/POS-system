-- SupperPOS Supabase PostgreSQL Schema & Row Level Security (RLS) Policies
-- Migration: 20261214000000_schema_and_rls.sql

-- 1. Helper function for updated_at trigger
CREATE OR REPLACE FUNCTION set_server_updated_at()
RETURNS TRIGGER AS $$
BEGIN
    NEW.server_updated_at = NOW();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- 2. Server-side Custom Access Token Hook for JWT claims (business_id & user_role)
-- Strictly reads from server-controlled staff_users table, ignoring client user_metadata
CREATE OR REPLACE FUNCTION public.custom_access_token_hook(event jsonb)
RETURNS jsonb AS $$
DECLARE
    claims jsonb;
    user_biz text;
    user_role_claim text;
BEGIN
    SELECT business_id::text, role_type
    INTO user_biz, user_role_claim
    FROM public.staff_users
    WHERE auth_user_id = (event->>'user_id')::uuid;

    claims := event->'claims';
    IF user_biz IS NOT NULL THEN
        claims := jsonb_set(claims, '{business_id}', to_jsonb(user_biz));
        claims := jsonb_set(claims, '{user_role}', to_jsonb(COALESCE(user_role_claim, 'CASHIER')));
    END IF;

    event := jsonb_set(event, '{claims}', claims);
    RETURN event;
END;
$$ LANGUAGE plpgsql SECURITY DEFINER SET search_path = '';

REVOKE EXECUTE ON FUNCTION public.custom_access_token_hook(jsonb) FROM authenticated, anon, public;
GRANT EXECUTE ON FUNCTION public.custom_access_token_hook(jsonb) TO supabase_auth_admin;
GRANT USAGE ON SCHEMA public TO supabase_auth_admin;

-- 3. Master Data Tables
CREATE TABLE IF NOT EXISTS businesses (
    id UUID PRIMARY KEY,
    name TEXT NOT NULL,
    owner_name TEXT NOT NULL,
    phone TEXT NOT NULL,
    email TEXT DEFAULT '',
    business_type TEXT NOT NULL,
    currency_symbol TEXT DEFAULT '৳',
    currency_code TEXT DEFAULT 'BDT',
    bin_number TEXT DEFAULT '',
    tax_mode TEXT DEFAULT 'EXCLUSIVE',
    costing_method TEXT DEFAULT 'WEIGHTED_AVERAGE',
    is_deleted BOOLEAN DEFAULT FALSE,
    updated_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_businesses_server_updated_at
BEFORE INSERT OR UPDATE ON businesses
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE businesses ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_businesses ON businesses AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = id);

CREATE POLICY "Users can access their own business"
ON businesses FOR ALL
USING ((auth.jwt() ->> 'business_id')::uuid = id);


CREATE TABLE IF NOT EXISTS staff_users (
    id UUID PRIMARY KEY,
    auth_user_id UUID UNIQUE,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    name TEXT NOT NULL,
    role_type TEXT NOT NULL DEFAULT 'CASHIER',
    is_active BOOLEAN DEFAULT TRUE,
    is_deleted BOOLEAN DEFAULT FALSE,
    updated_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE staff_users ENABLE ROW LEVEL SECURITY;

GRANT SELECT ON public.staff_users TO supabase_auth_admin;

CREATE POLICY tenant_isolation_staff ON staff_users AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read staff in business"
ON staff_users FOR SELECT
USING ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Managers edit staff in business"
ON staff_users FOR INSERT
WITH CHECK (
    (auth.jwt() ->> 'business_id')::uuid = business_id AND
    auth.jwt() ->> 'user_role' IN ('OWNER', 'MANAGER')
);

CREATE POLICY "Managers update staff in business"
ON staff_users FOR UPDATE
USING (
    (auth.jwt() ->> 'business_id')::uuid = business_id AND
    auth.jwt() ->> 'user_role' IN ('OWNER', 'MANAGER')
);


CREATE TABLE IF NOT EXISTS store_settings (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    setting_key TEXT NOT NULL,
    setting_value TEXT NOT NULL,
    updated_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE store_settings ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_settings ON store_settings AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read store settings"
ON store_settings FOR SELECT
USING ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Only managers insert store settings"
ON store_settings FOR INSERT
WITH CHECK (
    (auth.jwt() ->> 'business_id')::uuid = business_id AND
    auth.jwt() ->> 'user_role' IN ('OWNER', 'MANAGER')
);

CREATE POLICY "Only managers update store settings"
ON store_settings FOR UPDATE
USING (
    (auth.jwt() ->> 'business_id')::uuid = business_id AND
    auth.jwt() ->> 'user_role' IN ('OWNER', 'MANAGER')
);


CREATE TABLE IF NOT EXISTS products (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    name_en TEXT NOT NULL,
    name_bn TEXT DEFAULT '',
    sku TEXT NOT NULL,
    primary_barcode TEXT DEFAULT '',
    category_id UUID,
    brand_id UUID,
    unit_id UUID,
    purchase_unit_id UUID,
    purchase_unit_conversion NUMERIC DEFAULT 1.0,
    tax_rate_id UUID,
    cost_price_minor BIGINT NOT NULL,
    selling_price_minor BIGINT NOT NULL,
    wholesale_price_minor BIGINT NOT NULL,
    mrp_minor BIGINT NOT NULL,
    track_stock BOOLEAN DEFAULT TRUE,
    track_batch_expiry BOOLEAN DEFAULT FALSE,
    low_stock_alert_level NUMERIC DEFAULT 5.0,
    image_uri TEXT,
    is_active BOOLEAN DEFAULT TRUE,
    is_deleted BOOLEAN DEFAULT FALSE,
    current_stock NUMERIC DEFAULT 0.0,
    version BIGINT DEFAULT 1,
    updated_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_products_server_updated_at
BEFORE INSERT OR UPDATE ON products
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE products ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_products ON products AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users access business products"
ON products FOR ALL
USING ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS customers (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    name TEXT NOT NULL,
    phone TEXT DEFAULT '',
    address TEXT DEFAULT '',
    group_id UUID,
    credit_limit_minor BIGINT DEFAULT 0,
    opening_due_minor BIGINT DEFAULT 0,
    current_due_minor BIGINT DEFAULT 0,
    loyalty_points BIGINT DEFAULT 0,
    is_deleted BOOLEAN DEFAULT FALSE,
    updated_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_customers_server_updated_at
BEFORE INSERT OR UPDATE ON customers
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE customers ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_customers ON customers AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users access business customers"
ON customers FOR ALL
USING ((auth.jwt() ->> 'business_id')::uuid = business_id);


-- 4. Append-Only Transactional Tables (ONLY SELECT and INSERT policies, NO UPDATE or DELETE policies)
CREATE TABLE IF NOT EXISTS sales (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    invoice_number TEXT NOT NULL,
    shift_id UUID NOT NULL,
    customer_id UUID,
    subtotal_minor BIGINT NOT NULL,
    item_discount_minor BIGINT NOT NULL,
    cart_discount_minor BIGINT NOT NULL,
    tax_minor BIGINT NOT NULL,
    service_charge_minor BIGINT NOT NULL,
    rounding_minor BIGINT NOT NULL,
    grand_total_minor BIGINT NOT NULL,
    paid_minor BIGINT NOT NULL,
    change_minor BIGINT NOT NULL,
    due_minor BIGINT NOT NULL,
    is_voided BOOLEAN DEFAULT FALSE,
    void_reason TEXT,
    note TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    created_by UUID NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_sales_server_updated_at
BEFORE INSERT OR UPDATE ON sales
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE sales ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_sales ON sales AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read sales in business"
ON sales FOR SELECT
USING ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users insert sales in business"
ON sales FOR INSERT
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS sale_items (
    id UUID PRIMARY KEY,
    sale_id UUID NOT NULL REFERENCES sales(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    product_id UUID NOT NULL,
    variant_id UUID,
    batch_id UUID,
    product_name TEXT NOT NULL,
    quantity NUMERIC NOT NULL,
    unit_price_minor BIGINT NOT NULL,
    cost_price_minor BIGINT NOT NULL,
    discount_minor BIGINT NOT NULL,
    tax_minor BIGINT NOT NULL,
    line_total_minor BIGINT NOT NULL,
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE sale_items ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_sale_items ON sale_items AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read sale items" ON sale_items FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert sale items" ON sale_items FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS sale_payments (
    id UUID PRIMARY KEY,
    sale_id UUID NOT NULL REFERENCES sales(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    method TEXT NOT NULL,
    amount_minor BIGINT NOT NULL,
    transaction_ref TEXT DEFAULT '',
    payer_phone TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_sale_payments_server_updated_at
BEFORE INSERT OR UPDATE ON sale_payments
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE sale_payments ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_payments ON sale_payments AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read payments in business" ON sale_payments FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert payments in business" ON sale_payments FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS returns (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    sale_id UUID NOT NULL REFERENCES sales(id) ON DELETE RESTRICT,
    return_number TEXT NOT NULL,
    refund_total_minor BIGINT NOT NULL,
    refund_method TEXT NOT NULL,
    reason TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE returns ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_returns ON returns AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users read returns" ON returns FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert returns" ON returns FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS return_items (
    id UUID PRIMARY KEY,
    return_id UUID NOT NULL REFERENCES returns(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    sale_item_id UUID NOT NULL,
    quantity NUMERIC NOT NULL,
    refund_amount_minor BIGINT NOT NULL,
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE return_items ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_return_items ON return_items AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users read return items" ON return_items FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert return items" ON return_items FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS stock_movements (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    product_id UUID NOT NULL REFERENCES products(id) ON DELETE RESTRICT,
    variant_id UUID,
    batch_id UUID,
    type TEXT NOT NULL,
    quantity_delta NUMERIC NOT NULL,
    unit_cost_minor BIGINT NOT NULL,
    reference_id TEXT DEFAULT '',
    reason TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_stock_movements_server_updated_at
BEFORE INSERT OR UPDATE ON stock_movements
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE stock_movements ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_stock ON stock_movements AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read stock movements" ON stock_movements FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert stock movements" ON stock_movements FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS customer_ledger_entries (
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customers(id) ON DELETE CASCADE,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    entry_type TEXT NOT NULL,
    amount_minor BIGINT NOT NULL,
    method TEXT,
    reference_id TEXT DEFAULT '',
    note TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

CREATE TRIGGER trg_customer_ledger_server_updated_at
BEFORE INSERT OR UPDATE ON customer_ledger_entries
FOR EACH ROW EXECUTE FUNCTION set_server_updated_at();

ALTER TABLE customer_ledger_entries ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_customer_ledger ON customer_ledger_entries AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Users read customer ledger" ON customer_ledger_entries FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert customer ledger" ON customer_ledger_entries FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS supplier_ledger_entries (
    id UUID PRIMARY KEY,
    supplier_id UUID NOT NULL,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    entry_type TEXT NOT NULL,
    amount_minor BIGINT NOT NULL,
    method TEXT,
    reference_id TEXT DEFAULT '',
    note TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE supplier_ledger_entries ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_supplier_ledger ON supplier_ledger_entries AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users read supplier ledger" ON supplier_ledger_entries FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert supplier ledger" ON supplier_ledger_entries FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS cash_movements (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    shift_id UUID NOT NULL,
    type TEXT NOT NULL,
    amount_minor BIGINT NOT NULL,
    reason TEXT DEFAULT '',
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE cash_movements ENABLE ROW LEVEL SECURITY;
CREATE POLICY tenant_isolation_cash_movements ON cash_movements AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users read cash movements" ON cash_movements FOR SELECT USING ((auth.jwt() ->> 'business_id')::uuid = business_id);
CREATE POLICY "Users insert cash movements" ON cash_movements FOR INSERT WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);


CREATE TABLE IF NOT EXISTS audit_logs (
    id UUID PRIMARY KEY,
    business_id UUID NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
    branch_id UUID NOT NULL,
    user_id UUID NOT NULL,
    device_id UUID NOT NULL,
    action TEXT NOT NULL,
    entity_type TEXT NOT NULL,
    entity_id TEXT NOT NULL,
    before_json TEXT,
    after_json TEXT,
    approved_by_user_id UUID,
    created_at BIGINT NOT NULL,
    server_updated_at TIMESTAMPTZ DEFAULT NOW()
);

ALTER TABLE audit_logs ENABLE ROW LEVEL SECURITY;

CREATE POLICY tenant_isolation_audit ON audit_logs AS RESTRICTIVE FOR ALL TO authenticated
USING ((auth.jwt() ->> 'business_id')::uuid = business_id)
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);

CREATE POLICY "Managers read audit logs"
ON audit_logs FOR SELECT
USING (
    (auth.jwt() ->> 'business_id')::uuid = business_id AND
    auth.jwt() ->> 'user_role' IN ('OWNER', 'MANAGER')
);

CREATE POLICY "Users insert audit logs"
ON audit_logs FOR INSERT
WITH CHECK ((auth.jwt() ->> 'business_id')::uuid = business_id);
