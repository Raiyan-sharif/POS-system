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

-- 2. Master Data Tables (Upsert on conflict (id) do update allowed)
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

CREATE POLICY "Users can access their own business"
ON businesses FOR ALL
USING (auth.jwt() ->> 'business_id' = id::text);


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

CREATE POLICY "Users access business products"
ON products FOR ALL
USING (auth.jwt() ->> 'business_id' = business_id::text);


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

CREATE POLICY "Users access business customers"
ON customers FOR ALL
USING (auth.jwt() ->> 'business_id' = business_id::text);


-- 3. Insert-Only Transactional Tables (Sales, Payments, Stock Movements, Customer Ledger)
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

CREATE POLICY "Users access business sales"
ON sales FOR ALL
USING (auth.jwt() ->> 'business_id' = business_id::text);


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

CREATE POLICY "Users access business payments"
ON sale_payments FOR ALL
USING (auth.jwt() ->> 'business_id' = business_id::text);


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

CREATE POLICY "Users access business stock movements"
ON stock_movements FOR ALL
USING (auth.jwt() ->> 'business_id' = business_id::text);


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

CREATE POLICY "Users access business customer ledger"
ON customer_ledger_entries FOR ALL
USING (auth.jwt() ->> 'business_id' = business_id::text);
